# SQL performance: what was measured, what changed

December 2026. Method: a scratch PostgreSQL 16 database per service filled with realistic volumes, every hot query run
under `EXPLAIN (ANALYZE)` (twice, the second run kept so disk reads do not count), then the same after the change.

| Service | Data used |
|---|---|
| marketplace | 2 000 companies, 80 000 opportunities, 320 000 applications, 549 000 chat messages, 20 000 reviews |
| identity | 200 000 users, 400 000 refresh tokens, 500 000 activity entries, 60 000 verification cases |

## Results (warm, milliseconds)

| Query | Before | After | Why |
|---|---:|---:|---|
| Public list of opportunities, first page | 69 | 0.2 | partial index in the order shown (`ix_opportunities_public`); the page stops after 12 rows instead of sorting 56 000 |
| Public list with words and city | 64 | 0.4 | same index; the suspended-company check is a lookup, not a join |
| Public list count | 33 | 15 | the index carries `deadline` and `company_id`, so counting never reads the table |
| Chat conversations (student) | 94 | 1.3 | the `OR` between "my application" and "my company" made the database read every accepted application; now two index-driven branches |
| Chat conversations (business) | 95 | 2.6 | same |
| Unread badge (asked every 30 s by every open page) | 94 | 1.1 | its own count instead of building the whole conversation list and adding it up |
| Chat speed limit (on every message sent) | 29 | 0.1 | `ix_chat_messages_sender` |
| Dashboard, applications per day | 324 | 33 | one pass over 14 days instead of one scan per day |
| Moderation queue (open) | 35 | 8 | only opportunities with an open report are read |
| People, no filter (page) | 83 | 0.3 | `users_created_idx` and profile and roles read for the page rows only |
| People search by words | 935 to 1 300 | 5 to 8 | trigram indexes, read through a nested loop |
| Dashboard, new people per day | 287 | 3.6 | one pass instead of one scan per day |
| Activity log of one person or opportunity | 51 | 0.2 | `audit_log_target_idx` |
| Verification queue counters (every 30 s per reviewer) | 26 | 4.4 | three index lookups instead of one pass over every case |
| Other active holders of a role (every role change) | 27 | 0.1 | `user_roles_role_idx` |

## What changed in the code
- **A filter that was not asked for is no longer in the SQL.** The old pattern `(:city = '' OR city = :city)` hides the
  filter from the planner; the people search, activity log, public list and verification queue now add only the
  conditions that were given.
- **Joins and sub-selects are done for the page rows, not for every match** (profile and roles of the people list, actor
  name of the activity log, last message of a conversation).
- `UserRepository.save` no longer deletes and re-inserts the roles on every save (every sign-in did): it writes only
  what changed.
- The public list no longer counts applicants for rows that never show them.
- ai-service (SQLite): the daily quota is one statement instead of three; indexes for the purge and the monitor.

## Migrations (existing databases get them on the next start)
- marketplace `V9__query_indexes.sql`
- identity `V13__query_indexes.sql` (numbered above 12: the auth and verification folders share one Flyway history).
  It creates the `pg_trgm` extension for the people search; where the database user may not, the migration says so in the
  log and the search still works, only slower.

## Not done, on purpose
- `refresh_tokens` and the sent rows of `outbox_events` are never deleted. They do not slow the queries above (they are
  read by index) but they grow forever; a nightly purge of rows expired for more than 30 days is the next step.
- Counting "1 to 25 of N" in the activity log and the users list is still an exact count (15 to 40 ms at this size).
- The counters of the dashboard (`GROUP BY status` over 320 000 applications, about 30 ms) are fine for a page refreshed every
  five minutes; cache them if the dashboard gets many viewers.
