# Admin features: what exists, what does not, and the plan

> **Update, December 2026.** The back office now has Dashboard (BO-02), Users with suspend and reactivate (BO-03),
> Reports with hide, remove and restore (BO-04), the Activity log (BO-06), AI monitor (AI-04, counters only) and
> Settings (BO-08: schools, fields of study, three platform settings). Still open: staff management screens (BO-05 UI),
> exports (BO-07), announcements (BO-09). Details of how it works: identity (`/api/v1/admin/users|audit|settings|lists|stats`),
> marketplace (`/api/v1/admin/reports|marketplace`), ai-service (`/api/v1/ai/admin/stats`); suspensions reach the marketplace as
> `user.suspended`, moderation reaches the activity log as `audit.recorded`. Note for migrations: the auth and verification
> folders of identity share one Flyway history, so a new auth migration must be numbered above 11.

Status as of December 2026, read from the code (not from the backlog). Story ids and points are from
`LANCI-Product-Backlog.csv`; permission names are from the seeded catalog (`R__permission_catalog.sql`).

## 1. Summary

| | |
|---|---|
| **Works end to end** | Staff sign-in with a second step (BO-01) and the student verification review (queue, case, documents, decision, email) |
| **Backend only, no screen** | Staff accounts, role assignment, permission overrides (BO-05), and the access audit trail |
| **Does not exist** | Users admin (BO-03), opportunity moderation (BO-04), dashboard (BO-02), reports export (BO-07), managed lists (BO-08), announcements (BO-09), AI usage view (AI-04), a unified audit log viewer (BO-06 is only partial) |

The most important fact: **only the REVIEWER role has anything to do today.** SUPPORT and ADMIN have permissions
in the catalog (`user:read`, `user:suspend`, `opportunity:moderate`, `catalog:manage`, `audit:read`) but no endpoint
or screen uses them. SUPER_ADMIN can create staff through the API but has no screen for it.

## 2. What exists

### 2.1 Back office app (`lanci-web/projects/backoffice`, port 4300)

Small: about 750 lines, three working pages plus a shell.

| Screen | State |
|---|---|
| Sign-in with password, then authenticator code, with first-time enrolment | Done |
| Verification queue with tabs (pending, escalated, decided today) and a count badge | Done |
| Case page: student details, claim, document viewer, decision panel (approve, reject, escalate) | Done |
| Shell with navigation and sign-out | Done (the menu only has the queue) |

### 2.2 Backend

| Capability | Where | State |
|---|---|---|
| Staff 2-step sign-in: TOTP enrolment, login branch, replay protection, 30 min idle and 8 h cap, enforcement filter | identity | Done (BO-01) |
| Roles and permissions (RBAC), deny by default, separation of duties, sealed permissions, step-up for sensitive actions | identity, platform-lib | Done |
| Create a staff account by invitation (48 h link, by email) | `POST /admin/access/users` | Done, no screen |
| Assign roles to a user | `PUT /admin/access/users/{id}/roles` | Done, no screen |
| Grant or deny one permission with a reason and expiry | `POST/DELETE /admin/access/users/{id}/overrides` | Done, no screen |
| List roles and permissions | `GET /admin/access/roles`, `/permissions` | Done, no screen |
| Verification review: list, read, claim, open a document, approve, reject, escalate | `/admin/verification/cases/*` | Done |
| Verification decision email to the student | outbox, RabbitMQ, notification-service | Done |
| Access audit trail (insert-only): staff created, role assigned or removed, override granted, denied or revoked | table `authz_audit` | Written, **no read endpoint, no screen** |
| Review history and document access log | tables `review_events`, `document_access_log` | Written, only shown inside a case |
| Account status `SUSPENDED` refused at sign-in, domain methods `suspend()` and `reactivate()` | identity domain | Exists, **nothing can trigger it** |
| Seeded accounts for every role in dev | `DevSeedRunner` | Done |

## 3. What does not exist

