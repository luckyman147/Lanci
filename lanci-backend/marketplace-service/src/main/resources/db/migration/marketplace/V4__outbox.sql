-- Transactional outbox: an event is written in the same transaction as the change it announces, then a relay
-- hands it to the message broker. payload = {"data": {...}, "secrets": {...}}.
CREATE TABLE outbox_events (
    id               uuid PRIMARY KEY,
    type             text        NOT NULL,
    payload          jsonb       NOT NULL,
    status           text        NOT NULL,
    attempts         integer     NOT NULL DEFAULT 0,
    next_attempt_at  timestamptz NOT NULL,
    last_error       text,
    trace_id         text,
    created_at       timestamptz NOT NULL,
    sent_at          timestamptz,
    CONSTRAINT outbox_status_chk CHECK (status IN ('NEW', 'SENT', 'FAILED'))
);
CREATE INDEX outbox_due_idx ON outbox_events (next_attempt_at) WHERE status = 'NEW';
