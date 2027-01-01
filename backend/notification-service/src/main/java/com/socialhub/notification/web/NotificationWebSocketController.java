package com.socialhub.notification.web;

import com.socialhub.notification.NotificationDestinations;
import com.socialhub.notification.service.NotificationService;
import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.annotation.SubscribeMapping;
import org.springframework.stereotype.Controller;

/**
 * STOMP WebSocket controller for real-time notifications.
 *
 * Client-to-server destinations (prefixed with /app):
 * - /app/notifications.subscribe - Subscribe to user's notification queue
 * - /app/notifications.markRead - Mark notification as read
 * - /app/notifications.markAllRead - Mark all notifications as read
 *
 * Server-to-client destinations (prefixed with /user):
 * - /user/queue/notifications - New notification for user
 * - /user/queue/notifications.ack - Mark read acknowledgment
 */
@Controller
public class NotificationWebSocketController {

    private static final Logger log = LoggerFactory.getLogger(NotificationWebSocketController.class);

    private final NotificationService notificationService;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationWebSocketController(NotificationService notificationService, SimpMessagingTemplate messagingTemplate) {
        this.notificationService = notificationService;
        this.messagingTemplate = messagingTemplate;
    }

    /**
     * Subscribe to user's notification queue.
     * Returns unread notifications for initial load.
     */
    @SubscribeMapping("/notifications.unread")
    public List<NotificationResponse> getUnreadNotifications(Principal principal) {
        UUID userId = userId(principal);

        var notifications = notificationService.listUnreadForUser(userId);

        return notifications.stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Mark a single notification as read.
     */
    @MessageMapping("/notifications.markRead")
    public void markRead(@Payload MarkReadRequest request, Principal principal) {
        UUID userId = userId(principal);

        try {
            var notification = notificationService.markRead(request.notificationId(), userId);

            var response = new MarkReadResponse(request.notificationId(), true, "READ");
            messagingTemplate.convertAndSend(
                    NotificationDestinations.userNotificationsAck(userId),
                    response);

            log.debug("Marked notification {} as read for user {}", request.notificationId(), userId);
        } catch (Exception ex) {
            log.warn("Failed to mark notification as read: {}", ex.getMessage());
            var response = new MarkReadResponse(request.notificationId(), false, "ERROR: " + ex.getMessage());
            messagingTemplate.convertAndSend(
                    NotificationDestinations.userNotificationsAck(userId),
                    response);
        }
    }

    /**
     * Mark all notifications as read.
     */
    @MessageMapping("/notifications.markAllRead")
    public void markAllRead(Principal principal) {
        UUID userId = userId(principal);

        try {
            int count = notificationService.markAllRead(userId);

            var response = new MarkAllReadResponse(count);
            messagingTemplate.convertAndSend(
                    NotificationDestinations.userNotificationsAck(userId),
                    response);

            log.debug("Marked {} notifications as read for user {}", count, userId);
        } catch (Exception ex) {
            log.warn("Failed to mark all notifications as read: {}", ex.getMessage());
        }
    }

    private NotificationResponse toResponse(com.socialhub.notification.domain.Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getUserId(),
                n.getType().name(),
                n.getTitle(),
                n.getContent(),
                n.getRelatedEntityType(),
                n.getRelatedEntityId(),
                n.isRead(),
                n.getCreatedAt());
    }

    // ===== Request/Response Records =====

    public record MarkReadRequest(UUID notificationId) {}

    public record MarkReadResponse(UUID notificationId, boolean success, String status) {}

    public record MarkAllReadResponse(int count) {}

    public record NotificationResponse(
            UUID id,
            UUID userId,
            String type,
            String title,
            String content,
            String relatedEntityType,
            UUID relatedEntityId,
            boolean read,
            Instant createdAt) {}

    private static UUID userId(Principal principal) {
        if (principal == null) {
            throw new IllegalArgumentException("Authentication required");
        }
        return UUID.fromString(principal.getName());
    }
}
