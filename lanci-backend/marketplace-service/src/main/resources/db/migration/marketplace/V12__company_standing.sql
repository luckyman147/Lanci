-- Which business owners identity-service verified, and until when. Filled from the event identity sends when a
-- reviewer decides; there is one row per verified owner (a rejection removes it). Kept apart from companies, because
-- the decision can arrive before the business has a company page.
CREATE TABLE company_standing (
    owner_id        uuid PRIMARY KEY,
    verified_until  timestamptz NOT NULL,
    updated_at      timestamptz NOT NULL
);
