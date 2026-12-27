-- Numbered 14: the auth and verification folders share one Flyway history (verification uses 10 and 11).
-- Second verification step after the password for students and businesses (opt-in): an authenticator-app code
-- (TOTP, the secret lives in totp_secrets) or a one-time code sent by email.

CREATE TABLE second_factor_settings (
    user_id           uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    enabled           boolean     NOT NULL,
    preferred_method  text        NOT NULL,
    updated_at        timestamptz NOT NULL,
    CONSTRAINT second_factor_method_chk CHECK (preferred_method IN ('TOTP', 'EMAIL'))
);

-- One row per open question: a sign-in waiting for its second step (LOGIN, found by the hash of the challenge
-- token) or a settings change waiting for an email code (ENABLE_EMAIL, DISABLE; found by user and purpose).
-- The email code itself is only stored as a hash.
CREATE TABLE second_factor_challenges (
    id               uuid PRIMARY KEY,
    user_id          uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    purpose          text        NOT NULL,
    token_hash       text UNIQUE,
    client_app       text        NOT NULL,
    code_hash        text,
    code_expires_at  timestamptz,
    attempts         integer     NOT NULL DEFAULT 0,
    send_count       integer     NOT NULL DEFAULT 0,
    last_sent_at     timestamptz,
    expires_at       timestamptz NOT NULL,
    consumed_at      timestamptz,
    created_at       timestamptz NOT NULL,
    CONSTRAINT second_factor_purpose_chk CHECK (purpose IN ('LOGIN', 'ENABLE_EMAIL', 'DISABLE'))
);
CREATE INDEX second_factor_challenges_user_idx ON second_factor_challenges (user_id, purpose, created_at DESC);
