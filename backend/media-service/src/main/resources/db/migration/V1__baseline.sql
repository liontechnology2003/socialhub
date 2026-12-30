-- Media Service schema (SRS §9.5) + transactional outbox.

CREATE TABLE media_asset (
    id UUID PRIMARY KEY,
    owner_id UUID NOT NULL,
    object_key VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100),
    size_bytes BIGINT,
    width INTEGER,
    height INTEGER,
    checksum VARCHAR(64),
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_media_asset_object_key UNIQUE (object_key),
    CONSTRAINT ck_media_asset_status CHECK (status IN ('PENDING', 'READY', 'REJECTED')),
    CONSTRAINT ck_media_asset_size CHECK (size_bytes IS NULL OR size_bytes > 0),
    CONSTRAINT ck_media_asset_dimensions CHECK (
        (width IS NULL AND height IS NULL) OR (width > 0 AND height > 0)
    )
);

CREATE INDEX idx_media_asset_owner_status ON media_asset (owner_id, status);

CREATE TABLE media_upload (
    id UUID PRIMARY KEY,
    media_id UUID NOT NULL REFERENCES media_asset (id) ON DELETE CASCADE,
    upload_expires_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    status VARCHAR(16) NOT NULL,
    declared_mime_type VARCHAR(100) NOT NULL,
    declared_size_bytes BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_media_upload_status CHECK (status IN ('INITIATED', 'COMPLETED', 'REJECTED', 'EXPIRED')),
    CONSTRAINT ck_media_upload_size CHECK (declared_size_bytes > 0)
);

CREATE INDEX idx_media_upload_status_expiry ON media_upload (status, upload_expires_at);
CREATE INDEX idx_media_upload_media ON media_upload (media_id);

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
