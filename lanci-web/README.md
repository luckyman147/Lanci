# lanci-web

LANCI public web app (students and businesses). Angular 20, standalone components, signals, zoneless.
Screens come from `LANCI-mockups.pdf`: W01 home, W02 sign up, W03 sign in, W16 account settings, plus
the pages the mockups do not draw but the stories need (check your inbox, confirm email, forgot and
reset password). French, English and Arabic (right to left) are built in.

## Run it

1. Start the backend (`lanci-backend`, see its `docker-compose.yml`, or run `identity-service` with
   `SPRING_PROFILES_ACTIVE=dev`).
2. Start the web app:

```powershell
npm install
npm start
```

The dev server listens on <http://localhost:4200> and forwards `/api` and `/.well-known` to
`http://localhost:8081` (identity-service). To use another address, for example the nginx entry point
on 8080:

```powershell
$env:LANCI_API = "http://localhost:8080"; npm start
```

The browser only ever talks to one origin, so the HTTP-only refresh cookie needs no CORS setup.
With the `dev` profile the backend seeds one confirmed account per role, for example
`student@dev.lanci.tn` / `dev-password-123` (team roles cannot sign in here: they use the back office).

## Student verification (Sprint 2)

Signed-in students get **Vérification** in the menu (`/app/verification`):

| Route | Screen |
|---|---|
| `/app/verification` | W06 status: not started, pending (with a timeline), verified, refused with the reviewer's reason, expired |
| `/app/verification/details` | W04 the nine fields; each problem is shown by the server next to its field |
| `/app/verification/documents` | W05 student card, CIN front and back; privacy notice first, files checked for type, size and sharpness |

