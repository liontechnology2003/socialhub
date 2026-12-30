package com.socialhub.platform.common.outbox;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.socialhub.platform.common.web.CorrelationIdFilter;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persists a domain event in the transactional outbox. Must be called inside the
 * same database transaction that changes the business state (SRS BR-37).
 */
public class OutboxService {

    public static final String EXCHANGE_NAME = "socialhub.events";
    public static final int SCHEMA_VERSION = 1;

    private final EntityManager entityManager;
    private final ObjectMapper objectMapper;
    private final String producer;

    public OutboxService(EntityManager entityManager, ObjectMapper objectMapper, String producer) {
        this.entityManager = entityManager;
        this.objectMapper = objectMapper;
        this.producer = producer;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID enqueue(String eventType, UUID aggregateId, Object payload) {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        String correlationId = MDC.get(CorrelationIdFilter.MDC_KEY);

        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("eventType", eventType);
        envelope.put("schemaVersion", SCHEMA_VERSION);
        envelope.put("producer", producer);
        envelope.put("aggregateId", aggregateId);
        envelope.put("occurredAt", occurredAt);
        envelope.put("correlationId", correlationId);
        envelope.put("payload", payload);

        String serialized;
        try {
            serialized = objectMapper.writeValueAsString(envelope);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Could not serialize event " + eventType, ex);
        }

        entityManager.persist(new OutboxEvent(
                eventId, eventType, aggregateId, correlationId, occurredAt, serialized));
        return eventId;
    }
}
