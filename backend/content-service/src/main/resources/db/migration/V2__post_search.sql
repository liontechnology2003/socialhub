-- Add full-text search vector column to post table
-- Use TEXT for H2 compatibility, tsvector for PostgreSQL
ALTER TABLE post
    ADD COLUMN search_vector TEXT;

-- Create GIN index for fast full-text search (PostgreSQL only)
-- This will be skipped in H2
CREATE INDEX IF NOT EXISTS idx_post_search_vector ON post USING gin (to_tsvector('english', search_vector));

-- Function to update search_vector from body (PostgreSQL only)
CREATE OR REPLACE FUNCTION update_post_search_vector()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.search_vector := to_tsvector('english', COALESCE(NEW.body, ''));
    RETURN NEW;
END;
$$;

-- Trigger to automatically update search_vector on insert/update (PostgreSQL only)
DROP TRIGGER IF EXISTS trigger_update_post_search_vector ON post;
CREATE TRIGGER trigger_update_post_search_vector
    BEFORE INSERT OR UPDATE ON post
    FOR EACH ROW EXECUTE FUNCTION update_post_search_vector();

-- Backfill existing posts (PostgreSQL only)
UPDATE post SET search_vector = to_tsvector('english', COALESCE(body, ''));

-- Index for audience filtering in search queries
CREATE INDEX idx_post_audience_status ON post (audience, status);