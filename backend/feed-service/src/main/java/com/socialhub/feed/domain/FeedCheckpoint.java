package com.socialhub.feed.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "feed_checkpoint")
public class FeedCheckpoint {

    @Id
    @Column(name = "owner_user_id")
    private UUID ownerUserId;

    @Column(name = "last_processed_event_at", nullable = false)
    private Instant lastProcessedEventAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FeedCheckpoint() {}

    public FeedCheckpoint(UUID ownerUserId, Instant lastProcessedEventAt, Instant updatedAt) {
        this.ownerUserId = ownerUserId;
        this.lastProcessedEventAt = lastProcessedEventAt;
        this.updatedAt = updatedAt;
    }

    public void advance(Instant eventAt, Instant now) {
        if (eventAt.isAfter(this.lastProcessedEventAt)) {
            this.lastProcessedEventAt = eventAt;
        }
        this.updatedAt = now;
    }
}
