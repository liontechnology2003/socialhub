-- Feed Service schema (SRS §9.7) + local connection projection + idempotency.

CREATE TABLE feed_entry (
    id UUID PRIMARY KEY,
    owner_user_id UUID NOT NULL,
    post_id UUID NOT NULL,
    author_id UUID NOT NULL,
    post_created_at TIMESTAMPTZ NOT NULL,
    inserted_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_feed_entry_owner_post UNIQUE (owner_user_id, post_id)
);

CREATE INDEX idx_feed_entry_owner_created ON feed_entry (owner_user_id, post_created_at DESC, id DESC);
CREATE INDEX idx_feed_entry_post ON feed_entry (post_id);

CREATE TABLE feed_edge (
    id UUID PRIMARY KEY,
    owner_user_id UUID NOT NULL,
    author_id UUID NOT NULL,
    relation_type VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_feed_edge UNIQUE (owner_user_id, author_id, relation_type),
    CONSTRAINT ck_feed_edge_type CHECK (relation_type IN ('FRIEND', 'FOLLOW'))
);

CREATE INDEX idx_feed_edge_author ON feed_edge (author_id);

CREATE TABLE feed_checkpoint (
    owner_user_id UUID PRIMARY KEY,
    last_processed_event_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE processed_event (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);
