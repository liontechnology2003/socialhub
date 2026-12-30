package com.socialhub.story.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "story")
public class Story {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(length = 500)
    private String caption;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Audience audience;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StoryStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    protected Story() {}

    public Story(
            UUID id,
            UUID ownerId,
            UUID mediaId,
            String caption,
            Audience audience,
            Instant createdAt,
            Instant expiresAt) {
        this.id = id;
        this.ownerId = ownerId;
        this.mediaId = mediaId;
        this.caption = caption;
        this.audience = audience;
        this.status = StoryStatus.ACTIVE;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public String getCaption() {
        return caption;
    }

    public Audience getAudience() {
        return audience;
    }

    public StoryStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public void delete() {
        this.status = StoryStatus.DELETED;
    }

    public boolean isActiveAt(Instant now) {
        return status == StoryStatus.ACTIVE && expiresAt.isAfter(now);
    }
}
