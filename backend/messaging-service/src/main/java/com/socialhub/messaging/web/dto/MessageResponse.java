package com.socialhub.messaging.web.dto;

import com.socialhub.messaging.domain.Message;
import java.time.Instant;
import java.util.UUID;

/** Response for a single message. */
public record MessageResponse(
        UUID id,
        UUID conversationId,
        UUID senderId,
        String content,
        String messageType,
        UUID mediaId,
        Integer durationSeconds,
        Instant createdAt,
        Instant editedAt) {

    public static MessageResponse from(Message m) {
        return new MessageResponse(
                m.getId(),
                m.getConversationId(),
                m.getSenderId(),
                m.getContent(),
                m.getMessageType().name(),
                m.getMediaId(),
                m.getDurationSeconds(),
                m.getCreatedAt(),
                m.getEditedAt());
    }
}
