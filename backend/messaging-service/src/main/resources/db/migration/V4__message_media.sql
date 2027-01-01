-- Add media support to messages

ALTER TABLE message
    ADD COLUMN media_id UUID,
    ADD COLUMN message_type VARCHAR(16) NOT NULL DEFAULT 'TEXT';

-- Update existing messages to have TEXT type
UPDATE message SET message_type = 'TEXT' WHERE message_type IS NULL;

-- Add check constraint for message_type
ALTER TABLE message
    ADD CONSTRAINT ck_message_type CHECK (message_type IN ('TEXT', 'MEDIA', 'AUDIO', 'SYSTEM'));

-- Index for media lookups
CREATE INDEX idx_message_media_id ON message (media_id) WHERE media_id IS NOT NULL;