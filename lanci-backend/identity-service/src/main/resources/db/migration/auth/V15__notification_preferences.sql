-- Numbered 15 (the auth and verification folders share one Flyway history).
-- Which kinds of email a person turned off. Only the turned-off ones are stored: no row means "on".
-- Security and account emails (confirmation, password reset, verification codes, suspension) cannot be turned off.
CREATE TABLE muted_notifications (
    user_id   uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    category  text        NOT NULL,
    muted_at  timestamptz NOT NULL,
    PRIMARY KEY (user_id, category),
    CONSTRAINT muted_notifications_category_chk
        CHECK (category IN ('VERIFICATION', 'APPLICATIONS', 'MESSAGES', 'JOBS', 'MODERATION'))
);
