-- Per-message read watermark and query indexes.

ALTER TABLE conversation_participant ADD COLUMN last_read_message_id UUID;

CREATE INDEX IF NOT EXISTS idx_message_conversation_created_id
    ON message (conversation_id, created_at DESC, id DESC);

CREATE INDEX IF NOT EXISTS idx_conversation_updated_at
    ON conversation (updated_at DESC);

CREATE INDEX IF NOT EXISTS idx_conversation_participant_user_id
    ON conversation_participant (user_id);
