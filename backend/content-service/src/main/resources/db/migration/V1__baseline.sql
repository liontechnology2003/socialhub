-- Content Service schema (SRS §9.6) + transactional outbox.

CREATE TABLE post (
    id UUID PRIMARY KEY,
    author_id UUID NOT NULL,
    group_id UUID NULL,
    body VARCHAR(2000),
    audience VARCHAR(16) NOT NULL,
    status VARCHAR(16) NOT NULL,
    comments_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_post_audience CHECK (audience IN ('PUBLIC', 'FRIENDS', 'FOLLOWERS', 'ONLY_ME')),
    CONSTRAINT ck_post_status CHECK (status IN ('PUBLISHED', 'HIDDEN', 'REMOVED'))
);

CREATE INDEX idx_post_author_created ON post (author_id, created_at DESC, id DESC);

CREATE TABLE post_media (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    media_id UUID NOT NULL,
    position INTEGER NOT NULL,
    CONSTRAINT uq_post_media_post_position UNIQUE (post_id, position),
    CONSTRAINT uq_post_media_post_media UNIQUE (post_id, media_id),
    CONSTRAINT ck_post_media_position CHECK (position >= 0)
);

CREATE INDEX idx_post_media_media ON post_media (media_id);

CREATE TABLE comment (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    author_id UUID NOT NULL,
    parent_comment_id UUID NULL REFERENCES comment (id) ON DELETE CASCADE,
    body VARCHAR(1000) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_comment_status CHECK (status IN ('ACTIVE', 'DELETED')),
    CONSTRAINT ck_comment_body_not_blank CHECK (length(trim(body)) > 0)
);

CREATE INDEX idx_comment_post_created ON comment (post_id, created_at ASC, id ASC);

CREATE TABLE reaction (
    id UUID PRIMARY KEY,
    post_id UUID NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    reaction_type VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_reaction_post_user UNIQUE (post_id, user_id),
    CONSTRAINT ck_reaction_type CHECK (reaction_type IN ('LIKE', 'LOVE', 'HAHA', 'WOW', 'SAD', 'ANGRY'))
);

CREATE INDEX idx_reaction_post ON reaction (post_id);

CREATE TABLE post_share (
    id UUID PRIMARY KEY,
    original_post_id UUID NOT NULL REFERENCES post (id) ON DELETE CASCADE,
    user_id UUID NOT NULL,
    message VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_post_share_post ON post_share (original_post_id);
CREATE INDEX idx_post_share_user ON post_share (user_id);

CREATE TABLE content_report (
    id UUID PRIMARY KEY,
    reporter_id UUID NOT NULL,
    resource_type VARCHAR(16) NOT NULL,
    resource_id UUID NOT NULL,
    reason VARCHAR(500) NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_content_report_type CHECK (resource_type IN ('POST', 'COMMENT')),
    CONSTRAINT ck_content_report_status CHECK (status IN ('OPEN', 'REVIEWING', 'RESOLVED', 'DISMISSED'))
);

CREATE INDEX idx_content_report_status_created ON content_report (status, created_at);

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
