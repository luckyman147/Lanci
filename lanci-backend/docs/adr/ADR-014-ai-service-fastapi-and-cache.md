# ADR-014: ai-service in FastAPI, how it connects to the other services, and its cache

Status: accepted (Sprint 4 start). Relates to: architecture v1.3 section 9 and ADR-007 (this ADR changes the
language of the service; ADR-007's adapter, guards and limits are kept).

## Context

Architecture v1.3 describes `ai-chat-service` as a fourth Spring Boot service. The team asked for it to be
written in FastAPI (Python). The assistant is the one service that waits on an outside model provider, so a
separate service with its own failure mode was already the decision (ADR-007); the language does not change
that. Python also fits the model side best (streaming clients, future evaluation scripts).

## Decision

- **FastAPI service `ai-service`**, port 8084, under `lanci-backend/ai-service/`, same BigBang limits
  (150 lines per file, 3 files per folder, 90% coverage; CI job added). Paths `/api/v1/ai/*` (nginx routes
  them, with buffering off so answers stream as server-sent events).
- **One door to the provider**: `ChatModelPort`. Adapters: `gemini` (the provider LANCI uses), `anthropic` and `stub` (default in development and tests, writes a
  marked draft) (the two real ones share one streaming helper: server-sent events, 20 s timeout, one retry before the first word,
  circuit breaker). The real adapters are only tested against fake servers.
- **Connections** (all through one `Upstream` class: 1 s timeout, circuit breaker, never leaks raw errors):
  - identity-service, public: `/.well-known/jwks.json`. Tokens are verified in ai-service (RS256, issuer,
    audience, expiry, no single-purpose tokens) and permissions come from the token: `ai:chat:use`
    (students), `ai:brief:use` (businesses). The service never trusts the proxy.
  - identity-service, internal: `GET /api/v1/internal/students/{id}/status` with `X-Internal-Token`, only
    when a verified student chooses to share their school and field of study. The name is never kept or sent.
  - marketplace-service: one opportunity read with the caller's own token (only when the user chooses to
    talk about it; only ACTIVE ones are used) and the list of comparable opportunities for the budget range.
  - If a neighbour is down, the assistant still answers without that context. If the provider is down, the
    user gets `503 MODEL_UNAVAILABLE` and the message is given back to their daily allowance.
- **Cache** (one `Cached` class on top of a `Backend`; memory by default, Redis when `AI_CACHE_URL` is a
  `redis://` address; Redis failures are misses, never errors). What is cached, and why that is safe:

  | What | Lifetime | Key | Note |
  |---|---|---|---|
  | identity public keys | 10 min | one entry | unknown key id forces one refresh (at most every 30 s); last good keys kept if identity is down |
  | verified student's school and field | 60 s | student id | no name; matches architecture 3.2 ("cached 60 s") |
  | one opportunity | 60 s | opportunity id | only ACTIVE ones, so a paused one (visible to its owner only) never reaches another user from the cache |
  | budgets of similar opportunities | 5 min | kind and city | |
  | a generated brief | 1 h | hash of idea, kind, city, language, market range, prompt version, model | contains no user id: same input, same answer; prompt or model change = new key |

  One load per key at a time (many requests for the same thing share one upstream call). Never cached:
  conversation answers (they depend on the history), errors, missing values, the daily counter, and
  anything that decides access. A cached brief still counts toward the 30 messages a day.
- **Storage**: SQLite file (own database, as every LANCI service owns its data), behind a `Store` port.
  Conversations 90 days at most (purged every 6 hours), delete by owner, daily counter as one atomic
  statement (parallel messages cannot exceed 30).
- **Guards** (AI-03): CIN and card numbers refused, emails and phone numbers removed before storage and before
  the provider, a few harmful patterns refused, answers that ask for documents cut, a notice in the user's
  language on every reply, an opportunity description is passed as data inside `<opportunity>` tags.

## Consequences

- Departs from v1.3 in three ways: Python instead of Java (so no platform-lib; the problem+json shape,
  trace id header and token rules are re-implemented and tested), SQLite instead of PostgreSQL `aichat`, and an
  optional Redis (v1.3 says "no Redis in month 1": the default stays in memory).
- SQLite means one copy of the service for now. Before running two copies, switch the `Store` to PostgreSQL
  (the port is the only thing to implement) and set `AI_CACHE_URL` to Redis.
- Not done yet: the 50 risky requests that must fail the build (only a small set is tested), moderation by
  the provider, token and cost counters per reply (token counts are estimates), back-office usage view (AI-04),
  the web and mobile screens.
