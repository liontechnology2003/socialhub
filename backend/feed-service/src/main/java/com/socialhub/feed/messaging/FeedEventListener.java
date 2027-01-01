package com.socialhub.feed.messaging;

import com.socialhub.feed.service.FeedProjectionService;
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
 * Idempotently consumes content and relationship events to maintain candidate
 * feed projections (SRS §11.1, §14.2 #13).
 */
@Component
public class FeedEventListener {

    private static final Logger log = LoggerFactory.getLogger(FeedEventListener.class);

    private final ObjectMapper objectMapper;
    private final FeedProjectionService projectionService;

    public FeedEventListener(ObjectMapper objectMapper, FeedProjectionService projectionService) {
        this.objectMapper = objectMapper;
        this.projectionService = projectionService;
    }

    @RabbitListener(queues = FeedMessagingConfig.FEED_EVENTS_QUEUE)
    @Transactional
    public void onEvent(String message) {
        JsonNode envelope = objectMapper.readTree(message);
        UUID eventId = UUID.fromString(requiredText(envelope, "eventId"));
        if (!projectionService.tryBeginEvent(eventId)) {
            log.debug("Skipping duplicate feed event {}", eventId);
            return;
        }
        String eventType = requiredText(envelope, "eventType");
        Instant occurredAt = Instant.parse(requiredText(envelope, "occurredAt"));
        JsonNode payload = envelope.get("payload");
        if (payload == null || payload.isNull()) {
            throw new IllegalArgumentException("Event " + eventType + " is missing payload");
        }

        switch (eventType) {
            case "PostPublished" -> {
                UUID postId = UUID.fromString(requiredText(payload, "postId"));
                UUID authorId = UUID.fromString(requiredText(payload, "authorId"));
                String audience = optionalText(payload, "audience", "PUBLIC");
                String createdAtText = optionalText(payload, "createdAt", null);
                Instant createdAt = createdAtText != null ? Instant.parse(createdAtText) : occurredAt;
                projectionService.onPostPublished(postId, authorId, audience, createdAt, occurredAt);
            }
            case "PostUpdated" -> {
                UUID postId = UUID.fromString(requiredText(payload, "postId"));
                UUID authorId = UUID.fromString(requiredText(payload, "authorId"));
                String audience = optionalText(payload, "audience", "PUBLIC");
                projectionService.onPostUpdated(postId, authorId, audience, occurredAt);
            }
            case "PostDeleted" -> {
                UUID postId = UUID.fromString(requiredText(payload, "postId"));
                projectionService.onPostDeleted(postId);
            }
            case "ProfilePrivacyChanged" -> {
                UUID userId = UUID.fromString(requiredText(payload, "userId"));
                String accountVisibility = requiredText(payload, "accountVisibility");
                projectionService.onProfilePrivacyChanged(userId, accountVisibility, occurredAt);
            }
            case "FriendshipEstablished" -> {
                UUID userLowId = UUID.fromString(requiredText(payload, "userLowId"));
                UUID userHighId = UUID.fromString(requiredText(payload, "userHighId"));
                projectionService.onFriendshipEstablished(userLowId, userHighId);
            }
            case "FriendshipRemoved" -> {
                UUID userLowId = UUID.fromString(requiredText(payload, "userLowId"));
                UUID userHighId = UUID.fromString(requiredText(payload, "userHighId"));
                projectionService.onFriendshipRemoved(userLowId, userHighId);
            }
            case "FollowAccepted" -> {
                UUID followerId = UUID.fromString(requiredText(payload, "followerId"));
                UUID followeeId = UUID.fromString(requiredText(payload, "followeeId"));
                projectionService.onFollowAccepted(followerId, followeeId);
            }
            case "FollowRemoved" -> {
                UUID followerId = UUID.fromString(requiredText(payload, "followerId"));
                UUID followeeId = UUID.fromString(requiredText(payload, "followeeId"));
                projectionService.onFollowRemoved(followerId, followeeId);
            }
            case "UserBlocked" -> {
                UUID blockerId = UUID.fromString(requiredText(payload, "blockerId"));
                UUID blockedId = UUID.fromString(requiredText(payload, "blockedId"));
                projectionService.onUserBlocked(blockerId, blockedId);
            }
            default -> log.debug("Ignoring unhandled feed event type {}", eventType);
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("Missing required event field: " + field);
        }
        return value.asString();
    }

    private static String optionalText(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return fallback;
        }
        return value.asString();
    }
}
