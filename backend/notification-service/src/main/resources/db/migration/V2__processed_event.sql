-- Durable processed-event tracking for idempotent notification consumption
-- (SRS §9.10, BR-36, FR-07.5).

CREATE TABLE processed_event (
    event_id UUID PRIMARY KEY,
    processed_at TIMESTAMPTZ NOT NULL
);
