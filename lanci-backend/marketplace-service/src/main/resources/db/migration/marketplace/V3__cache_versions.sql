-- Versions that say "this part of the data changed". The public opportunity list is cached under the current
-- version, and its HTTP ETag contains it, so a change makes every cached copy obsolete at once and nothing stale
-- can be served. A row in the database (not a counter in memory) so several copies of the service agree.
CREATE TABLE cache_versions (
  name    text PRIMARY KEY,
  version bigint NOT NULL
);
INSERT INTO cache_versions (name, version) VALUES ('opportunities', 1);

-- The database raises the version itself, in the same transaction as the change, whoever makes it: this
-- service, a manual fix, or another way of changing opportunities added later. Nobody has to remember to call
-- anything. The list shows the company name and sector, so a company change counts too.
CREATE FUNCTION bump_opportunities_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
  UPDATE cache_versions SET version = version + 1 WHERE name = 'opportunities';
  RETURN NULL;
END
$$;

CREATE TRIGGER opportunities_changed AFTER INSERT OR UPDATE OR DELETE ON opportunities
  FOR EACH STATEMENT EXECUTE FUNCTION bump_opportunities_version();
CREATE TRIGGER companies_changed AFTER INSERT OR UPDATE OR DELETE ON companies
  FOR EACH STATEMENT EXECUTE FUNCTION bump_opportunities_version();
