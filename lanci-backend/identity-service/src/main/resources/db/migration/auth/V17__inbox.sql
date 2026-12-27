-- Numbered 17 (the auth and verification folders share one Flyway history).
-- The bell of the web app: what happened that a person should know about. The server keeps the kind of event and
-- its values (titles, names, ids), never the sentence: the web app writes it in the person's language.
CREATE TABLE inbox (
    id            uuid PRIMARY KEY,
    user_id       uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category      text        NOT NULL,
    type          text        NOT NULL,
    params        jsonb       NOT NULL DEFAULT '{}'::jsonb,
    -- while one is unread, a second event with the same key (messages of one conversation) updates it
    collapse_key  text,
    created_at    timestamptz NOT NULL,
    read_at       timestamptz
);
CREATE INDEX inbox_user_idx ON inbox (user_id, created_at DESC);
CREATE INDEX inbox_unread_idx ON inbox (user_id) WHERE read_at IS NULL;
CREATE UNIQUE INDEX inbox_collapse_uk ON inbox (user_id, collapse_key) WHERE read_at IS NULL AND collapse_key IS NOT NULL;
