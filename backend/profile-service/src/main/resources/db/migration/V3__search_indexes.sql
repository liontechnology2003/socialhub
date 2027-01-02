-- Enable pg_trgm extension for trigram-based fuzzy and substring user search
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Denormalized username copied from Auth Service on profile creation/sync
ALTER TABLE user_profile
    ADD COLUMN IF NOT EXISTS username VARCHAR(100);

-- Backfill existing profiles; historically the profile display name defaulted to the username
UPDATE user_profile
SET username = left(display_name, 100)
WHERE username IS NULL;

-- GIN trigram indexes accelerate both ILIKE substring matching and similarity ranking
CREATE INDEX IF NOT EXISTS idx_user_profile_display_name_trgm
    ON user_profile USING gin (display_name gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_user_profile_username_trgm
    ON user_profile USING gin (username gin_trgm_ops);
