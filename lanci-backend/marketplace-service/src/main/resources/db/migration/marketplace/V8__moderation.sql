-- Moderation: staff can hide or remove an opportunity (separate from the business's own pause and close), a
-- suspended business disappears from the public list, and signed-in people can report an opportunity.
ALTER TABLE opportunities
  ADD COLUMN moderation        text NOT NULL DEFAULT 'VISIBLE' CHECK (moderation IN ('VISIBLE', 'HIDDEN', 'REMOVED')),
  ADD COLUMN moderation_reason text;

ALTER TABLE companies ADD COLUMN suspended boolean NOT NULL DEFAULT false;

-- One report per person and opportunity. The reporter is never shown to staff or to the business.
CREATE TABLE opportunity_reports (
  id             uuid PRIMARY KEY,
  opportunity_id uuid        NOT NULL REFERENCES opportunities (id),
  reporter_id    uuid        NOT NULL,
  reason         text        NOT NULL CHECK (reason IN ('SPAM', 'MISLEADING', 'UNSAFE', 'DISCRIMINATION', 'OTHER')),
  details        text        NOT NULL DEFAULT '' CHECK (char_length(details) <= 500),
  status         text        NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'DISMISSED', 'ACTIONED')),
  created_at     timestamptz NOT NULL,
  decided_by     uuid,
  decided_at     timestamptz,
  UNIQUE (opportunity_id, reporter_id)
);
CREATE INDEX opportunity_reports_open_idx ON opportunity_reports (status, created_at);
