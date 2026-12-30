package com.socialhub.profile.messaging;

import com.socialhub.profile.domain.ProcessedEvent;
import com.socialhub.profile.repository.ProcessedEventRepository;
import com.socialhub.profile.service.ProfileService;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Consumes {@code UserRegistered} from Auth Service and creates the default
 * profile and privacy settings. Duplicate deliveries are ignored using the
 * event ID stored in {@code processed_event}.
 */
@Component
public class UserRegisteredListener {

    private static final Logger log = LoggerFactory.getLogger(UserRegisteredListener.class);

    private final ObjectMapper objectMapper;
    private final ProcessedEventRepository processedEventRepository;
    private final ProfileService profileService;

    public UserRegisteredListener(
            ObjectMapper objectMapper,
            ProcessedEventRepository processedEventRepository,
            ProfileService profileService) {
        this.objectMapper = objectMapper;
        this.processedEventRepository = processedEventRepository;
        this.profileService = profileService;
    }

    @RabbitListener(queues = ProfileMessagingConfig.USER_REGISTERED_QUEUE)
    @Transactional
    public void onUserRegistered(String message) {
        JsonNode envelope = objectMapper.readTree(message);
        UUID eventId = UUID.fromString(requiredText(envelope, "eventId"));
        if (processedEventRepository.existsById(eventId)) {
            log.debug("Skipping duplicate UserRegistered event {}", eventId);
            return;
        }
        JsonNode payload = envelope.get("payload");
        if (payload == null) {
            throw new IllegalArgumentException("UserRegistered event is missing payload");
        }
        UUID userId = UUID.fromString(requiredText(payload, "userId"));
        String username = optionalText(payload, "username");
        profileService.createProfileIfAbsent(userId, username == null ? "User" : username);
        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
        log.info("Created default profile for registered user {}", userId);
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("Missing required event field: " + field);
        }
        return value.asString();
    }

    private static String optionalText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        return value.asString();
    }
}
