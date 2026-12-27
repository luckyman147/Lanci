# LANCI

Real projects for Tunisian students, and talent for local businesses.

Students prove they are students, build a portfolio and apply to paid work. Businesses get verified, post
opportunities, chat with candidates and confirm the finished job. Staff review identities and moderate from a back
office. The interface is in French, English and Arabic (right to left).

**Promotion video:** coming soon.

## Architecture in 90 seconds

[![Animated preview of the architecture video](docs/video/preview.gif)](docs/video/lanci-architecture.mp4)

[Watch the full video (MP4, 92 s, no sound)](docs/video/lanci-architecture.mp4)

## The platform at a glance

![Overall architecture](docs/diagrams/01-overview.png)

```mermaid
flowchart LR
  WEB["Web app<br/>Angular"] & BO["Back office<br/>Angular"] -->|"/api/v1"| GW["Gateway<br/>nginx"]
  GW --> ID["identity-service<br/>Spring Boot :8081"]
  GW --> MK["marketplace-service<br/>Spring Boot :8083"]
  GW --> AI["ai-service<br/>FastAPI :8084"]
  GW -. "find healthy instances" .-> CONSUL[("Consul")]
  ID --> PG[("PostgreSQL<br/>identity_auth, marketplace")]
  MK --> PG
  ID -->|"events"| MQ{{"RabbitMQ"}}
  MK -->|"events"| MQ
  MQ --> NT["notification-service<br/>Spring Boot :8085"]
  MQ --> ID
  MQ --> MK
  NT --> SMTP["SMTP"]
  AI --> LLM["Gemini"]
```

## Microservices

| Service | Stack | What it does | Owns |
|---|---|---|---|
| **gateway** | nginx | One public entry point: path routing, rate limits, short cache of the opportunity list, upload size limits, `X-Request-Id`, security headers | nothing |
| **identity-service** | Java 21, Spring Boot 3.3 | Sign-up, sessions, two-step sign-in, roles and permissions, student and company verification, in-app notifications, avatars, staff audit log, platform settings and lists | database `identity_auth`, encrypted identity documents |
| **marketplace-service** | Java 21, Spring Boot 3.3 | Company pages, opportunities, applications, job delivery and reviews, chat, portfolio (projects, images, links, CV), moderation | database `marketplace`, portfolio files |
| **ai-service** | Python, FastAPI | Student chat, business project briefs, "fill this form with AI", daily limits, answer cache | its own data volume |
| **notification-service** | Java 21, Spring Boot 3.3 | Turns messages into emails in fr / en / ar | no database |
| **platform-lib** | Java library | Shared response envelope, errors, security, events and outbox, image safety, tracing, service registration | n/a |

Inside each Java service the layers are `api → app → domain`, with `infra` implementing the ports. ArchUnit tests
fail the build when a layer is bypassed.

## How the services talk

No service reads another service's tables. There are three ways to communicate.

### 1. Signed tokens

![Sign-in and token verification](docs/diagrams/02-authentication.png)

identity-service issues a short-lived RS256 access token and a rotating refresh token (HttpOnly cookie on the web).
The other services verify the signature themselves with the public keys at `/.well-known/jwks.json`, so a normal
request needs no call to identity-service. Authorization is permission based and denies by default.

### 2. Internal HTTP, only when the answer is needed now

Endpoints under `/api/v1/internal/*` are not routed by the gateway and require a shared service token.

| Caller | Asks | For |
|---|---|---|
| marketplace, ai | identity: `students/{id}/status` | Is this student verified right now? |
| marketplace, ai | identity: `settings` | Platform settings such as daily limits |
| notification | identity: `users/{id}/contact` | Where to send the email about an event |
| ai | marketplace: opportunities (public API) | Ground answers in real listings |

### 3. Messages through RabbitMQ, for everything that can happen later

![Messaging](docs/diagrams/03-events.png)

The change and its message are written in one database transaction (**outbox pattern**), then relayed to RabbitMQ
with a broker confirmation. Failed deliveries are retried and then kept in a failed queue.

