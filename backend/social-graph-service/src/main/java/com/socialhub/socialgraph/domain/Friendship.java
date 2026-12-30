package com.socialhub.socialgraph.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "friendship")
public class Friendship {

    @Id
    private UUID id;

    @Column(name = "user_low_id", nullable = false)
    private UUID userLowId;

    @Column(name = "user_high_id", nullable = false)
    private UUID userHighId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Friendship() {}

    public Friendship(UUID id, UUID userLowId, UUID userHighId, Instant createdAt) {
        this.id = id;
        this.userLowId = userLowId;
        this.userHighId = userHighId;
        this.createdAt = createdAt;
    }

    public static Friendship between(UUID id, UUID first, UUID second, Instant createdAt) {
        return new Friendship(id, UuidOrder.low(first, second), UuidOrder.high(first, second), createdAt);
    }

    public UUID getId() {
        return id;
    }

    public UUID getUserLowId() {
        return userLowId;
    }

    public UUID getUserHighId() {
        return userHighId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public UUID otherUser(UUID userId) {
        return userLowId.equals(userId) ? userHighId : userLowId;
    }
}
