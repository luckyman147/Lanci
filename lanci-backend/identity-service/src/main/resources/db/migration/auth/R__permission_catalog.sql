-- Permission catalog and role -> permission map.
-- This is the ONLY place where what a role can do is defined. Changing it is a reviewed pull request.
-- The staff rows reproduce the PRD "Who can do what" table (PRD page 17); PrdMatrixTest checks it.
-- No role hierarchy: every role lists its permissions explicitly.

INSERT INTO permissions (code, description, sensitive, sealed, own_scope) VALUES
  ('profile:own:read',            'Read my own profile',                               false, false, true),
  ('profile:own:update',          'Edit my own profile',                               false, false, true),
  ('opportunity:browse',          'Browse and search opportunities',                   false, false, false),
  ('verification:own:submit',     'Submit my student verification',                    false, false, true),
  ('application:own:create',      'Apply to an opportunity',                           false, false, true),
  ('application:own:read',        'Track my applications',                             false, false, true),
  ('portfolio:own:manage',        'Manage my portfolio',                               false, false, true),
  ('ai:chat:use',                 'Use the student AI assistant',                      false, false, true),
  ('business:own:manage',         'Manage my company page',                            false, false, true),
  ('opportunity:own:manage',      'Post and manage my opportunities',                  false, false, true),
  ('application:received:read',   'See applicants to my opportunities',                false, false, true),
  ('application:received:decide', 'Shortlist, accept or decline applicants',           false, false, true),
  ('ai:brief:use',                'Use the business brief helper',                     false, false, true),
  ('chat:own:use',                'Chat with the other side of an accepted application', false, false, true),
  ('job:own:deliver',             'Deliver the work of an accepted application',       false, false, true),
  ('job:received:decide',         'Confirm delivered work or ask for changes',         false, false, true),
  ('review:own:write',            'Review the other side of a completed job',          false, false, true),
  ('report:own:create',           'Report an opportunity to the staff',                false, false, true),
  ('identity:document:open',      'Open identity documents',                           true,  true,  false),
  ('verification:decide',         'Approve or reject a student',                       true,  false, false),
  ('verification:case:read',      'Read the verification queue and case data',         false, false, false),
  ('user:read',                   'See users and their status',                        false, false, false),
  ('user:suspend',                'Suspend or reactivate a user',                      true,  false, false),
  ('opportunity:moderate',        'Hide or remove an opportunity',                     true,  false, false),
  ('catalog:manage',              'Manage lists and settings',                         false, false, false),
  ('team:manage',                 'Create team accounts and roles',                    true,  false, false),
  ('audit:read',                  'Read the activity log',                             false, false, false),
  ('access:override',             'Grant or deny an individual permission',            true,  false, false)
ON CONFLICT (code) DO UPDATE SET
  description = EXCLUDED.description,
  sensitive   = EXCLUDED.sensitive,
  sealed      = EXCLUDED.sealed,
  own_scope   = EXCLUDED.own_scope;

DELETE FROM role_permissions;

INSERT INTO role_permissions (role, permission_code) VALUES
  -- STUDENT
  ('STUDENT', 'profile:own:read'), ('STUDENT', 'profile:own:update'), ('STUDENT', 'opportunity:browse'),
  ('STUDENT', 'verification:own:submit'), ('STUDENT', 'application:own:create'),
  ('STUDENT', 'application:own:read'), ('STUDENT', 'portfolio:own:manage'), ('STUDENT', 'ai:chat:use'),
  ('STUDENT', 'chat:own:use'), ('BUSINESS', 'chat:own:use'),
  ('STUDENT', 'job:own:deliver'), ('BUSINESS', 'job:received:decide'),
  ('STUDENT', 'review:own:write'), ('BUSINESS', 'review:own:write'),
  ('STUDENT', 'report:own:create'), ('BUSINESS', 'report:own:create'),
  -- BUSINESS
  ('BUSINESS', 'profile:own:read'), ('BUSINESS', 'profile:own:update'), ('BUSINESS', 'opportunity:browse'),
  ('BUSINESS', 'business:own:manage'), ('BUSINESS', 'opportunity:own:manage'),
  ('BUSINESS', 'application:received:read'), ('BUSINESS', 'application:received:decide'),
  ('BUSINESS', 'ai:brief:use'),
  -- REVIEWER: open documents, approve/reject, see users
  ('REVIEWER', 'profile:own:read'), ('REVIEWER', 'profile:own:update'),
  ('REVIEWER', 'identity:document:open'), ('REVIEWER', 'verification:decide'),
  ('REVIEWER', 'verification:case:read'), ('REVIEWER', 'user:read'),
  -- SUPPORT: see users, suspend, moderate; no documents
  ('SUPPORT', 'profile:own:read'), ('SUPPORT', 'profile:own:update'),
  ('SUPPORT', 'user:read'), ('SUPPORT', 'user:suspend'), ('SUPPORT', 'opportunity:moderate'),
  -- ADMIN: support + lists/settings + activity log
  ('ADMIN', 'profile:own:read'), ('ADMIN', 'profile:own:update'),
  ('ADMIN', 'user:read'), ('ADMIN', 'user:suspend'), ('ADMIN', 'opportunity:moderate'),
  ('ADMIN', 'catalog:manage'), ('ADMIN', 'audit:read'),
  -- SUPER_ADMIN: everything in the PRD table except opening documents
  ('SUPER_ADMIN', 'profile:own:read'), ('SUPER_ADMIN', 'profile:own:update'),
  ('SUPER_ADMIN', 'verification:decide'), ('SUPER_ADMIN', 'verification:case:read'),
  ('SUPER_ADMIN', 'user:read'), ('SUPER_ADMIN', 'user:suspend'), ('SUPER_ADMIN', 'opportunity:moderate'),
  ('SUPER_ADMIN', 'catalog:manage'), ('SUPER_ADMIN', 'team:manage'), ('SUPER_ADMIN', 'audit:read'),
  ('SUPER_ADMIN', 'access:override');