```mermaid
sequenceDiagram
  participant S as Student
  participant MK as marketplace-service
  participant MQ as RabbitMQ (lanci.events)
  participant NT as notification-service
  participant ID as identity-service
  S->>MK: apply to an opportunity
  MK->>MK: save application + outbox row (one transaction)
  MK-->>S: accepted
  MK->>MQ: application.received
  par email
    MQ->>NT: its own queue
    NT->>ID: who do I write to?
    NT->>NT: send email
  and in-app bell
    MQ->>ID: its own queue
    ID->>ID: add to the business inbox
  end
```

| Message | From | To | Effect |
|---|---|---|---|
| email request (`lanci.email`) | identity | notification | Confirm address, reset password, invite, verification result |
| `application.*`, `chat.message`, `job.*`, `opportunity.moderated` | marketplace | notification, identity | Email and in-app notification |
| `user.suspended`, `user.reactivated` | identity | marketplace | Hide or restore a business's opportunities |
| `company.verification-decided` | identity | marketplace | Mark the company verified or not |
| `audit.recorded` | marketplace | identity | One activity log for all staff actions |

## Two flows worth knowing

### Student verification

![Student verification](docs/diagrams/04-verification.png)

Documents are checked (type, size, sharpness, with optional ClamAV scan and OCR card check), encrypted by the
service with a key per file, and only then stored. A reviewer decides in the back office. Identity numbers are
never stored in clear.

### AI assistant

![AI assistant](docs/diagrams/05-ai.png)

The model sits behind a provider port (`gemini`, `anthropic`, or a local `stub`). What people type is treated as
data, not as instructions, and each person has a daily message limit.

## Screens

| | |
|---|---|
| ![Opportunities](lanci-web/screenshots/02-opportunities.png) | ![Business opportunities](lanci-web/screenshots/32-business-my-opportunities.png) |
| ![Job chat](lanci-web/screenshots/21-student-chat-job-in-progress.png) | ![Back office dashboard](lanci-web/screenshots/60-backoffice-dashboard.png) |

## Repository layout

```
lanci-backend/
  identity-service/      marketplace-service/    notification-service/
  ai-service/            platform-lib/
  deploy/                nginx gateway and database init
  docs/                  decision records and topic notes
  docker-compose.yml
lanci-web/
  src/                   public web app (also serves the back office under /admin)
  projects/backoffice/   back office
docs/
  diagrams/  video/      what you see on this page
```

## Run it locally

You need Docker, and Node.js with npm for the web app.

**Backend.** In `lanci-backend`, create a `.env` file with one line:

```
IDENTITY_DB_PASSWORD=pick-any-local-password
```

Then start everything:

```powershell
docker compose up --build
```

**Web app.** In `lanci-web`, point the dev server at the gateway and start it:

```powershell
$env:LANCI_API = "http://localhost:8080"; $env:LANCI_MARKET_API = $env:LANCI_API; $env:LANCI_AI_API = $env:LANCI_API
```

```powershell
npm install
```

```powershell
npm start
```

| URL | What |
|---|---|
| http://localhost:4200 | Web app |
| http://localhost:8080 | API gateway |
| http://localhost:8025 | MailHog, the development mailbox |
| http://localhost:15672 | RabbitMQ management |
| http://localhost:8500 | Consul |

The assistant answers with a local stub by default. For real answers add to `.env`: `AI_PROVIDER=gemini`,
`AI_PROVIDER_API_KEY=your key`, and `AI_MODEL=` a model your key can use (the default, `gemini-2.5-flash`, is not
available to new keys). Other settings are listed in [`.env.example`](lanci-backend/.env.example); add only the
ones you need.

> **Local development only.** The compose file runs the `dev` profile: seeded accounts with a known password, and
> default tokens and keys that are public in this repository. Never expose this setup to a network. A real
> deployment needs the production profile, its own secrets and TLS.

## Tests

```powershell
cd lanci-backend; mvn -B verify
```

```powershell
cd lanci-backend/ai-service; pip install -r requirements-dev.txt; python -m pytest -q
```

```powershell
cd lanci-web; npm test
```

The Java integration tests use Testcontainers, so Docker must be running.

## More reading

- [Architecture decision records](lanci-backend/docs/adr)
- [API response format](lanci-backend/docs/API-RESPONSE-FORMAT.md)
- [Web app notes](lanci-web/README.md)
