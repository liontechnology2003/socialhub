package com.socialhub.feed.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "feed_edge")
public class FeedEdge {

    @Id
    private UUID id;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "relation_type", nullable = false, length = 16)
    private RelationType relationType;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected FeedEdge() {}

    public FeedEdge(
            UUID id, UUID ownerUserId, UUID authorId, RelationType relationType, Instant createdAt) {
        this.id = id;
        this.ownerUserId = ownerUserId;
        this.authorId = authorId;
        this.relationType = relationType;
        this.createdAt = createdAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public RelationType getRelationType() {
        return relationType;
    }
}
