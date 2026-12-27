# Changelog

All notable changes to this project are documented here.
Format: [Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Versioning: [Semantic Versioning](https://semver.org/).

## [Unreleased]

### Added
- Maven multi-module skeleton: `platform-lib` (problem+json errors, trace id, clock, outbox, permission security helpers) and `identity-service`.
- Identity domain: `User` aggregate with its `Profile`, refresh and email tokens, TOTP secret, lockout, password and session policies, role-conflict rules, access policy (permissions, overrides).
- Flyway schema `V1` (users, profiles, roles, tokens, outbox, permission catalog, overrides, audit) and the repeatable permission catalog matching the PRD "Who can do what" table.
- BigBang project rules: `AGENTS.md`, `checkstyle.xml`, `.editorconfig`, CI workflow, Docker files.

- identity-service auth module end to end: sign-up, email confirmation, sign-in with lockout, refresh rotation with replay detection and a 10 s grace window, sign-out, password reset, profile, `/.well-known/jwks.json`.
- Permission-based access control: PRD-matched permission catalog, sealed permission, separation of duties, time-boxed overrides, step-up (`REAUTH_REQUIRED`), team invitations and role assignment under `/api/v1/admin/access`, insert-only `authz_audit`.
- Team sign-in with TOTP (RFC 6238): enrolment, replay protection, 30 min idle and 8 h session cap.
- Transactional outbox with retry (2 s, 10 s, 1 min, 10 min) and a temporary SMTP adapter with French, English and Arabic emails; raw tokens are removed from the row once sent.
- nginx entry point (routing, rate limits, request id, security headers) and Docker Compose for PostgreSQL, MailHog, the service and the proxy.
- 134 automated tests (65 unit, 69 integration against real PostgreSQL and an in-JVM SMTP server); line coverage 92%.

### Added (Sprint 2: student verification)
- `verification` module in identity-service (own package tree, own migrations `V10` and `V11`, no foreign key to the auth tables): the case state machine (draft, pending, approved, rejected, expired), the nine-field form with field-by-field problems, privacy-notice consent with version and date, the review queue with 15-minute claims, approve, reject with reason, escalate, and the student status endpoint.
- Documents: JPG, PNG or PDF up to 5 MB, type found from the bytes, ClamAV scan (fails closed), size and sharpness check, metadata removed, encrypted with AES-256-GCM (one key per file, wrapped by a master key) before storage; reviewers open them through the server only, with a claim, a no-store response and an access log (ADR-013).
- Storage port with a Cloudinary adapter (private `authenticated` raw files, signed requests) and a local-folder adapter for development. The Cloudinary adapter is tested against a fake server only.
- CIN number encrypted and keyed-hashed (HMAC-SHA-256 with a secret pepper); one live case per CIN, enforced by a partial unique index.
- `verification.decided` outbox event and a decision email (French, English, Arabic); `GET /api/v1/internal/students/{id}/status` guarded by a shared secret.
- Nightly job: approved cases whose card ran out become expired; documents are deleted 30 days after the decision. Insert-only `review_events` and `document_access_log`.
- nginx routes for verification (7 MB body limit only there); `.env.example`, Compose volume and ArchUnit rules for the new module.
- 223 automated tests in total (128 unit, 95 integration); line coverage 92%.

### Added (Sprint 3: marketplace)
- New `marketplace-service` (own database, own migrations, same layers and BigBang limits): company page (B-01), post, edit, pause, resume, close and delete opportunities (O-01, O-02), public list with search and filters, paging and a signed-in detail page (O-03, O-04, O-06), applications for verified students (P-01, V-07), student tracking (P-02) and the business's applicant list with shortlist, accept and decline (P-03).
- "Is this student verified?" is asked of identity-service at the moment of applying and never cached; if identity cannot answer, nobody applies. The student's name, school and field are copied into the application, so a business only ever sees what a verified student was when they applied.
- Tokens are checked in marketplace against the public keys identity-service publishes; every business query is scoped to the caller's company (another business's opportunity answers 404).
- identity-service: the internal status answer now also carries the verified student's full name and field of study.
- platform-lib: a wrong path or query value (for example an unknown enum name) is a 400 problem+json instead of a 500.
- One Dockerfile for both services (`MODULE` and `PORT` build arguments), a Compose service and a database-creation script for marketplace, and nginx routes for `/opportunities`, `/company`, `/business` and `/applications`.
- Web: real opportunities on the landing page and a full browse page, opportunity detail with apply, my applications, company page, my opportunities, post and edit form, applicants; French, English and Arabic.

### Added (Sprint 4 start: AI assistant)
- New `ai-service` in FastAPI (Python), port 8084 (ADR-014): student outreach help (AI-01), business brief with a fair TND budget range (AI-02), input and output guards and a daily limit of 30 messages (AI-03), delete my history (AI-05). Answers can be streamed (server-sent events); a provider port with Gemini (the chosen provider), Anthropic and a local test stub.
- Connected to the other services: tokens are verified against identity's public keys and permissions (`ai:chat:use`, `ai:brief:use`) come from the token; a verified student's school and field (internal identity call) and one opportunity or the budgets of similar ones (marketplace) are used only when the user chooses to; if a neighbour is down the assistant still answers.
- Caching: identity keys, student profile, opportunities, market budgets and generated briefs, with single-flight loading and hit/miss counters on `/healthz`; memory by default, Redis when `AI_CACHE_URL` is a `redis://` address.
- nginx route `/api/v1/ai/` (streaming, no buffering), Compose service and volume, Dockerfile, CI job with the 90% coverage gate, `.env.example` settings.
- 88 automated tests, 99% line coverage. The Anthropic adapter was tested against a fake server only; the Redis adapter against a fake client.

### Added (gateway and service discovery)
- Consul in Compose (fixed address, DNS on port 53) and `ConsulRegistrar` in platform-lib: identity, marketplace and ai-service register themselves with a health check and remove themselves when they stop; off unless `LANCI_DISCOVERY_CONSUL_URL` is set, and a late Consul never stops a service from starting (ADR-015).
- nginx stays the gateway but now finds services by name through Consul's DNS (re-asked every 5 seconds), so unhealthy copies drop out and more copies can be added without touching the proxy. Marketplace and ai-service also reach identity and marketplace by name through Consul.
- Tests: the registrar against a fake Consul (4), ai-service registration (4). Also run against real Consul and nginx containers with the dev services (routing, outage and recovery, container DNS); not run as a full `docker compose up` (ADR-015). The platform network is `10.250.0.0/24`.

### Added (more landing sections)
- Web: the landing page now has a facts strip, six kind-of-work tiles that open the board filtered, student and business sections with tilting preview cards, a dark verification band (steps and what happens to the documents), an AI assistant section, a six-question FAQ and a closing call to action, with scroll reveals. French, English and Arabic (right to left). 79 web tests.
- Web: `/opportunities?type=LOGO` opens the board with that kind selected, and the board's filter dropdowns now show their starting value.

### Added (3D landing page)
- Web: the home page opens with a 3D stage: the real LANCI logo mark extruded from `logo-mark.png` with its own gradient, a three-screen scroll story (mark and text swap sides, a verification ring, project cards fan out), cursor parallax, brand-true colours (`three` 0.187, lazy-loaded). Flat fallbacks without WebGL or with reduced motion; phone framing. Draw-call and triangle budget checked by a test.
- Web: on phones the signed-out header no longer overflows sideways (the "create account" button is hidden below 520 px; the home page has the same call to action).

### Added (opportunities: rate limit and versioned cache)
- marketplace-service: database triggers raise a data version (`cache_versions`, migration `V3`) on any change to opportunities or companies. The public list is cached under that version and the day, and answers carry `ETag: W/"opportunities-v<n>-<day>"` with `Cache-Control: public, max-age=5, stale-while-revalidate=30`; a matching `If-None-Match` gets a 304 without a search. A change, from any writer, is visible at once; applications do not invalidate it (ADR-016).
- marketplace-service: per-user (per-address when signed out) rate limits, browse 60, detail 120, apply 10 and business changes 20 per minute (`lanci.marketplace.rate-limit.*`), with `X-RateLimit-Limit`/`-Remaining` and a 429 problem+json `RATE_LIMITED` with `Retry-After`.
- Gateway: `zone=browse` (120 per minute per address) on the list and on one opportunity, and a gateway cache of the list that revalidates with `If-None-Match` after the 5 seconds (at most 5 seconds old); the access log shows `cache=HIT/MISS/EXPIRED`.
- Web: "too many requests, try again in N seconds" in French, English and Arabic, for the service's 429 and the gateway's.
- marketplace now 42 unit and 51 integration tests, 97.1% line coverage; web 60 tests.

### Added (phone sign-in check and CORS for phones)
- identity-service: access tokens now carry an `app` claim ("web", "mobile" or "backoffice"), the `X-LANCI-App` given at sign-in, kept through refresh and the grace answer; `GET /api/v1/auth/session` returns `{app, mobile}` so a client (or any service, from the token alone) can tell a phone sign-in from the website. 4 new integration tests (identity: 128 unit, 99 integration).
- Gateway CORS: an exact-origin allow-list in `nginx.conf` (phone web views `capacitor://localhost` and `ionic://localhost`, localhost for development, the app and admin sites), answered preflights (`OPTIONS` returns 204 at the gateway) and the headers the apps send (`Authorization`, `X-LANCI-App`, ...). No credentials and no `*`; the native phone app sends no Origin and needs none.

### Added (run the gateway locally)
- `deploy/gateway.ps1`: starts the nginx gateway on http://localhost:8080 in front of services you run yourself, built from the same `nginx/nginx.conf` as production (routes, rate limits, request id, security headers); `stop` and `status` options.

### Added (AI chat screens, web)
- Web assistant page for students (chat with history, opportunity context, optional school and field sharing) and for businesses (brief helper with budget range and one-click prefilled posting form); daily allowance, notice, refusal and outage messages in French, English and Arabic. The answer is shown whole (the API can also stream it). 54 web tests.

### Added (portfolio)
- Portfolio module in marketplace-service (migration `V2`): a student adds, edits, shows or hides and deletes projects with title, description, link and up to five tags (PF-01, PF-02); up to 30 projects, 6 images of 5 MB each per project. Images must really be JPEG or PNG (found from the bytes), are decoded and written again so hidden metadata such as GPS position is removed, and are served by a random public address; hidden projects are never listed to others. Signed-in users read a student's Visible projects at `GET /api/v1/portfolio/students/{id}/projects`.
- Image files rest behind a storage port: a local folder now (Compose volume), Cloudinary public delivery is the production adapter still to write. nginx route with a 7 MB body limit.
- marketplace now 29 unit and 39 integration tests, 96.7% line coverage. Web: my portfolio, add and edit with image upload, and a visitor's view of Visible projects; the applicants screen links to the applicant's portfolio, so the applicant list now carries `studentId`. French, English and Arabic. Not done: choosing portfolio projects when applying (P-01), public share link (PF-03), mobile screens.

### Fixed
- Web: the "forgot password" and "reset password" forms did nothing when submitted (no form group, so the browser submitted them the old way and no request was sent). Found by driving the real pages with Playwright; both now send the request, with tests that submit the form the way a browser does.
- Web: the back-office refresh-and-retry test no longer fails at random (it waited a fixed 20 ms for a browser lock).

- Web: a failed refresh no longer signs the user out by itself. Only a 401 ends the session; a rate limit (429), a gateway or identity problem (5xx) or a lost connection is retried twice and otherwise leaves the session flag in place, so the next load tries again. Found by reloading three tabs at once through the gateway.
- Gateway: `POST /api/v1/auth/refresh` now counts against the general limit only (100 per minute), not the strict 20 per minute of sign-in, because it runs on every page load and in every tab, and many students share one address behind a mobile carrier.

### Changed
- Restructured packages to the BigBang strict limits (max 150 lines per file, max 3 files per folder): domain and application layers grouped by concept; `User` creation moved to `UserFactory`; `Login` split into `Login`, `SecondStepVerifier` and `LoginFailures`; tests mirror the new packages.

## [0.1.0] - not released
