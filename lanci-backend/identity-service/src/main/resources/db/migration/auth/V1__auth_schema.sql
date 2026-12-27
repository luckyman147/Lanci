-- identity_auth schema (auth module). Ids are UUIDs, times are timestamptz (UTC).

CREATE TABLE users (
    id                 uuid PRIMARY KEY,
    email              text        NOT NULL,
    password_hash      text,
    status             text        NOT NULL,
    email_verified_at  timestamptz,
    failed_attempts    integer     NOT NULL DEFAULT 0,
    locked_until       timestamptz,
    authz_version      bigint      NOT NULL DEFAULT 0,
    terms_version      text,
    terms_accepted_at  timestamptz,
    created_at         timestamptz NOT NULL,
    updated_at         timestamptz NOT NULL,
    CONSTRAINT users_status_chk CHECK (status IN ('PENDING_EMAIL', 'ACTIVE', 'LOCKED', 'SUSPENDED'))
);
-- one account per email, case-insensitive (EmailAddress already normalises to lower case)
CREATE UNIQUE INDEX users_email_uk ON users (lower(email));

-- Profile is part of the User aggregate: same primary key, same transaction.
CREATE TABLE user_profiles (
    user_id       uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    first_name    text        NOT NULL,
    last_name     text        NOT NULL,
    display_name  text        NOT NULL,
    locale        text        NOT NULL,
    created_at    timestamptz NOT NULL,
    updated_at    timestamptz NOT NULL,
    CONSTRAINT user_profiles_locale_chk CHECK (locale IN ('fr', 'en', 'ar'))
);

CREATE TABLE user_roles (
    user_id      uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    role         text        NOT NULL,
    assigned_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, role),
    CONSTRAINT user_roles_role_chk CHECK (role IN ('STUDENT', 'BUSINESS', 'REVIEWER', 'SUPPORT', 'ADMIN', 'SUPER_ADMIN'))
);

CREATE TABLE refresh_tokens (
    id                 uuid PRIMARY KEY,
    user_id            uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    family_id          uuid        NOT NULL,
    token_hash         text        NOT NULL UNIQUE,
    client_app         text        NOT NULL,
    issued_at          timestamptz NOT NULL,
    expires_at         timestamptz NOT NULL,
    family_expires_at  timestamptz,
    rotated_at         timestamptz,
    revoked_at         timestamptz
);
CREATE INDEX refresh_tokens_family_idx ON refresh_tokens (family_id);
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id);

CREATE TABLE email_tokens (
    id          uuid PRIMARY KEY,
    user_id     uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    type        text        NOT NULL,
    token_hash  text        NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz,
    created_at  timestamptz NOT NULL,
    CONSTRAINT email_tokens_type_chk CHECK (type IN ('CONFIRM', 'RESET', 'INVITE'))
);
CREATE INDEX email_tokens_user_idx ON email_tokens (user_id, type);

CREATE TABLE totp_secrets (
    user_id           uuid PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    secret_encrypted  text        NOT NULL,
    key_id            text        NOT NULL,
    confirmed_at      timestamptz,
    last_used_step    bigint      NOT NULL DEFAULT 0,
    created_at        timestamptz NOT NULL,
    updated_at        timestamptz NOT NULL
);

-- Transactional outbox (architecture v1.3 section 3.4). payload = {"data": {...}, "secrets": {...}};
-- "secrets" is removed from the row as soon as the event is SENT.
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

-- Access control: the catalog is written ONLY by the repeatable migration R__permission_catalog.sql.
CREATE TABLE permissions (
    code         text PRIMARY KEY,
    description  text    NOT NULL,
    sensitive    boolean NOT NULL DEFAULT false,
    sealed       boolean NOT NULL DEFAULT false,
    own_scope    boolean NOT NULL DEFAULT false
);

CREATE TABLE role_permissions (
    role             text NOT NULL,
    permission_code  text NOT NULL REFERENCES permissions (code),
    PRIMARY KEY (role, permission_code),
    CONSTRAINT role_permissions_role_chk CHECK (role IN ('STUDENT', 'BUSINESS', 'REVIEWER', 'SUPPORT', 'ADMIN', 'SUPER_ADMIN'))
);

CREATE TABLE permission_overrides (
    id               uuid PRIMARY KEY,
    user_id          uuid        NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    permission_code  text        NOT NULL REFERENCES permissions (code),
    effect           text        NOT NULL,
    reason           text        NOT NULL,
    granted_by       uuid        NOT NULL,
    created_at       timestamptz NOT NULL,
    expires_at       timestamptz,
    revoked_at       timestamptz,
    CONSTRAINT overrides_effect_chk CHECK (effect IN ('GRANT', 'DENY')),
    CONSTRAINT overrides_grant_expires_chk CHECK (effect = 'DENY' OR expires_at IS NOT NULL)
);
CREATE INDEX permission_overrides_user_idx ON permission_overrides (user_id);

-- Insert-only audit trail of access changes (no secrets).
CREATE TABLE authz_audit (
    id              uuid PRIMARY KEY,
    actor_id        uuid        NOT NULL,
    target_user_id  uuid        NOT NULL,
    action          text        NOT NULL,
    detail          jsonb       NOT NULL DEFAULT '{}'::jsonb,
    at              timestamptz NOT NULL
);
CREATE INDEX authz_audit_target_idx ON authz_audit (target_user_id, at);
