-- Deterministic sorted-participant key for DIRECT conversations (SRS 9.9).

ALTER TABLE conversation ADD COLUMN direct_key VARCHAR(80);

UPDATE conversation c
SET direct_key = pair.direct_key
FROM (
    SELECT p.conversation_id,
           string_agg(p.user_id::text, ':' ORDER BY p.user_id::text) AS direct_key
    FROM conversation_participant p
    JOIN conversation conv ON conv.id = p.conversation_id AND conv.type = 'DIRECT'
    GROUP BY p.conversation_id
    HAVING COUNT(*) = 2
) pair
WHERE c.id = pair.conversation_id;

-- Keep the oldest conversation per pair keyed; leave any legacy duplicates unkeyed.
UPDATE conversation c
SET direct_key = NULL
WHERE c.direct_key IS NOT NULL
  AND c.id <> (
      SELECT keep.id
      FROM conversation keep
      WHERE keep.direct_key = c.direct_key
      ORDER BY keep.created_at ASC, keep.id ASC
      LIMIT 1
  );

CREATE UNIQUE INDEX uq_conversation_direct_key
    ON conversation (direct_key)
    WHERE direct_key IS NOT NULL;
