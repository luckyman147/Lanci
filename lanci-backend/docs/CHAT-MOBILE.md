# Chat: contract for the mobile app

Chat between a student and the business that **accepted** their application. All calls go through the gateway with the usual
`Authorization: Bearer` + `X-LANCI-App: mobile` headers. The caller needs the permission `chat:own:use` (both roles have it;
a token issued before this release must be refreshed once to carry it).

| Call | Purpose |
|---|---|
| `GET /api/v1/applications/conversations` | Open chats: `[{applicationId, opportunityTitle, otherName, lastBody?, lastAt?, unread}]`, newest first |
| `GET /api/v1/applications/{id}/messages?after=<ISO instant>` | Messages, oldest first (max 200). Without `after`: the whole thread. With `after`: only newer ones. `[{id, senderId, mine, body, createdAt}]` |
| `POST /api/v1/applications/{id}/messages` `{body}` | Send (1–2000 chars after trim). `201` + the message |
| `POST /api/v1/applications/{id}/messages/read` | Mark the thread read → `204` |
| `GET /api/v1/applications/unread` | `{count}` of unread messages over all chats |

Errors (problem+json): `404` not a participant or unknown (never reveals existence), `409 WRONG_STATE` application not accepted yet,
`422 VALIDATION_FAILED` with `errors[0].code` `EMPTY` or `TOO_LONG`, `429 TOO_MANY_MESSAGES` (30 per minute).

The chat opens when the application status becomes `ACCEPTED` (the `status` of `GET /applications/mine`).

## Suggested mobile work (no push provider yet)
- `features/chat/` with the same layers as `features/applications/`: a Riverpod controller that polls `messages?after=` every
  4 s while the thread is on screen (20 s when the app is in the background), de-duplicates by `id`, calls `read` when new messages
  from the other side arrive.
- Local notifications (`flutter_local_notifications`): poll `unread` while the app runs (every 30 s) and fire one when the count rises;
  also fire one when an application turns `ACCEPTED`. A periodic background task (WorkManager, ≥ 15 min on Android) can do the same.
  A closed app gets nothing except the **email** the backend already sends (accept + each chat, at most one per conversation per 10 min).
- Real push later: add Firebase, a `device_tokens` table in marketplace and a send step in notification-service next to the email.

# Job loop and reviews (after the acceptance)

Status of an application now continues: `ACCEPTED` → (student delivers) `DELIVERED` → (business confirms) `COMPLETED`, or the
business sends it back and it returns to `ACCEPTED` with a note. The chat stays open in all three. New permissions:
`job:own:deliver` (student), `job:received:decide` (business), `review:own:write` (both): refresh the token once.

| Call | Who | Purpose |
|---|---|---|
| `GET /api/v1/applications/{id}/job` | both | `{status, opportunityTitle, studentName, businessName, iAmStudent, delivery?{note,link,deliveredAt,changesNote?,changesAt?}, myReview?{stars,comment}, theirReview?}` (`theirReview` only after I reviewed, or after 14 days) |
| `POST /api/v1/applications/{id}/delivery` `{note, link}` | student | Deliver (link must be https). 204. Only from `ACCEPTED` |
| `POST /api/v1/business/applications/{id}/confirm` | business | `DELIVERED` → `COMPLETED`. 204 |
| `POST /api/v1/business/applications/{id}/changes` `{note}` | business | `DELIVERED` → `ACCEPTED`. 204 |
| `POST /api/v1/applications/{id}/review` `{stars 1-5, comment ≤500}` | both | Only when `COMPLETED`, once per side. 204 |
| `GET /api/v1/reviews/students/{studentId}` | any signed in | `{average, count, items[]}` of the public reviews |

Errors: `409 WRONG_STATE` (wrong step, or already reviewed), `404` (not a participant / no job yet), `422` with `errors[0].code`
`LINK_FORMAT`, `EMPTY`, `TOO_LONG`, `OUT_OF_RANGE`. Emails go out for delivered, changes requested and completed.
`my applications` can now return the statuses `DELIVERED` and `COMPLETED`.
