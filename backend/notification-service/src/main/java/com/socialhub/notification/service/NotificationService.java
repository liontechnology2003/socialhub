package com.socialhub.notification.service;

import com.socialhub.notification.NotificationDestinations;
import com.socialhub.notification.domain.Notification;
import com.socialhub.notification.domain.NotificationType;
import com.socialhub.notification.repository.NotificationRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Business logic for notifications. Notifications can be created directly by
 * callers (e.g. system welcome messages) or asynchronously by the
 * {@code NotificationEventConsumer} in response to outbox events from other
 * services.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;
    private final SimpMessagingTemplate messagingTemplate;

    public NotificationService(NotificationRepository repository, SimpMessagingTemplate messagingTemplate) {
        this.repository = repository;
        this.messagingTemplate = messagingTemplate;
    }

    @Transactional
    public Notification create(
            UUID userId,
            NotificationType type,
            String title,
            String content,
            String relatedEntityType,
            UUID relatedEntityId) {
        Notification notification =
                new Notification(
                        UUID.randomUUID(),
                        userId,
                        type,
                        title,
                        content,
                        relatedEntityType,
                        relatedEntityId,
                        Instant.now());
        notification = repository.save(notification);

        // Broadcast to WebSocket subscribers
        broadcastNotification(notification);

        return notification;
    }

    private void broadcastNotification(Notification notification) {
        try {
            var response = new NotificationWebSocketResponse(
                    notification.getId(),
                    notification.getUserId(),
                    notification.getType().name(),
                    notification.getTitle(),
                    notification.getContent(),
                    notification.getRelatedEntityType(),
                    notification.getRelatedEntityId(),
                    notification.isRead(),
                    notification.getCreatedAt());

            messagingTemplate.convertAndSend(
                    NotificationDestinations.userNotifications(notification.getUserId()),
                    response);
        } catch (Exception ex) {
            log.warn("Failed to broadcast notification {} via WebSocket", notification.getId(), ex);
        }
    }

    // Internal record for WebSocket broadcast
    private record NotificationWebSocketResponse(
            UUID id,
            UUID userId,
            String type,
            String title,
            String content,
            String relatedEntityType,
            UUID relatedEntityId,
            boolean read,
            Instant createdAt) {}

    @Transactional(readOnly = true)
    public Page<Notification> listForUser(UUID userId, Pageable pageable) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId, pageable);
    }

    @Transactional(readOnly = true)
    public Optional<Notification> getByIdAndUser(UUID notificationId, UUID userId) {
        return repository.findByIdAndUserId(notificationId, userId);
    }

    @Transactional(readOnly = true)
    public List<Notification> listUnreadForUser(UUID userId) {
        return repository.findUnreadByUserId(userId);
    }

    @Transactional(readOnly = true)
    public long countUnreadForUser(UUID userId) {
        return repository.countByUserIdAndReadFalse(userId);
    }

    @Transactional
    public Notification markRead(UUID notificationId, UUID userId) {
        Notification notification =
                repository
                        .findById(notificationId)
                        .orElseThrow(() -> new IllegalArgumentException("Notification not found: " + notificationId));
        if (!notification.getUserId().equals(userId)) {
            throw new IllegalArgumentException("Notification does not belong to user: " + userId);
        }
        notification.markRead();
        return repository.save(notification);
    }

    @Transactional
    public int markAllRead(UUID userId) {
        return repository.markAllRead(userId, Instant.now());
    }
}
