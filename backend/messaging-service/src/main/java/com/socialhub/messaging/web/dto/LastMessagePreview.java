package com.socialhub.messaging.web.dto;

import java.time.Instant;
import java.util.UUID;

/** Preview of the last message in a conversation for list views. */
public record LastMessagePreview(
        UUID id,
        UUID senderId,
        String content,
        Instant createdAt) {

    public static LastMessagePreview from(com.socialhub.messaging.domain.Message m) {
        return new LastMessagePreview(m.getId(), m.getSenderId(), m.getContent(), m.getCreatedAt());
    }
}