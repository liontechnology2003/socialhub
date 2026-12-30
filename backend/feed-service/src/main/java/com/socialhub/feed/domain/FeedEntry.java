package com.socialhub.feed.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "feed_entry")
public class FeedEntry {

    @Id
    private UUID id;

    @Column(name = "owner_user_id", nullable = false)
    private UUID ownerUserId;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "post_created_at", nullable = false)
    private Instant postCreatedAt;

    @Column(name = "inserted_at", nullable = false)
    private Instant insertedAt;

    protected FeedEntry() {}

    public FeedEntry(
            UUID id,
            UUID ownerUserId,
            UUID postId,
            UUID authorId,
            Instant postCreatedAt,
            Instant insertedAt) {
        this.id = id;
        this.ownerUserId = ownerUserId;
        this.postId = postId;
        this.authorId = authorId;
        this.postCreatedAt = postCreatedAt;
        this.insertedAt = insertedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerUserId() {
        return ownerUserId;
    }

    public UUID getPostId() {
        return postId;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public Instant getPostCreatedAt() {
        return postCreatedAt;
    }

    public Instant getInsertedAt() {
        return insertedAt;
    }
}
