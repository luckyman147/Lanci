-- When the runtime role exists (compose / staging / production), take away what it must never do:
--  * rewrite the permission catalog (only this migration user may)
--  * update or delete the audit trail (insert-only)
DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'identity_auth_app') THEN
    REVOKE INSERT, UPDATE, DELETE, TRUNCATE ON permissions, role_permissions FROM identity_auth_app;
    REVOKE UPDATE, DELETE, TRUNCATE ON authz_audit FROM identity_auth_app;
  END IF;
END
$$;
