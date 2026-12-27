# ai-service

The LANCI assistant, written in FastAPI (Python 3.13). Students get help writing an outreach message
(AI-01); businesses get a brief ready to post and a fair budget range in TND (AI-02); safety rules and a
daily limit apply to both (AI-03). Decisions: `../docs/adr/ADR-014-ai-service-fastapi-and-cache.md`.

## Run it

```powershell
pip install -r requirements-dev.txt
$env:LANCI_IDENTITY_BASE_URL = "http://localhost:8081"
$env:LANCI_MARKETPLACE_BASE_URL = "http://localhost:8083"
$env:LANCI_INTERNAL_TOKEN = "dev-internal-token"   # same value as identity-service's
python -m uvicorn app.main:app --port 8084
```

Needs identity-service (token keys) and marketplace-service (opportunities, budgets) to be reachable; without
them it still answers, just without that context. With `AI_PROVIDER=stub` (the default) answers are marked test
drafts, so the platform runs without a provider key. For a real model:
`AI_PROVIDER=gemini` (or `anthropic`) and `AI_PROVIDER_API_KEY` in your own `.env` (never commit it); default model `gemini-2.5-flash`, change it with `AI_MODEL`.
API pages: <http://localhost:8084/docs>.

## Endpoints (`/api/v1/ai`, signed in)

| Call | Who | What |
|---|---|---|
| `POST /conversations` `{purpose}` | `student_help`: `ai:chat:use`; `business_brief`: `ai:brief:use` | start a conversation |
| `GET /conversations`, `GET /conversations/{id}` | owner | my history |
| `DELETE /conversations/{id}` | owner | delete it now (AI-05) |
| `POST /conversations/{id}/messages` `{content, opportunityId?, shareProfile?}` | owner | the answer; send `Accept: text/event-stream` to stream `delta` events then `done` (or `error`) |
| `POST /briefs` `{idea, type?, city?}` | `ai:brief:use` | `{title, description, budget: {min, max, currency, basedOn} or null, cached}` |
| `GET /usage` | any assistant user | messages used today of 30 |
| `GET /healthz` | open | status, model, cache hits and misses |

Errors are `application/problem+json` like the other services: `UNAUTHORIZED`, `FORBIDDEN`, `NOT_FOUND`,
`MESSAGE_REFUSED` (with `reason`: `CIN_DETECTED`, `CARD_DETECTED`, `HARMFUL_CONTENT`), `DAILY_LIMIT_REACHED`,
`MODEL_UNAVAILABLE`, `VALIDATION_FAILED`.

## Cache

Everything that crosses to another service is cached (keys, verified-student profile, opportunities, market
budgets) and so are generated briefs (same input, same answer for an hour, no provider call). Memory by default;
set `AI_CACHE_URL=redis://host:6379/0` to share it between copies. Lifetimes: `AI_JWKS_TTL`,
`AI_STANDING_TTL`, `AI_OPPORTUNITY_TTL`, `AI_BUDGET_TTL`, `AI_BRIEF_TTL` (seconds). See `/healthz` for hits and
misses. The table of what is cached and why it is safe is in ADR-014.

## Test

```powershell
python -m pytest -q --cov=app --cov-report=term-missing
```

The tests run the real app with a real in-memory SQLite and fake neighbours; no network, no Docker. The Redis
adapter is tested with a fake client (`redis` is only imported when `AI_CACHE_URL` is a `redis://` address).

## Layout

```
app/
  main.py config.py wiring.py   start-up, settings, the one place that builds everything
  api/        routes (conversations, briefs) and shared helpers
  chat/       the message flow and the prompt/context builder
  briefs/     brief generation and the budget range
  guards/     input guard (refuse, remove) and output guard (cut, notice)
  model/      ChatModelPort, the stub and the Anthropic adapter
  clients/    identity and marketplace clients, one Upstream (timeout + circuit breaker)
  cache/      Cached, memory and Redis backends
  security/   key store (JWKS) and token checking
  store/      conversations and the daily counter (SQLite)
  prompts/    versioned prompt files (student-help.v1.txt, ...)
```
