-- Notification Service schema (SRS §9.9) + transactional outbox.

CREATE TABLE notification (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content TEXT NOT NULL,
    related_entity_type VARCHAR(64),
    related_entity_id UUID,
    read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ,
    CONSTRAINT ck_notification_type CHECK (type IN ('SYSTEM', 'FRIEND_REQUEST', 'FOLLOW', 'LIKE', 'COMMENT', 'MENTION', 'STORY', 'MESSAGE', 'WELCOME'))
);

CREATE INDEX idx_notification_user_created ON notification (user_id, created_at DESC);
CREATE INDEX idx_notification_user_unread ON notification (user_id, read) WHERE read = FALSE;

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
