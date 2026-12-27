-- Sprint 2: student verification. Kept in its own migration folder, with no foreign key to the auth
-- tables, so the module can move to its own database (architecture v1.3, section 5.4) without a rewrite.

CREATE TABLE verification_cases (
  id              uuid PRIMARY KEY,
  student_id      uuid        NOT NULL UNIQUE,
  status          text        NOT NULL CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED', 'EXPIRED')),
  full_name       text,
  cin_encrypted   text,
  cin_hash        text,
  cin_last_digits text,
  birth_date      date,
  phone           text,
  school          text,
  field_of_study  text,
  student_number  text,
  academic_year   text,
  card_expiry     date,
  consent_version text,
  consent_at      timestamptz,
  attempt         int         NOT NULL DEFAULT 1,
  rejection_count int         NOT NULL DEFAULT 0,
  escalated       boolean     NOT NULL DEFAULT false,
  submitted_at    timestamptz,
  decided_at      timestamptz,
  decided_by      uuid,
  reject_reason   text,
  reviewer_note   text,
  claimed_by      uuid,
  claimed_by_name text,
  claimed_until   timestamptz,
  created_at      timestamptz NOT NULL,
  updated_at      timestamptz NOT NULL
);

-- One CIN number, one live case: the same number cannot be pending or approved on two accounts.
CREATE UNIQUE INDEX uq_verification_cin_live ON verification_cases (cin_hash)
  WHERE cin_hash IS NOT NULL AND status IN ('PENDING', 'APPROVED');
CREATE INDEX ix_verification_queue ON verification_cases (status, submitted_at);

CREATE TABLE verification_documents (
  id           uuid PRIMARY KEY,
  case_id      uuid        NOT NULL REFERENCES verification_cases (id) ON DELETE CASCADE,
  kind         text        NOT NULL CHECK (kind IN ('STUDENT_CARD', 'CIN_FRONT', 'CIN_BACK')),
  file_name    text        NOT NULL,
  content_type text        NOT NULL,
  size_bytes   bigint      NOT NULL,
  storage_key  text        NOT NULL,
  wrapped_key  text        NOT NULL,
  uploaded_at  timestamptz NOT NULL,
  UNIQUE (case_id, kind)
);

-- Insert-only trail of what happened to a case.
CREATE TABLE review_events (
  id       uuid PRIMARY KEY,
  case_id  uuid        NOT NULL,
  actor_id uuid        NOT NULL,
  action   text        NOT NULL,
  detail   jsonb       NOT NULL DEFAULT '{}'::jsonb,
  at       timestamptz NOT NULL
);
CREATE INDEX ix_review_events_case ON review_events (case_id, at);

-- Insert-only: who opened which identity document, and when.
CREATE TABLE document_access_log (
  id          uuid PRIMARY KEY,
  case_id     uuid        NOT NULL,
  kind        text        NOT NULL,
  reviewer_id uuid        NOT NULL,
  trace_id    text,
  at          timestamptz NOT NULL
);
CREATE INDEX ix_document_access_case ON document_access_log (case_id, at);
