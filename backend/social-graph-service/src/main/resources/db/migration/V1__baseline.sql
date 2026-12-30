-- Social Graph Service schema (SRS §9.4) + transactional outbox.

CREATE TABLE friend_request (
    id UUID PRIMARY KEY,
    sender_id UUID NOT NULL,
    recipient_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    responded_at TIMESTAMPTZ,
    CONSTRAINT ck_friend_request_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_friend_request_not_self CHECK (sender_id <> recipient_id)
);

-- At most one pending request per unordered user pair (BR-10).
CREATE UNIQUE INDEX uq_friend_request_pending_pair
    ON friend_request (LEAST(sender_id, recipient_id), GREATEST(sender_id, recipient_id))
    WHERE status = 'PENDING';

CREATE INDEX idx_friend_request_recipient_status ON friend_request (recipient_id, status);
CREATE INDEX idx_friend_request_sender_status ON friend_request (sender_id, status);

CREATE TABLE friendship (
    id UUID PRIMARY KEY,
    user_low_id UUID NOT NULL,
    user_high_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_friendship_order CHECK (user_low_id < user_high_id),
    CONSTRAINT uq_friendship_pair UNIQUE (user_low_id, user_high_id)
);

CREATE INDEX idx_friendship_high ON friendship (user_high_id);

CREATE TABLE follow_relationship (
    id UUID PRIMARY KEY,
    follower_id UUID NOT NULL,
    followee_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_follow_status CHECK (status IN ('PENDING', 'ACTIVE')),
    CONSTRAINT ck_follow_not_self CHECK (follower_id <> followee_id),
    CONSTRAINT uq_follow_pair UNIQUE (follower_id, followee_id)
);

CREATE INDEX idx_follow_followee_status ON follow_relationship (followee_id, status);
CREATE INDEX idx_follow_follower_status ON follow_relationship (follower_id, status);

CREATE TABLE user_block (
    blocker_id UUID NOT NULL,
    blocked_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (blocker_id, blocked_id),
    CONSTRAINT ck_user_block_not_self CHECK (blocker_id <> blocked_id)
);

CREATE INDEX idx_user_block_blocked ON user_block (blocked_id);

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
