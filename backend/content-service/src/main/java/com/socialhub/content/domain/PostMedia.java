package com.socialhub.content.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "post_media")
public class PostMedia {

    @Id
    private UUID id;

    @Column(name = "post_id", nullable = false)
    private UUID postId;

    @Column(name = "media_id", nullable = false)
    private UUID mediaId;

    @Column(nullable = false)
    private int position;

    protected PostMedia() {}

    public PostMedia(UUID id, UUID postId, UUID mediaId, int position) {
        this.id = id;
        this.postId = postId;
        this.mediaId = mediaId;
        this.position = position;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPostId() {
        return postId;
    }

    public UUID getMediaId() {
        return mediaId;
    }

    public int getPosition() {
        return position;
    }
}
