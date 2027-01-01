package com.socialhub.messaging.domain;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;

/** A participant in a conversation, tracking when they joined and last read. */
@Entity
@Table(name = "conversation_participant")
@IdClass(ConversationParticipantId.class)
public class ConversationParticipant {

    @Id
    @Column(name = "conversation_id")
    private UUID conversationId;

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "joined_at", nullable = false)
    private Instant joinedAt;

    @Column(name = "last_read_at")
    private Instant lastReadAt;

    /** Watermark message that the participant has read up to, inclusive. */
    @Column(name = "last_read_message_id")
    private UUID lastReadMessageId;

    protected ConversationParticipant() {}

    public ConversationParticipant(
            UUID conversationId, UUID userId, Instant joinedAt, Instant lastReadAt) {
        this(conversationId, userId, joinedAt, lastReadAt, null);
    }

    public ConversationParticipant(
            UUID conversationId, UUID userId, Instant joinedAt, Instant lastReadAt, UUID lastReadMessageId) {
        this.conversationId = conversationId;
        this.userId = userId;
        this.joinedAt = joinedAt;
        this.lastReadAt = lastReadAt;
        this.lastReadMessageId = lastReadMessageId;
    }

    public UUID getConversationId() { return conversationId; }
    public UUID getUserId() { return userId; }
    public Instant getJoinedAt() { return joinedAt; }
    public Instant getLastReadAt() { return lastReadAt; }
    public UUID getLastReadMessageId() { return lastReadMessageId; }

    public void markRead() { this.lastReadAt = Instant.now(); }

    public void advanceRead(Instant readAt, UUID messageId) {
        this.lastReadAt = readAt;
        this.lastReadMessageId = messageId;
    }
}
