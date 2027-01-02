package com.socialhub.notification.consumer;

import com.socialhub.notification.domain.NotificationType;
import com.socialhub.notification.domain.ProcessedEvent;
import com.socialhub.notification.client.ProfileServiceClient;
import com.socialhub.notification.repository.ProcessedEventRepository;
import com.socialhub.notification.service.NotificationService;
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
 * Idempotently consumes outbox events from other services and creates
 * notifications for the affected users (SRS §11.1, §14.2).
 *
 * Duplicate deliveries are ignored using the durable {@code processed_event}
 * table in the same transaction as notification creation (BR-36, FR-07.5).
 */
@Component
public class NotificationEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;
    private final ProfileServiceClient profileServiceClient;
    private final ProcessedEventRepository processedEventRepository;

    public NotificationEventConsumer(
            ObjectMapper objectMapper,
            NotificationService notificationService,
            ProfileServiceClient profileServiceClient,
            ProcessedEventRepository processedEventRepository) {
        this.objectMapper = objectMapper;
        this.notificationService = notificationService;
        this.profileServiceClient = profileServiceClient;
        this.processedEventRepository = processedEventRepository;
    }

    @RabbitListener(queues = "notification.events")
    @Transactional
    public void onEvent(String message) {
        JsonNode envelope = objectMapper.readTree(message);
        UUID eventId = UUID.fromString(requiredText(envelope, "eventId"));
        String eventType = requiredText(envelope, "eventType");
        Instant occurredAt = Instant.parse(requiredText(envelope, "occurredAt"));
        JsonNode payload = envelope.get("payload");
        if (payload == null || payload.isNull()) {
            throw new IllegalArgumentException("Event " + eventType + " is missing payload");
        }
        if (processedEventRepository.existsById(eventId)) {
            log.debug("Skipping duplicate notification event {} ({})", eventId, eventType);
            return;
        }

        switch (eventType) {
            case "UserRegistered" -> onUserRegistered(payload, occurredAt);
            case "FriendRequestCreated" -> onFriendRequestSent(payload, occurredAt);
            case "FriendshipEstablished" -> onFriendshipEstablished(payload, occurredAt);
            case "FollowAccepted" -> onFollowAccepted(payload, occurredAt);
            case "PostPublished" -> onPostPublished(payload, occurredAt);
            case "StoryPublished" -> onStoryPublished(payload, occurredAt);
            case "MessageSent" -> onMessageSent(payload, occurredAt);
            case "PostLiked" -> onPostLiked(payload, occurredAt);
            case "CommentCreated" -> onCommentCreated(payload, occurredAt);
            default -> log.debug("Ignoring unhandled notification event type {}", eventType);
        }
        processedEventRepository.save(new ProcessedEvent(eventId, Instant.now()));
    }

    private void onUserRegistered(JsonNode payload, Instant occurredAt) {
        UUID userId = UUID.fromString(requiredText(payload, "userId"));
        String displayName = resolveDisplayName(userId);
        notificationService.create(
                userId,
                NotificationType.WELCOME,
                "Welcome to MindConnect, " + displayName + "!",
                "Your account is ready. Start connecting with friends and followers.",
                null,
                null);
        log.info("Created welcome notification for user {}", userId);
    }

    private void onFriendRequestSent(JsonNode payload, Instant occurredAt) {
        UUID senderId = UUID.fromString(requiredText(payload, "senderId"));
        UUID recipientId = UUID.fromString(requiredText(payload, "recipientId"));
        String senderName = resolveDisplayName(senderId);
        notificationService.create(
                recipientId,
                NotificationType.FRIEND_REQUEST,
                senderName + " sent you a friend request",
                senderName + " would like to connect with you on MindConnect.",
                "USER",
                senderId);
        log.info("Created friend request notification for user {} from {}", recipientId, senderId);
    }

    private void onFriendshipEstablished(JsonNode payload, Instant occurredAt) {
        UUID userLowId = UUID.fromString(requiredText(payload, "userLowId"));
        UUID userHighId = UUID.fromString(requiredText(payload, "userHighId"));
        String otherNameLow = resolveDisplayName(userHighId);
        String otherNameHigh = resolveDisplayName(userLowId);
        notificationService.create(
                userLowId,
                NotificationType.SYSTEM,
                "You are now friends with " + otherNameLow,
                otherNameLow + " accepted your friend request.",
                "USER",
                userHighId);
        notificationService.create(
                userHighId,
                NotificationType.SYSTEM,
                "You are now friends with " + otherNameHigh,
                otherNameHigh + " accepted your friend request.",
                "USER",
                userLowId);
        log.info("Created friendship notifications for users {} and {}", userLowId, userHighId);
    }

    private void onFollowAccepted(JsonNode payload, Instant occurredAt) {
        UUID followerId = UUID.fromString(requiredText(payload, "followerId"));
        UUID followeeId = UUID.fromString(requiredText(payload, "followeeId"));
        String followerName = resolveDisplayName(followerId);
        notificationService.create(
                followeeId,
                NotificationType.FOLLOW,
                followerName + " started following you",
                followerName + " is now following your updates.",
                "USER",
                followerId);
        log.info("Created follow notification for user {} from {}", followeeId, followerId);
    }

    private void onPostPublished(JsonNode payload, Instant occurredAt) {
        UUID postId = UUID.fromString(requiredText(payload, "postId"));
        UUID authorId = UUID.fromString(requiredText(payload, "authorId"));
        String authorName = resolveDisplayName(authorId);
        notificationService.create(
                authorId,
                NotificationType.SYSTEM,
                "Your post was published",
                "Your post is now live and visible to your audience.",
                "POST",
                postId);
        log.info("Created post published notification for user {}", authorId);
    }

    private void onStoryPublished(JsonNode payload, Instant occurredAt) {
        UUID storyId = UUID.fromString(requiredText(payload, "storyId"));
        UUID ownerId = UUID.fromString(requiredText(payload, "ownerId"));
        String ownerName = resolveDisplayName(ownerId);
        notificationService.create(
                ownerId,
                NotificationType.STORY,
                "Your story is live",
                "Your story is now visible to your audience and will expire in 24 hours.",
                "STORY",
                storyId);
        log.info("Created story published notification for user {}", ownerId);
    }

    private void onMessageSent(JsonNode payload, Instant occurredAt) {
        UUID conversationId = UUID.fromString(requiredText(payload, "conversationId"));
        UUID senderId = UUID.fromString(requiredText(payload, "senderId"));
        UUID recipientId = UUID.fromString(requiredText(payload, "recipientId"));
        String senderName = resolveDisplayName(senderId);
        notificationService.create(
                recipientId,
                NotificationType.MESSAGE,
                senderName + " sent you a message",
                "Tap to view your conversation.",
                "CONVERSATION",
                conversationId);
        log.info("Created message notification for user {} from {} in conversation {}", recipientId, senderId, conversationId);
    }

    private void onPostLiked(JsonNode payload, Instant occurredAt) {
        UUID postId = UUID.fromString(requiredText(payload, "postId"));
        UUID likerId = UUID.fromString(requiredText(payload, "userId"));
        UUID postAuthorId = UUID.fromString(requiredText(payload, "postAuthorId"));
        String reactionType = requiredText(payload, "reactionType");
        if (postAuthorId.equals(likerId)) {
            log.debug("Skipping like notification for own post: postId={}, likerId={}", postId, likerId);
            return;
        }
        String likerName = resolveDisplayName(likerId);
        String reactionLabel = reactionType.equals("LIKE") ? "liked" : "reacted to";
        notificationService.create(
                postAuthorId,
                NotificationType.LIKE,
                likerName + " " + reactionLabel + " your post",
                likerName + " " + reactionLabel + " your post.",
                "POST",
                postId);
        log.info("Created like notification for user {} from {}", postAuthorId, likerId);
    }

    private void onCommentCreated(JsonNode payload, Instant occurredAt) {
        UUID commentId = UUID.fromString(requiredText(payload, "commentId"));
        UUID postId = UUID.fromString(requiredText(payload, "postId"));
        UUID commenterId = UUID.fromString(requiredText(payload, "authorId"));
        UUID postAuthorId = UUID.fromString(requiredText(payload, "postAuthorId"));
        if (postAuthorId.equals(commenterId)) {
            log.debug("Skipping comment notification for own post: postId={}, commenterId={}", postId, commenterId);
            return;
        }
        String commenterName = resolveDisplayName(commenterId);
        notificationService.create(
                postAuthorId,
                NotificationType.COMMENT,
                commenterName + " commented on your post",
                commenterName + " commented on your post.",
                "POST",
                postId);
        log.info("Created comment notification for user {} from {}", postAuthorId, commenterId);
    }

    private String resolveDisplayName(UUID userId) {
        try {
            return profileServiceClient.getDisplayName(userId);
        } catch (Exception ex) {
            log.warn("Could not resolve display name for user {}, using fallback", userId, ex.getMessage());
            return "user-" + userId;
        }
    }

    private static String requiredText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            throw new IllegalArgumentException("Missing required event field: " + field);
        }
        return value.asString();
    }
}
