package com.socialhub.profile.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_profile")
public class UserProfile {

    @Id
    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "display_name", nullable = false, length = 100)
    private String displayName;

    @Column(length = 500)
    private String bio;

    @Column(name = "avatar_media_id")
    private UUID avatarMediaId;

    @Column(name = "cover_media_id")
    private UUID coverMediaId;

    @Column(name = "username", length = 100)
    private String username;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "online", nullable = false)
    private boolean online;

    @Column(name = "last_seen_at")
    private Instant lastSeenAt;

    protected UserProfile() {}

    public UserProfile(UUID userId, String displayName, Instant createdAt) {
        this(userId, displayName, displayName, createdAt);
    }

    public UserProfile(UUID userId, String displayName, String username, Instant createdAt) {
        this.userId = userId;
        this.displayName = displayName;
        this.username = username;
        this.createdAt = createdAt;
        this.updatedAt = createdAt;
        this.online = false;
        this.lastSeenAt = null;
    }

    public UUID getUserId() {
        return userId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getBio() {
        return bio;
    }

    public UUID getAvatarMediaId() {
        return avatarMediaId;
    }

    public UUID getCoverMediaId() {
        return coverMediaId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public boolean isOnline() {
        return online;
    }

    public void setOnline(boolean online) {
        this.online = online;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(Instant lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public void update(
            String displayName,
            String bio,
            UUID avatarMediaId,
            UUID coverMediaId,
            Instant now) {
        if (displayName != null) {
            this.displayName = displayName;
        }
        if (bio != null) {
            this.bio = bio;
        }
        if (avatarMediaId != null) {
            this.avatarMediaId = avatarMediaId;
        }
        if (coverMediaId != null) {
            this.coverMediaId = coverMediaId;
        }
        this.updatedAt = now;
    }

    public void updateUsername(String username, Instant now) {
        if (username != null) {
            this.username = username;
            this.updatedAt = now;
        }
    }

    public void updatePresence(boolean online, Instant now) {
        this.online = online;
        if (!online) {
            this.lastSeenAt = now;
        }
        this.updatedAt = now;
    }
}