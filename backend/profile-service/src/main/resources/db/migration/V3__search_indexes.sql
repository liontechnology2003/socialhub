-- Enable pg_trgm extension for trigram-based fuzzy search
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- GIN indexes for user search by display_name and username
-- These enable fast similarity searches using the % operator
CREATE INDEX IF NOT EXISTS idx_user_profile_display_name_trgm
    ON user_profile USING gin (display_name gin_trgm_ops);

-- Note: username is in the "user" table (auth service), not user_profile.
-- The search query joins to the user table for username matching.
-- If cross-database queries are needed, consider replicating username to user_profile
-- or using a search service that indexes across services.

-- For now, we add a username column to user_profile for denormalized search
-- This will be populated by the UserRegistered event listener
ALTER TABLE user_profile
    ADD COLUMN IF NOT EXISTS username VARCHAR(100);

-- Update existing rows with username from auth service (requires manual sync or migration script)
-- CREATE INDEX IF NOT EXISTS idx_user_profile_username_trgm
--     ON user_profile USING gin (username gin_trgm_ops);

-- Fallback: standard B-tree index for ILIKE searches
CREATE INDEX IF NOT EXISTS idx_user_profile_display_name_lower
    ON user_profile (lower(display_name));

-- Partial index for online users (already exists in V2)
-- CREATE INDEX idx_user_profile_online ON user_profile (online) WHERE online = TRUE;