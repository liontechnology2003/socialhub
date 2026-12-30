-- Story Service schema (SRS §9.8) + transactional outbox.

CREATE TABLE story (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    media_id UUID NOT NULL,
    caption VARCHAR(500),
    audience VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_story_audience CHECK (audience IN ('PUBLIC', 'FRIENDS', 'FOLLOWERS', 'ONLY_ME')),
    CONSTRAINT ck_story_status CHECK (status IN ('ACTIVE', 'DELETED')),
    CONSTRAINT ck_story_expiry CHECK (expires_at > created_at)
);

CREATE INDEX idx_story_owner_created ON story (owner_id, created_at DESC);
CREATE INDEX idx_story_expires ON story (expires_at);
CREATE INDEX idx_story_media ON story (media_id);

CREATE TABLE story_view (
    id UUID PRIMARY KEY,
    story_id UUID NOT NULL REFERENCES story (id) ON DELETE CASCADE,
    viewer_id UUID NOT NULL,
    viewed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_story_view_story_viewer UNIQUE (story_id, viewer_id)
);

CREATE INDEX idx_story_view_story_viewed ON story_view (story_id, viewed_at);

CREATE TABLE outbox_event (
    id UUID PRIMARY KEY,
    event_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    aggregate_id UUID NOT NULL,
    correlation_id VARCHAR(128),
    occurred_at TIMESTAMPTZ NOT NULL,
    envelope TEXT NOT NULL,
    published_at TIMESTAMPTZ,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    CONSTRAINT uq_outbox_event_event_id UNIQUE (event_id)
);

CREATE INDEX idx_outbox_event_pending ON outbox_event (status, occurred_at);
