# API response format

Every JSON answer of the identity, marketplace and AI services has the same shape. This is a **breaking change**
for any client that read the old bodies (the Flutter app, scripts): see "Migrating a client".

## Success

```json
{
  "success": true,
  "status": 200,
  "message": "OK",
  "data": { "...": "exactly what the endpoint returned before" },
  "meta": {
    "traceId": "5b1c…",
    "timestamp": "2026-12-18T10:15:30.123Z",
    "durationMs": 12,
    "path": "/api/v1/opportunities"
  }
}
```

`data` is the old body, unchanged (an object, a page `{items,total,…}`, or a list). `status` repeats the HTTP status,
`message` is its standard reason ("OK", "Created", …). A `204` stays without a body.

## Failure

```json
{
  "success": false,
  "status": 409,
  "message": "This email is already used.",
  "error": {
    "code": "EMAIL_ALREADY_USED",
    "type": "https://lanci.tn/problems/email-already-used",
    "title": "Email already used",
    "detail": "This email is already used.",
    "errors": [{ "field": "email", "code": "TAKEN", "message": "…" }],
    "retryAfterSeconds": 30
  },
  "meta": { "traceId": "…", "timestamp": "…", "durationMs": 4, "path": "/api/v1/auth/register" }
}
```

- `error.code` is the stable value clients switch on. `error.errors` lists the fields at fault (validation, 422).
- Extra details of the old problem body (`retryAfterSeconds`, …) stay inside `error`.
- `message` is the human sentence (the problem's `detail`, else its `title`).
- Failures from the security filters (401 / 403) and the rate limiter (429) have the same shape.
- The content type is `application/json` (it was `application/problem+json`).

## Response time

`meta.durationMs` is the time from the first filter to the moment the body is written. The same value is in the
`X-Response-Time: 12ms` header (exposed to browsers through CORS). `meta.traceId` equals the `X-Request-Id` header.

## What is not wrapped

| Answer | Why |
|---|---|
| `/api/v1/internal/**` (service to service) | other services and libraries read these bodies |
| `/.well-known/jwks.json` | the JWKS format is fixed by the standard |
| `/actuator/**`, `/healthz`, API docs | probes and tools |
| Server-sent events of the AI chat | a stream, not one document |
| `204` answers | no body |

## Migrating a client

1. **Quick way, no code change:** send `X-Response-Format: raw`. The service answers with the old bodies and
   `application/problem+json` errors. The mobile app can use this until it reads the envelope.
2. **Read the envelope:** on success use `data`; on failure use `error.code` / `error.errors`. The web app and the
   back office do it once, in `core/http/envelope.ts` (an Angular interceptor), so no service changed.

Service to service calls (the AI service reading marketplace) send the raw header.

## Where it lives

- `platform-lib`: `response/ApiEnvelope`, `response/ResponseEnvelopeAdvice` (wraps controller bodies and the
  problems the exception handlers return), `error/ProblemJson.write` (security filters), `trace/RequestInfo`
  (timer, path, raw flag, set by `TraceIdFilter`). `@NoEnvelope` keeps a controller bare.
- `ai-service`: `app/core/errors.py` (`problem()` and the trace middleware).
- Tests: Java integration tests send `X-Response-Format: raw` by default (`BareResponses`) so they keep checking the
  endpoints' own bodies; `EnvelopeIT` in each service checks the envelope. In `ai-service` the test client does the
  same, and `tests/api/test_envelope.py` checks the envelope.
- nginx lets browsers send `X-Response-Format` and read `X-Response-Time`.
