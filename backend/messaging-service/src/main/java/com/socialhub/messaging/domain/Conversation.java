package com.socialhub.messaging.domain;

import java.time.Instant;
import java.util.UUID;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A conversation between one or more users (direct message or group chat). */
@Entity
@Table(name = "conversation")
public class Conversation {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "type", nullable = false)
    private ConversationType type;

    @Column(name = "title", length = 200)
    private String title;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** Deterministic sorted-participant key for DIRECT conversations (nullable for groups). */
    @Column(name = "direct_key", length = 80, unique = true)
    private String directKey;

    protected Conversation() {}

    public Conversation(UUID id, ConversationType type, String title, Instant createdAt, Instant updatedAt) {
        this(id, type, title, createdAt, updatedAt, null);
    }

    public Conversation(
            UUID id,
            ConversationType type,
            String title,
            Instant createdAt,
            Instant updatedAt,
            String directKey) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.directKey = directKey;
    }

    public UUID getId() { return id; }
    public ConversationType getType() { return type; }
    public String getTitle() { return title; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getDirectKey() { return directKey; }

    public void touch() { this.updatedAt = Instant.now(); }
}
