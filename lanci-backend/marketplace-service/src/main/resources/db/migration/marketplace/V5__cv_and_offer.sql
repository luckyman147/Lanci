-- A student keeps one CV (a PDF) on their profile. When they apply, the application keeps its own copy of the
-- file as it was at that moment (cv_id), so a later replacement never changes what a business already received.
-- offer_price is what the student asks for the job, in TND (optional).
CREATE TABLE student_cvs (
  student_id  uuid PRIMARY KEY,
  id          uuid        NOT NULL,
  file_name   text        NOT NULL,
  size_bytes  integer     NOT NULL,
  uploaded_at timestamptz NOT NULL
);

ALTER TABLE applications
  ADD COLUMN offer_price integer CHECK (offer_price IS NULL OR (offer_price >= 0 AND offer_price <= 1000000)),
  ADD COLUMN cv_id       uuid,
  ADD COLUMN cv_file_name text;
