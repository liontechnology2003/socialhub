package com.socialhub.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "post")
public class Post {

    @Id
    private UUID id;

    @Column(name = "author_id", nullable = false)
    private UUID authorId;

    @Column(name = "group_id")
    private UUID groupId;

    @Column(length = 2000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Audience audience;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private PostStatus status;

    @Column(name = "comments_enabled", nullable = false)
    private boolean commentsEnabled;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "search_vector", columnDefinition = "TEXT")
    private String searchVector;

    protected Post() {}

    public Post(
            UUID id,
            UUID authorId,
            String body,
            Audience audience,
            boolean commentsEnabled,
            Instant createdAt) {
        this.id = id;
        this.authorId = authorId;
        this.body = body;
        this.audience = audience;
        this.status = PostStatus.PUBLISHED;
        this.commentsEnabled = commentsEnabled;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
    }

    public void update(
            String body, boolean bodyChanged, Audience audience, Boolean commentsEnabled, Instant when) {
        if (bodyChanged) {
            this.body = body;
        }
        if (audience != null) {
            this.audience = audience;
        }
        if (commentsEnabled != null) {
            this.commentsEnabled = commentsEnabled;
        }
        this.updatedAt = when;
    }

    public UUID getId() {
        return id;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public UUID getGroupId() {
        return groupId;
    }

    public String getBody() {
        return body;
    }

    public Audience getAudience() {
        return audience;
    }

    public PostStatus getStatus() {
        return status;
    }

    public boolean isCommentsEnabled() {
        return commentsEnabled;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getSearchVector() {
        return searchVector;
    }

    public void setSearchVector(String searchVector) {
        this.searchVector = searchVector;
    }
}
