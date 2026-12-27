# ADR-013: Where identity documents rest, and how they are protected

Status: accepted (Sprint 2). Relates to: architecture v1.3 sections 5.4, 5.7 and 12.2.

## Context

Student verification (stories V-01 to V-10) makes identity-service hold the most sensitive data of the
platform: copies of the national identity card and the student card. The architecture asks for a
separate database, separate keys, encryption at rest, reviewer-only access with a log, and deletion 30
days after the decision. The storage provider chosen for now is Cloudinary.

## Decision

1. **We encrypt before we upload.** Every file is encrypted in the service with AES-256-GCM and its own
   random key. The key is wrapped with the verification master key and stored in
   `verification_documents.wrapped_key`. Cloudinary only ever receives ciphertext, as a private
   `authenticated` raw resource under `lanci/<env>/identity/<case id>/`; no public URL exists.
2. **Reviewers read through the server.** `GET /admin/verification/cases/{id}/documents/{kind}` decrypts
   in memory, needs `identity:document:open` (REVIEWER only, sealed), needs the case to be claimed by the
   caller, sends `Cache-Control: no-store`, and writes `document_access_log`. The back office shows the file
   from memory for 60 seconds, then drops it; opening it again is logged again.
3. **The CIN number is encrypted and keyed-hashed.** AES-256-GCM to show it to a reviewer; HMAC-SHA-256
   with a secret pepper for the "same CIN on another account" check, backed by a partial unique index on
   live (pending or approved) cases. A database copy alone cannot be searched for a CIN. Staff without
   document access (for example SUPER_ADMIN) see only the last four digits.
4. **Own keys, own folder, own tables.** `lanci.verification.master-key` and `cin-pepper` are separate from
   the auth keys. Tables live in `db/migration/verification` with no foreign key to the auth tables, and
   ArchUnit keeps the module reaching the auth module only through `AuthFacade`, so it can move to its own
   database (v1.3 5.4) without a rewrite. Today both share one PostgreSQL database.
5. **Inspection gate on every upload:** size (5 MB), real type from the first bytes (JPG, PNG, PDF), virus
   scan (ClamAV INSTREAM, fails closed), size in pixels and sharpness (variance of the Laplacian), then
   metadata removal by re-encoding.
6. **Retention:** a nightly job deletes the files (storage and rows) 30 days after the decision and expires
   approved cases whose card has run out. Only the result stays.
7. **Insert-only trails:** `review_events` and `document_access_log` have no update or delete path in the
   code, and the runtime database role has those rights revoked when the role exists.
8. **Deciding needs a claim.** A reviewer claims a case for 15 minutes; only that reviewer can open its
   documents or decide. Because only REVIEWER holds `identity:document:open`, a SUPER_ADMIN can read the
   queue but cannot decide blind (this settles open question Q2 for now).

## Consequences

- Cloudinary cannot read the documents even if its account is compromised; losing the master key makes the
  files unreadable, so the key needs a backup in the secret store.
- Re-encoding strips metadata but changes the bytes; the original is never kept.
- The Cloudinary adapter follows Cloudinary's public signing rules and is tested against a fake server. It
  has not been run against a live account. Run one upload, one open and one delete against a development
  account before relying on it.
- PDFs are accepted without a sharpness check (the service has no PDF renderer). A reviewer sees them.
- The sharpness threshold (`lanci.verification.min-sharpness`, default 40) must be tuned on real phone photos.
- The year printed on the student card is not read automatically (no OCR); the form's academic year is
  checked against the calendar and the reviewer compares it with the card.
- The "senior reviewer after three refusals" rule only flags the case (Escalated tab); it does not yet
  restrict who may decide it.
- Where the documents are hosted for legal purposes (open question T3) and the final privacy notice
  text (Q-03) still need a decision; the notice shown to students is a plain summary of what the code does.
