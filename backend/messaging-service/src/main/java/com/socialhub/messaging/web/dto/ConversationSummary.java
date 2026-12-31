package com.socialhub.messaging.web.dto;

import com.socialhub.messaging.domain.ConversationType;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Summary of a conversation for list views. */
public record ConversationSummary(
        UUID id,
        ConversationType type,
        String title,
        Instant updatedAt,
        List<UUID> participantIds,
        LastMessagePreview lastMessage,
        int unreadCount) {

    public static ConversationSummary from(
            com.socialhub.messaging.domain.Conversation c,
            List<UUID> participantIds,
            LastMessagePreview lastMessage,
            int unreadCount) {
        return new ConversationSummary(c.getId(), c.getType(), c.getTitle(), c.getUpdatedAt(), participantIds, lastMessage, unreadCount);
    }

    /** Convenience factory when no enrichment is available. */
    public static ConversationSummary basic(
            com.socialhub.messaging.domain.Conversation c,
            List<UUID> participantIds) {
        return new ConversationSummary(c.getId(), c.getType(), c.getTitle(), c.getUpdatedAt(), participantIds, null, 0);
    }
}
