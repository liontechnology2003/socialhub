-- Profile Service schema (SRS §9.3) + inbox/outbox support.

CREATE TABLE user_profile (
    user_id UUID PRIMARY KEY,
    display_name VARCHAR(100) NOT NULL,
    bio VARCHAR(500),
    avatar_media_id UUID,
    cover_media_id UUID,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE privacy_settings (
    user_id UUID PRIMARY KEY REFERENCES user_profile (user_id) ON DELETE CASCADE,
    account_visibility VARCHAR(16) NOT NULL,
    message_permission VARCHAR(24) NOT NULL,
    show_activity BOOLEAN NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_privacy_account_visibility CHECK (account_visibility IN ('PUBLIC', 'PRIVATE')),
    CONSTRAINT ck_privacy_message_permission CHECK (message_permission IN ('EVERYONE', 'FOLLOWERS', 'NOBODY'))
);

CREATE TABLE processed_event (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);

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
