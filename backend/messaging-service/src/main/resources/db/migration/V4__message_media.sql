-- Add media and audio support to messages (idempotent)

DO $$
BEGIN
    -- Add media_id column if not exists
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'message' AND column_name = 'media_id'
    ) THEN
        ALTER TABLE message ADD COLUMN media_id UUID;
    END IF;

    -- Add message_type column if not exists
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'message' AND column_name = 'message_type'
    ) THEN
        ALTER TABLE message ADD COLUMN message_type VARCHAR(16) NOT NULL DEFAULT 'TEXT';
    END IF;

    -- Add duration_seconds column if not exists
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns 
        WHERE table_name = 'message' AND column_name = 'duration_seconds'
    ) THEN
        ALTER TABLE message ADD COLUMN duration_seconds INTEGER;
    END IF;
END $$;

-- Update existing messages to have TEXT type (only where null)
UPDATE message SET message_type = 'TEXT' WHERE message_type IS NULL;

-- Add check constraint for message_type (if not exists)
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.table_constraints 
        WHERE table_name = 'message' AND constraint_name = 'ck_message_type'
    ) THEN
        ALTER TABLE message
            ADD CONSTRAINT ck_message_type CHECK (message_type IN ('TEXT', 'MEDIA', 'AUDIO', 'SYSTEM'));
    END IF;
END $$;

-- Index for media lookups (if not exists)
CREATE INDEX IF NOT EXISTS idx_message_media_id ON message (media_id) WHERE media_id IS NOT NULL;