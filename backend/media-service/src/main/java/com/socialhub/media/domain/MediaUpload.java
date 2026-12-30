package com.socialhub.media.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "media_upload")
public class MediaUpload {

    @Id
    private UUID id;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(name = "upload_expires_at", nullable = false)
    private Instant uploadExpiresAt;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private UploadStatus status;

    @Column(name = "declared_mime_type", nullable = false, length = 100)
    private String declaredMimeType;

    @Column(name = "declared_size_bytes", nullable = false)
    private Long declaredSizeBytes;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MediaUpload() {}

    public MediaUpload(
            UUID id,
            UUID mediaId,
            Instant uploadExpiresAt,
            String declaredMimeType,
            long declaredSizeBytes,
            Instant createdAt) {
        this.id = id;
        this.mediaId = mediaId;
        this.uploadExpiresAt = uploadExpiresAt;
        this.declaredMimeType = declaredMimeType;
        this.declaredSizeBytes = declaredSizeBytes;
        this.status = UploadStatus.INITIATED;
        this.createdAt = createdAt;
    }

    public void markCompleted(Instant when) {
        this.status = UploadStatus.COMPLETED;
        this.completedAt = when;
    }

    public void markRejected(Instant when) {
        this.status = UploadStatus.REJECTED;
        this.completedAt = when;
    }

    public void markExpired(Instant when) {
        this.status = UploadStatus.EXPIRED;
        this.completedAt = when;
    }

    public UUID getId() {
        return id;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public Instant getUploadExpiresAt() {
        return uploadExpiresAt;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }

    public UploadStatus getStatus() {
        return status;
    }

    public String getDeclaredMimeType() {
        return declaredMimeType;
    }

    public Long getDeclaredSizeBytes() {
        return declaredSizeBytes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
