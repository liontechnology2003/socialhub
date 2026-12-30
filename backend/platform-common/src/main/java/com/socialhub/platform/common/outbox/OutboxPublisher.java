package com.socialhub.platform.common.outbox;

import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

/** Polls pending outbox rows and publishes them to RabbitMQ at least once. */
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final EntityManager entityManager;
    private final RabbitTemplate rabbitTemplate;
    private final int batchSize;
    private final int maxAttempts;

    public OutboxPublisher(
            EntityManager entityManager, RabbitTemplate rabbitTemplate, int batchSize, int maxAttempts) {
        this.entityManager = entityManager;
        this.rabbitTemplate = rabbitTemplate;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
    }

    @Scheduled(
            fixedDelayString = "${socialhub.outbox.poll-interval:2000}",
            initialDelayString = "${socialhub.outbox.initial-delay:3000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> events = entityManager
                .createQuery(
                        "select e from OutboxEvent e where e.status = 'PENDING' and e.publishedAt is null "
                                + "order by e.occurredAt asc, e.eventId asc",
                        OutboxEvent.class)
                .setMaxResults(batchSize)
                .getResultList();
        for (OutboxEvent event : events) {
            try {
                send(event);
                event.markPublished(Instant.now());
            } catch (RuntimeException ex) {
                event.recordFailure(ex.getMessage(), maxAttempts);
                log.warn(
                        "Failed to publish outbox event {} ({}) attempt {}/{}",
                        event.getEventId(),
                        event.getEventType(),
                        event.getAttempts(),
                        maxAttempts,
                        ex);
            }
        }
    }

    private void send(OutboxEvent event) {
        MessageProperties properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setMessageId(event.getEventId().toString());
        properties.setDeliveryMode(MessageProperties.DEFAULT_DELIVERY_MODE);
        if (event.getCorrelationId() != null) {
            properties.setHeader("X-Correlation-Id", event.getCorrelationId());
        }
        Message message = new Message(event.getEnvelope().getBytes(StandardCharsets.UTF_8), properties);
        rabbitTemplate.send(OutboxService.EXCHANGE_NAME, event.getEventType(), message);
    }
}
