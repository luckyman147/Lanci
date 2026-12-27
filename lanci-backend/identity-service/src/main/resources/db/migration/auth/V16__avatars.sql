-- Numbered 16 (the auth and verification folders share one Flyway history).
-- The picture of a person: a small JPEG or PNG (the web app shrinks it first). The profile only keeps its random id,
-- which is also its public address, so a changed picture gets a new address and caches never show the old one.
CREATE TABLE user_avatars (
    avatar_id     uuid PRIMARY KEY,
    user_id       uuid        NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    content_type  text        NOT NULL,
    data          bytea       NOT NULL,
    created_at    timestamptz NOT NULL,
    CONSTRAINT user_avatars_type_chk CHECK (content_type IN ('image/jpeg', 'image/png')),
    CONSTRAINT user_avatars_size_chk CHECK (octet_length(data) <= 524288)
);

ALTER TABLE user_profiles ADD COLUMN avatar_id uuid;
