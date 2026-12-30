package com.socialhub.messaging.web.dto;

import com.socialhub.messaging.domain.ConversationType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Detailed conversation response. */
public record ConversationResponse(
        UUID id,
        ConversationType type,
        String title,
        Instant createdAt,
        Instant updatedAt,
        List<UUID> participantIds) {

    public static ConversationResponse from(
            com.socialhub.messaging.domain.Conversation c, List<UUID> participantIds) {
        return new ConversationResponse(
                c.getId(), c.getType(), c.getTitle(), c.getCreatedAt(), c.getUpdatedAt(), participantIds);
    }
}
