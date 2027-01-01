-- Add presence tracking columns to user_profile

ALTER TABLE user_profile
    ADD COLUMN online BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN last_seen_at TIMESTAMPTZ;

CREATE INDEX idx_user_profile_online ON user_profile (online) WHERE online = TRUE;