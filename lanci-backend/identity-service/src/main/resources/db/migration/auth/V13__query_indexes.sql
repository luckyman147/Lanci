-- Indexes for the queries that were measured slow on 200 000 users, 500 000 activity entries and 60 000 cases.
-- (Numbered after 12 because the auth and verification folders share one Flyway history.)

-- The users list, newest first, and the counters by status and by role (index-only scans).
CREATE INDEX users_created_idx ON users (created_at DESC, id);
CREATE INDEX users_status_idx ON users (status);
CREATE INDEX user_roles_role_idx ON user_roles (role, user_id);

-- Sessions of a person: end them all, and find the last sign-in (replaces the index on user_id alone).
DROP INDEX IF EXISTS refresh_tokens_user_idx;
CREATE INDEX refresh_tokens_user_idx ON refresh_tokens (user_id, issued_at DESC);

-- The activity log: newest first with a stable order, and "everything about this person or opportunity".
DROP INDEX IF EXISTS audit_log_at_idx;
CREATE INDEX audit_log_at_idx ON audit_log (at DESC, id);
CREATE INDEX audit_log_target_idx ON audit_log (target_id, at DESC) WHERE target_id IS NOT NULL;

-- The reviewer's "decided today" list and its counter.
CREATE INDEX ix_verification_decided ON verification_cases (decided_at DESC) WHERE status IN ('APPROVED', 'REJECTED');

-- Searching people by a part of their name or email (LIKE '%word%') needs trigram indexes. They come with the
-- pg_trgm extension; where the database does not allow it the search still works, only slower.
DO $$
BEGIN
  BEGIN
    CREATE EXTENSION IF NOT EXISTS pg_trgm;
  EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'pg_trgm is not available (%), people search will not use a trigram index', SQLERRM;
  END;
  IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'pg_trgm') THEN
    EXECUTE 'CREATE INDEX users_email_trgm ON users USING gin (lower(email) gin_trgm_ops)';
    EXECUTE 'CREATE INDEX user_profiles_name_trgm ON user_profiles USING gin (lower(first_name || '' '' || last_name) gin_trgm_ops)';
  END IF;
END
$$;
