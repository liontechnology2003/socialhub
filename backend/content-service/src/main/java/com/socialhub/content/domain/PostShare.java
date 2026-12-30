package com.socialhub.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "post_share")
public class PostShare {

    @Id
    private UUID id;

    @Column(name = "original_post_id", nullable = false)
    private UUID originalPostId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(length = 500)
    private String message;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected PostShare() {}

    public PostShare(UUID id, UUID originalPostId, UUID userId, String message, Instant createdAt) {
        this.id = id;
        this.originalPostId = originalPostId;
        this.userId = userId;
        this.message = message;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOriginalPostId() {
        return originalPostId;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getMessage() {
        return message;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
