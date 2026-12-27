-- After the acceptance the student delivers and the business confirms; then each side may review the other.
ALTER TABLE applications DROP CONSTRAINT applications_status_check;
ALTER TABLE applications ADD CONSTRAINT applications_status_check
  CHECK (status IN ('SENT', 'SEEN', 'SHORTLISTED', 'ACCEPTED', 'DECLINED', 'DELIVERED', 'COMPLETED'));

-- What the student handed over (a note and a link), and the business's last request for changes.
CREATE TABLE deliveries (
  application_id uuid PRIMARY KEY REFERENCES applications (id),
  note           text        NOT NULL,
  link           text        NOT NULL,
  delivered_at   timestamptz NOT NULL,
  changes_note   text,
  changes_at     timestamptz
);

-- One review per side of a completed job. Public once both exist, or 14 days after it was written.
CREATE TABLE reviews (
  id             uuid PRIMARY KEY,
  application_id uuid        NOT NULL REFERENCES applications (id),
  author_id      uuid        NOT NULL,
  subject_id     uuid        NOT NULL,
  author_role    text        NOT NULL CHECK (author_role IN ('STUDENT', 'BUSINESS')),
  stars          smallint    NOT NULL CHECK (stars BETWEEN 1 AND 5),
  comment        text        NOT NULL DEFAULT '' CHECK (char_length(comment) <= 500),
  created_at     timestamptz NOT NULL,
  UNIQUE (application_id, author_id)
);
CREATE INDEX reviews_by_subject ON reviews (subject_id, created_at DESC);