| Story | Points | Backlog sprint | What is missing |
|---|---|---|---|
| **BO-03** Users: search, profile and status, suspend and reactivate | 5 | Sprint 4, Must | No user list or search endpoint, no profile view for staff, no suspend or reactivate endpoint, no screen. Needs a message for the suspended user (the refusal at sign-in exists) |
| **BO-04** Opportunities: review reported ones, hide or remove | 5 | Sprint 4, Must | No way to report an opportunity, no moderation state on opportunities (businesses can only pause, close or delete their own), no staff endpoints, no screen, no email to the business |
| **BO-06** Audit of every admin action | 3 | Sprint 2, Must | Only partial: three separate tables, no single log, no read endpoint (`audit:read` is unused), no viewer, staff sign-ins and the new actions (suspend, hide) are not recorded |
| **BO-05** Limited roles, in the back office | 3 | Stretch | Backend done; missing the screens and a way to list and find staff accounts |
| **BO-02** Dashboard: new users, pending verifications, active opportunities | 5 | Stretch | No counters endpoint. Only the queue count exists |
| **BO-08** Manage lists: schools, opportunity types and so on | 3 | Stretch | Values are fixed in code and in database constraints; no admin API, no screen (`catalog:manage` is unused) |
| **AI-04** Assistant usage and flagged conversations | 3 | Stretch | ai-service counts usage for daily limits, but there is no admin view and no flagging |
| **BO-07** Export reports as a spreadsheet | 3 | Later | Nothing |
| **BO-09** Announcements to a group of users | 3 | Later | Nothing, and no announcement consent field was found in the schema I checked |

## 4. The plan

Order by what unlocks the next step and by the backlog (Must before Should). Points are the backlog's.

### Step 1: Users admin, with audit built in (BO-03 and the core of BO-06), about 8 points
Do these together: suspending a person is the first action that really needs to be logged.
- identity: `GET /admin/users` (search by name or email, filter by role and status, paged), `GET /admin/users/{id}`, `POST /admin/users/{id}/suspend` and `/reactivate` (permission `user:suspend`, step-up required, reason mandatory, target's refresh tokens revoked).
- A **single audit log**: extend the existing `authz_audit` pattern into one insert-only table that every admin action writes to (actor, action, target, reason, time), plus `GET /admin/audit` guarded by `audit:read`.
- Email the person when suspended or reactivated (same RabbitMQ email path).
- Back office: Users list, user detail with a suspend button and reason, an Audit page.

### Step 2: Staff management screens (BO-05 UI), about 3 points
All endpoints exist. Missing: list staff accounts, then the screens: team list, invite, change roles, overrides, with the guard rails already enforced by the backend (last super-admin, separation of duties).

### Step 3: Opportunity moderation (BO-04), about 5 points
- marketplace: a "report" action for signed-in users, a `hidden` or `removed` moderation state separate from the business's own pause and close, staff endpoints guarded by `opportunity:moderate` (queue of reports, hide, restore, remove, reason mandatory).
- The cache version counter already bumps on any change to opportunities, so hidden ones leave the public list at once.
- Tell the business with an `opportunity.removed` event: the marketplace outbox and RabbitMQ path built for `application.received` is the pattern to reuse.
- Back office: Reports queue and an opportunity detail page. Audit rows go to the log from Step 1.

### Step 4: Dashboard (BO-02), about 5 points
Counters from identity (new users, pending verifications) and marketplace (active opportunities, applications), refreshed every 5 minutes. Start with one endpoint per service and one page; no new service.

### Step 5: Managed lists (BO-08), about 3 points
Move the schools and similar lists into tables with an admin API (`catalog:manage`) and have the web forms read them.

### Later
AI-04 (usage and flagged conversations, needs a rule for what counts as flagged), BO-07 (exports with no document data), BO-09 (announcements, needs a consent field first).

Total for Steps 1 to 5: about 24 points, 16 of them Must items from Sprint 2 and Sprint 4.

## 5. Decisions needed before Step 1

1. **Where do admin APIs live?** The architecture (v1.3) planned a separate `platform-service` for the back office, moderation and the audit log. It was never built. Recommended: keep staff and user admin in identity and moderation in marketplace for now, behind the same permission checks, and decide on a platform service only when the dashboard needs data from several services.
2. **One audit log or one per service?** Recommended: each service keeps its own insert-only audit table, and the back office reads them through each service's admin endpoint. Simple, no shared database. A merged view can come later.
3. **What does suspending a business do to its opportunities?** Recommended: hide them from the public list while suspended, restore them on reactivation.
4. **Who can report an opportunity?** Recommended: any signed-in student or business, one report per person per opportunity, with a reason from a fixed list.
5. **Do SUPPORT and ADMIN need to see document data?** No. Keep the sealed rule: only REVIEWER opens documents.

## 6. Risks

- The back office has only 6 unit tests today; new screens should come with tests and a browser check each.
- Step-up (tokens issued in the last 5 minutes) applies to every sensitive action; the back office must refresh once and retry on `REAUTH_REQUIRED`, as the web app already does.
- Staff are invited by email, so the email path (RabbitMQ and notification-service) must be running for new staff to be created.
