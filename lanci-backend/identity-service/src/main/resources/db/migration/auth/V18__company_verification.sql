-- Numbered 18 (the auth and verification folders share one Flyway history).
-- Verification of a business: the legal details, two documents, and a reviewer's decision. It follows the student
-- verification (own consent, encrypted documents, deleted 30 days after the decision) and has no foreign key to
-- the auth tables, so the module can move to its own database like the student one.
CREATE TABLE company_verifications (
  id                  uuid PRIMARY KEY,
  owner_id            uuid        NOT NULL UNIQUE,
  status              text        NOT NULL CHECK (status IN ('DRAFT', 'PENDING', 'APPROVED', 'REJECTED')),
  legal_name          text,
  tax_id              text,
  registry_number     text,
  representative_name text,
  consent_version     text,
  consent_at          timestamptz,
  attempt             int         NOT NULL DEFAULT 1,
  submitted_at        timestamptz,
  decided_at          timestamptz,
  decided_by          uuid,
  reject_reason       text,
  reviewer_note       text,
  valid_until         timestamptz,
  created_at          timestamptz NOT NULL,
  updated_at          timestamptz NOT NULL
);

-- One tax number, one live case: the same company cannot be pending or approved on two accounts.
CREATE UNIQUE INDEX uq_company_tax_live ON company_verifications (tax_id)
  WHERE tax_id IS NOT NULL AND status IN ('PENDING', 'APPROVED');
CREATE INDEX ix_company_queue ON company_verifications (status, submitted_at);

CREATE TABLE company_documents (
  id              uuid PRIMARY KEY,
  verification_id uuid        NOT NULL REFERENCES company_verifications (id) ON DELETE CASCADE,
  kind            text        NOT NULL CHECK (kind IN ('REGISTRY_EXTRACT', 'REPRESENTATIVE_ID')),
  file_name       text        NOT NULL,
  content_type    text        NOT NULL,
  size_bytes      bigint      NOT NULL,
  storage_key     text        NOT NULL,
  wrapped_key     text        NOT NULL,
  uploaded_at     timestamptz NOT NULL,
  UNIQUE (verification_id, kind)
);
