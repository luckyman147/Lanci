# ADR-016: Rate limits and a versioned cache for opportunities

Status: accepted. Relates to: ADR-015 (the gateway), architecture v1.3 section 4.4 (rate limits at the door).

## Context

The public opportunity list is the busiest and the only anonymous read of the platform, and a student refreshing
or a script scraping it costs a database search every time. Applying and posting are the calls where one user can
hurt others (spam to businesses, floods of listings). We want both protected, without ever showing a list that
is out of date.

## Decision

**Versioned cache.** `cache_versions` holds one counter, `opportunities`. Database triggers (migration `V3`) raise it
in the same transaction as any change to `opportunities` or `companies` (the list shows the company name), whoever
makes the change: this service, a manual fix, a future moderation path. Applications do not touch it.
- The list answer is cached in memory under a key that contains the version and the day in Tunis, plus the query.
  A change makes every older entry unreachable at once; a new day does too (deadlines pass at midnight). Entries live
  at most a minute and at most 500 are kept (least recently used leave first).
- Every list answer carries `ETag: W/"opportunities-v<version>-<day>"` and `Cache-Control: public, max-age=5,
  stale-while-revalidate=30`. A request with `If-None-Match` for the current ETag gets a `304` after one primary-key
  read: no search, no body.
- The gateway keeps the list (`proxy_cache`, revalidating with `If-None-Match` after the 5 seconds), so most reads never
  reach the service. At the gateway a change can therefore take up to 5 seconds to appear; the service itself is exact.
  One opportunity (detail) and applying are personal and never kept.

**Rate limits.** Two layers, so a limit does not depend on one place:
- Gateway: `zone=browse` 120 per minute per address (burst 60) on the list and on one opportunity. Sign-in keeps its
  own strict zone; refreshing a session is exempt from it (ADR notes in the changelog).
- Service (token bucket, in memory, per signed-in user, or per address from `X-Real-IP` when nobody is signed in):
  browse 60, detail 120, apply 10, business changes 20 per minute (`lanci.marketplace.rate-limit.*`). Every answer has
  `X-RateLimit-Limit` and `X-RateLimit-Remaining`; a refusal is `429` problem+json `RATE_LIMITED` with `Retry-After`
  and `retryAfterSeconds`. The web app shows "try again in N seconds".

## Consequences

- With several copies of marketplace the service-level counters and the in-memory cache are per copy (the version is
  shared, so no copy serves stale data); move both to Redis when copies are added, as for ai-service.
- Every write to `opportunities` or `companies` updates one row (the version), so those writers queue briefly behind
  each other. Fine at this scale; revisit if posting becomes very hot.
- `X-Real-IP` is trusted because the service is reachable only through the gateway in production.
