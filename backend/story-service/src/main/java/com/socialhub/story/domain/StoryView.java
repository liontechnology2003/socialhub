package com.socialhub.story.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "story_view")
public class StoryView {

    @Id
    private UUID id;

    @Column(name = "story_id", nullable = false)
    private UUID storyId;

    @Column(name = "viewer_id", nullable = false)
    private UUID viewerId;

    @Column(name = "viewed_at", nullable = false)
    private Instant viewedAt;

    protected StoryView() {}

    public StoryView(UUID id, UUID storyId, UUID viewerId, Instant viewedAt) {
        this.id = id;
        this.storyId = storyId;
        this.viewerId = viewerId;
        this.viewedAt = viewedAt;
    }

    public UUID getId() {
        return id;
    }

    public UUID getStoryId() {
        return storyId;
    }

    public UUID getViewerId() {
        return viewerId;
    }

    public Instant getViewedAt() {
        return viewedAt;
    }
}
