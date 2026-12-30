package com.socialhub.messaging.domain;

import java.io.Serializable;
import java.util.Objects;
import java.util.UUID;

/** Composite key for {@link ConversationParticipant}. */
public class ConversationParticipantId implements Serializable {

    private UUID conversationId;
    private UUID userId;

    public ConversationParticipantId() {}

    public ConversationParticipantId(UUID conversationId, UUID userId) {
        this.conversationId = conversationId;
        this.userId = userId;
    }

    public UUID getConversationId() { return conversationId; }
    public void setConversationId(UUID conversationId) { this.conversationId = conversationId; }
    public UUID getUserId() { return userId; }
    public void setUserId(UUID userId) { this.userId = userId; }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ConversationParticipantId that)) return false;
        return Objects.equals(conversationId, that.conversationId) && Objects.equals(userId, that.userId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(conversationId, userId);
    }
}
