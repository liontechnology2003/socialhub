package com.socialhub.notification.web.dto;

import com.socialhub.notification.domain.NotificationType;
import java.time.Instant;
import java.util.UUID;

/** DTO returned to the client for a single notification. */
public record NotificationResponse(
        UUID id,
        NotificationType type,
        String title,
        String content,
        String relatedEntityType,
        UUID relatedEntityId,
        boolean read,
        Instant createdAt,
        Instant readAt) {

    public static NotificationResponse from(com.socialhub.notification.domain.Notification n) {
        return new NotificationResponse(
                n.getId(),
                n.getType(),
                n.getTitle(),
                n.getContent(),
                n.getRelatedEntityType(),
                n.getRelatedEntityId(),
                n.isRead(),
                n.getCreatedAt(),
                n.getReadAt());
    }
}
