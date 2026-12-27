-- Numbered 12 on purpose: the auth and verification folders share one Flyway history, which already holds
-- versions 10 and 11 (verification). A lower number would be refused on every database that exists.
-- Back office: one activity log for every admin action, platform settings and the lists the forms read.

-- Insert-only, like authz_audit: the runtime role may add rows and read them, never change or delete them.
CREATE TABLE audit_log (
  id          uuid PRIMARY KEY,
  actor_id    uuid,
  action      text        NOT NULL,
  target_type text        NOT NULL,
  target_id   text,
  reason      text,
  detail      jsonb       NOT NULL DEFAULT '{}'::jsonb,
  at          timestamptz NOT NULL
);
CREATE INDEX audit_log_at_idx ON audit_log (at DESC);
CREATE INDEX audit_log_actor_idx ON audit_log (actor_id, at DESC);
CREATE INDEX audit_log_action_idx ON audit_log (action, at DESC);

-- Values other services read (AI daily limit, how long a review stays private, chat speed limit).
-- The allowed range of each key lives in code; the table only holds the chosen value.
CREATE TABLE platform_settings (
  key        text PRIMARY KEY,
  value      text        NOT NULL,
  updated_by uuid,
  updated_at timestamptz NOT NULL
);

-- Lists shown in forms (schools, fields of study). A value is deactivated, never deleted, so old records stay readable.
CREATE TABLE list_items (
  id         uuid PRIMARY KEY,
  list_name  text        NOT NULL CHECK (list_name IN ('schools', 'fields')),
  value      text        NOT NULL CHECK (char_length(value) BETWEEN 2 AND 80),
  active     boolean     NOT NULL DEFAULT true,
  sort_order int         NOT NULL DEFAULT 0,
  created_at timestamptz NOT NULL,
  UNIQUE (list_name, value)
);

INSERT INTO list_items (id, list_name, value, sort_order, created_at)
SELECT gen_random_uuid(), 'schools', v.value, v.ord, now()
FROM (VALUES ('ISTICOM Sousse', 1), ('ESPRIT Tunis', 2), ('ISG Sousse', 3), ('FST Tunis', 4), ('ISET Sfax', 5),
             ('IHEC Carthage', 6), ('ENIT Tunis', 7), ('INSAT Tunis', 8), ('Université de Sousse', 9),
             ('Université de Sfax', 10), ('Université de Monastir', 11)) AS v(value, ord);

INSERT INTO list_items (id, list_name, value, sort_order, created_at)
SELECT gen_random_uuid(), 'fields', v.value, v.ord, now()
FROM (VALUES ('Computer science', 1), ('Business management', 2), ('Marketing', 3),
             ('Design and communication', 4), ('Engineering', 5), ('Languages', 6), ('Law', 7)) AS v(value, ord);

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'identity_auth_app') THEN
    REVOKE UPDATE, DELETE, TRUNCATE ON audit_log FROM identity_auth_app;
  END IF;
END
$$;
