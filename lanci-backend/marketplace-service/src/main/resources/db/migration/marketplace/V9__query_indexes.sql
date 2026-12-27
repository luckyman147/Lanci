-- Indexes for the queries that were measured slow on 80 000 opportunities and 320 000 applications.

-- The public list: newest first among what people may see. The deadline and the company check are cheap filters
-- applied while reading in this order, so the page stops after the first few rows instead of sorting every row.
-- deadline and company_id are carried in the index, so counting the results ("1 to 12 of 56 000") never reads the table.
CREATE INDEX ix_opportunities_public ON opportunities (created_at DESC, id) INCLUDE (deadline, company_id)
  WHERE status = 'ACTIVE' AND moderation = 'VISIBLE';

-- Suspended companies are rare: the public list excludes them with a lookup in this tiny index.
CREATE INDEX ix_companies_suspended ON companies (id) WHERE suspended;

-- "How many messages did this person send in the last minute" (the chat speed limit), on every message sent.
CREATE INDEX ix_chat_messages_sender ON chat_messages (sender_id, created_at DESC);

-- The dashboard: applications per day and applications by status.
CREATE INDEX ix_applications_created ON applications (created_at);
CREATE INDEX ix_applications_status ON applications (status);

-- The moderation queue only needs the opportunities that still have an open report.
CREATE INDEX ix_reports_open ON opportunity_reports (opportunity_id) WHERE status = 'OPEN';