The documents page asks for the privacy notice before it opens the upload zones (story V-10 says "before
uploading"), so the checkbox sits above the files instead of beside the submit button as drawn.

## Landing page in 3D

The home page opens with a 3D stage (`src/app/features/home/stage/`), built the way "Build 3D websites" recommends:
one hero object, real HTML text over a fixed canvas, and the scroll moving the camera.

- **The mark is your logo.** `mark-geometry.ts` reads `public/logo-mark.png`, traces the outline of each shape (`outline.ts`),
  extrudes it with a rounded edge and paints it with the logo's own gradient, so changing the logo file changes the 3D mark.
- **Three screens, one scene** (`keyframes.ts`): the mark and the text swap sides, a verification ring appears, then project
  cards fan out. The scene eases toward each pose, so motion settles instead of snapping.
- **Rules kept:** the 3D code is lazy-loaded after first paint (a still logo shows first); pixel ratio capped at 2 (1.5 on
  phones, with fewer cards and no shadows); drawing pauses when the stage is off-screen; everything is disposed on leaving;
  the canvas never takes scroll or clicks; text stays real HTML (translatable, readable, indexable); the canvas has a label.
- **Fallbacks:** without WebGL, or with the system's "reduce motion" on, the page is flat: the still logo (or one still frame)
  and the three screens stacked, with no scroll story.
- Light on purpose: one draw call for the 14 cards, no real-time shadows, no post-processing; a test checks the draw-call and
  triangle budget.

### The rest of the landing page

After the 3D stage (`features/home/sections/`), in this order: a four-fact strip; six kinds of work (each opens the board
already filtered, `/opportunities?type=LOGO`); the real opportunities; a student section and a business section, each with a
preview card; a dark verification band; the AI assistant; "how it works"; six questions; and a closing call to action.

- Only true facts: no invented numbers, reviews or logos. The preview cards use made-up people and are labelled
  "Exemple d'aperçu" and hidden from screen readers.
- Motion is small and eased: sections fade in as they scroll into view (`appReveal`, shown at once with "reduce motion", and
  shown after 1.5 s if a background tab never reports visibility, so content is never left invisible); preview cards lean a few
  degrees toward the pointer (`appTilt`, not on touch).
- All three languages, with Latin names kept in order inside Arabic text.

## Marketplace (Sprint 3)

The public landing page and `/opportunities` show real opportunities from `marketplace-service` (search by
words, city, kind of work and work place; "show more" pages). If the marketplace is empty and nobody is
searching, the landing page falls back to the labelled examples.

| Route | Who | Screen |
|---|---|---|
| `/opportunities/:id` | signed in | the whole opportunity; a verified student can apply, others are sent to verification |
| `/app/applications` | student | my applications and their status (sent, seen, shortlisted, accepted, declined) |
| `/app/company` | business | the company page |
| `/app/opportunities` | business | my opportunities: edit, pause, resume, close, delete, applicant count |
| `/app/opportunities/new`, `/:id/edit` | business | post or edit (one form) |
| `/app/opportunities/:id/applicants` | business | applicants with their verified school; shortlist, accept, decline |

The dev server sends company, opportunity, business and application calls to marketplace-service
(`LANCI_MARKET_API`, default `http://localhost:8083`) and everything else to identity-service (`LANCI_API`).

```powershell
$env:LANCI_API = "http://localhost:8081"; $env:LANCI_MARKET_API = "http://localhost:8083"; npm start
```

## Portfolio (students)

| Route | Who | Screen |
|---|---|---|
| `/app/portfolio` | student | my projects: cover image, tags, Visible or Hidden, show or hide, edit, delete |
| `/app/portfolio/new`, `/:id/edit` | student | add or edit a project (title, description, link, up to 5 tags); images are added on the edit page: up to 6 JPG or PNG of 5 MB, checked in the browser first and again by the server |
| `/students/:id/portfolio` | signed in | a student's Visible projects (a business reaches it with "View portfolio" on the applicants screen) |

Portfolio calls go to marketplace-service like the other marketplace paths (`/api/v1/portfolio`).

## AI assistant

`/app/assistant`, for students (permission `ai:chat:use`) and businesses (`ai:brief:use`). Students chat to write an
outreach message; a "Demander de l'aide à l'assistant" button on an opportunity opens the chat about that opportunity,
and a checkbox shares their school and field of study (verified students). Businesses write one sentence and get a
listing and a fair TND budget range, then "Use this listing" opens the posting form already filled in. The page shows
what is left of today's 30 messages, the "AI answers can be wrong" notice, and lets people reopen or delete their
conversations. Calls go to ai-service (`LANCI_AI_API`, default `http://localhost:8084`).

```powershell
$env:LANCI_API = "http://localhost:8081"; $env:LANCI_MARKET_API = "http://localhost:8083"; $env:LANCI_AI_API = "http://localhost:8084"; npm start
```

## Back office (`projects/backoffice`)

A separate Angular app for the LANCI team (English only): sign-in in two steps (O01, with first-time
authenticator set-up), the verification queue (O03) and the case review (O04). It is a second project of
this workspace, with its own session (`X-LANCI-App: backoffice`, 30 minutes idle).

```powershell
npm run start:office      # http://127.0.0.1:4300
```

Open it on `127.0.0.1`, not `localhost`: browsers share cookies between ports of the same host name, so the
two apps would overwrite each other's refresh cookie in development (in production they have separate
host names). With the `dev` backend profile, sign in as `reviewer@dev.lanci.tn` / `dev-password-123`; the
first sign-in shows a key to add to an authenticator app.

A reviewer claims a case when opening it (15 minutes), the documents are fetched decrypted from the server
and shown from memory for 60 seconds, and every opening is logged on the server. Deciding needs a token
issued in the last 5 minutes; the app refreshes and retries once by itself.

## Test and build

```powershell
npm test -- --watch=false --browsers=ChromeHeadless
npm run test:office -- --watch=false --browsers=ChromeHeadless

```powershell
npm test -- --watch=false --browsers=ChromeHeadless
npm run build
```

## How sessions work

- The access token lives in memory only. The refresh token is an HTTP-only cookie.
- `provideAppInitializer` restores the session before the first page opens, so a reload keeps you
  signed in. A tiny flag in localStorage ("this browser had a session") avoids a pointless refresh call
  for visitors; it contains no token and no personal data.
- Parallel 401 responses share one refresh, tabs take turns through the Web Locks API, and the refresh
  and sign-in calls are never retried (see `core/auth/interceptors.ts`).

## Layout

```
src/app/
  core/       api client, auth (store, service, interceptors, guards), i18n (fr, en, ar)
  shared/     header, logo, password field, form validators
  features/   home, auth (sign-up, sign-in, check-email, confirm-email, forgot/reset password), account
```

Design tokens (colours, Segoe UI, buttons, badges, fields, cards, chips) are in `src/styles.css`.
