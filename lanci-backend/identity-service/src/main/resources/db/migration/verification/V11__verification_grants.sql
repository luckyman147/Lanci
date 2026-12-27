-- The trails are insert-only for the runtime database user, like authz_audit.
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'identity_auth_app') THEN
    REVOKE UPDATE, DELETE, TRUNCATE ON review_events, document_access_log FROM identity_auth_app;
  END IF;
END
$$;
