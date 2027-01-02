-- Add full-text search vector column to post table (PostgreSQL)
ALTER TABLE post
    ADD COLUMN search_vector tsvector;

-- GIN index directly on the tsvector column for fast full-text search
CREATE INDEX idx_post_search_vector ON post USING gin (search_vector);

-- Function to keep search_vector in sync with body
CREATE OR REPLACE FUNCTION update_post_search_vector()
RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.search_vector := to_tsvector('english', COALESCE(NEW.body, ''));
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trigger_update_post_search_vector ON post;
CREATE TRIGGER trigger_update_post_search_vector
    BEFORE INSERT OR UPDATE ON post
    FOR EACH ROW EXECUTE FUNCTION update_post_search_vector();

-- Backfill existing posts
UPDATE post SET search_vector = to_tsvector('english', COALESCE(body, ''));

-- Index for audience filtering in search queries
CREATE INDEX idx_post_audience_status ON post (audience, status);
