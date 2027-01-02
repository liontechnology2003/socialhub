# MindConnect

MindConnect is a hybrid social networking web application (Instagram-style following,
posts and stories plus Facebook-style friendships, groups and messaging). This
repository contains the Angular 22 SPA, a Spring Boot 4.2 / Spring Cloud 2026
microservices backend, and Docker Compose infrastructure.

**Implemented so far:** Phases 1–6 — foundation, identity and relationships,
media and content, feed and stories, notifications and messaging, and groups
(registration/login with JWT access tokens and rotating refresh-token cookies,
profiles and privacy, friend requests, following, blocking, posts and media,
chronological feed and stories, private messaging with notifications, and
public/private groups, plus the corresponding Angular pages).

- Requirements and design: [`MindConnect_SRS.md`](MindConnect_SRS.md)
- Work breakdowns: [`docs/phase-1-wbs.md`](docs/phase-1-wbs.md),
  [`docs/phase-2-wbs.md`](docs/phase-2-wbs.md),
  [`docs/phase-3-wbs.md`](docs/phase-3-wbs.md),
  [`docs/phase-4-wbs.md`](docs/phase-4-wbs.md),
  [`docs/phase-5-wbs.md`](docs/phase-5-wbs.md),
  [`docs/phase-6-wbs.md`](docs/phase-6-wbs.md)
- API contracts: [`docs/api/phase-2.md`](docs/api/phase-2.md) through
  [`docs/api/phase-5.md`](docs/api/phase-5.md)
- Domain events: [`docs/architecture/events.md`](docs/architecture/events.md)

## Architecture

```text
Angular SPA (:4200)
        |
        v  /api, /ws (dev proxy)
API Gateway (:8080)  ── CORS, correlation IDs, routing
        |
        +--> auth-service (:8081) ────────── auth_db
        +--> profile-service (:8082) ─────── profile_db
        +--> social-graph-service (:8083) ── social_db
        +--> media-service (:8084) ───────── media_db ──> MinIO
        +--> content-service (:8085) ─────── content_db
        +--> feed-service (:8086) ────────── feed_db
        +--> story-service (:8087) ───────── story_db
        +--> messaging-service (:8088) ───── messaging_db (+ STOMP /ws/messages)
        +--> notification-service (:8089) ── notification_db
        +--> group-service (:8090) ───────── group_db

All business services use RabbitMQ (:5672, management :15672) and own one
PostgreSQL database on the shared local PostgreSQL instance (:5432).
```

Each backend service is an independently deployable Spring Boot application
with Actuator health probes (`/actuator/health`, `/actuator/health/liveness`,
`/actuator/health/readiness`), structured JSON (ECS) console logs and a
`X-Correlation-Id` filter. Flyway migrations are enabled and every service
ships its domain schema under `src/main/resources/db/migration`.

## Phase 2 capabilities

- **Auth Service** (`:8081`): register (normalized unique email/username,
  password policy, BCrypt), login (short-lived HS256 JWT access token + HttpOnly
  rotating refresh cookie), refresh rotation with replay rejection, logout
  revocation, per-IP auth rate limiting, `UserRegistered` outbox event.
- **Profile Service** (`:8082`): consumes `UserRegistered` idempotently to
  create default profile/privacy settings; `GET/PATCH /api/v1/me/profile`,
  `GET/PATCH /api/v1/me/privacy`, and privacy-aware `GET /api/v1/users/{userId}`
  (private accounts hide bio/avatar/cover from non-owners).
- **Social Graph Service** (`:8083`): friend requests (send/list/accept/reject/
  cancel), friends list/removal, following (public auto-accept, private
  approval, follow-request approve/reject, followers/following lists),
  block/unblock with cascade removal and interaction blocking. Visibility is
  read from Profile Service and fails closed if unavailable.
- **Angular SPA**: login/register, session restore via refresh cookie,
  transparent refresh-on-401 + retry, profile view `/profile` and
  `/users/:userId` with privacy-aware rendering and relationship actions,
  profile edit, privacy settings, and a connections page for friend requests,
  friends, follow requests, followers/following and blocks.
- **Security details** and refresh-cookie handling: see
  [ADR 0001](docs/adr/0001-refresh-token-cookie-and-jwt-access-tokens.md).

## Prerequisites

- Java 25 (the Maven Wrapper is committed; no local Maven install is needed)
- Node.js 24+ and npm
- Docker Desktop / Docker Engine with Compose v2

## Repository layout

```text
socialhub/
├── backend/                 Maven multi-module project (11 services + gateway + common)
├── frontend/socialhub-web/  Angular 22 application
├── infrastructure/          PostgreSQL init scripts, placeholder infra folders
├── docs/                    architecture, ADRs, API and database docs, phase WBS files
├── tests/                   integration and end-to-end test placeholders
├── docker-compose.yml
├── .env.example
└── MindConnect_SRS.md
```

## Quick start (local development)

### 1. Start infrastructure

```powershell
Copy-Item .env.example .env   # optional; defaults work without a .env
docker compose up -d
docker compose ps
```

This starts:

| Component | Port(s) | Notes |
|---|---|---|
| PostgreSQL 17 | 5432 | Creates 10 service databases/roles on first start |
| RabbitMQ 4 (management) | 5672, 15672 | UI: <http://localhost:15672> (`socialhub` / `socialhub_dev_password`) |
| MinIO | 9000, 9001 | API :9000, Console :9001 (`socialhub_minio` / `socialhub_minio_dev_password`) |
| `minio-init` (one-shot) | — | Creates private bucket `socialhub-media` |

> **MinIO image note:** MinIO no longer publishes its official images on Docker
> Hub. Local development uses the compatible community-maintained
> `pgsty/minio` / `pgsty/mc` images (pinned by release tag), which is permitted
> by the SRS ("MinIO or compatible object storage").
>
> All credentials in `docker-compose.yml` and `.env.example` are **development
> only**. PostgreSQL init scripts only run on a fresh `postgres_data` volume; run
> `docker compose down -v` to reset local data.

### 2. Build and test the backend

```powershell
cd backend
.\mvnw.cmd verify
```

On macOS/Linux use `./mvnw verify`.

### 3. Run services on the host (optional)

After the infrastructure is up and the backend has been built (`verify`), start
any service or the gateway from its packaged jar:

```powershell
java -jar backend\auth-service\target\auth-service-0.1.0-SNAPSHOT.jar
java -jar backend\api-gateway\target\api-gateway-0.1.0-SNAPSHOT.jar
```

Service defaults connect to `localhost:5432` (`auth_db` / `auth_user` /
`auth_password` for auth-service, etc.), `localhost:5672` and — for media —
MinIO on `localhost:9000`. Override with environment variables (`DB_URL`,
`DB_USERNAME`, `DB_PASSWORD`, `RABBITMQ_*`, `JWT_SECRET`, `PROFILE_SERVICE_URI`)
or `SPRING_*` properties.

To try the Phase 2 flow locally, start `postgres`, `rabbitmq`, `auth-service`,
`profile-service`, `social-graph-service`, `api-gateway` (or the `apps`
profile), then run the frontend and open <http://localhost:4200/register>.
`JWT_SECRET` must be at least 32 bytes and shared by every service that
validates access tokens (all services do). Set
`socialhub.auth.refresh-cookie-secure=true` when serving over HTTPS.

Check a service or the gateway:

```powershell
Invoke-RestMethod http://localhost:8080/actuator/health
Invoke-RestMethod http://localhost:8081/actuator/health
```

Or run the complete backend stack in Docker:

```powershell
docker compose --profile apps up -d --build
```

The `apps` profile builds and starts `api-gateway` plus all 10 business
services, with service DNS names wired into the gateway and each service
pointed at its own database.

### 4. Run the Angular frontend

```powershell
cd frontend\socialhub-web
npm ci
npm start
```

Open <http://localhost:4200>. The dev server proxies `/api` and `/ws` to the API
Gateway at `http://localhost:8080` (`proxy.conf.json`).

Build and test:

```powershell
npm run build
npm test -- --watch=false
```

## Ports

| Service | Port |
|---|---|
| Angular dev server | 4200 |
| API Gateway | 8080 |
| auth-service | 8081 |
| profile-service | 8082 |
| social-graph-service | 8083 |
| media-service | 8084 |
| content-service | 8085 |
| feed-service | 8086 |
| story-service | 8087 |
| messaging-service | 8088 |
| notification-service | 8089 |
| group-service | 8090 |
| PostgreSQL | 5432 |
| RabbitMQ / management UI | 5672 / 15672 |
| MinIO API / console | 9000 / 9001 |

## Gateway routes

| Path prefix | Target service | Status |
|---|---|---|
| `/api/v1/auth/**` | auth-service | Implemented (Phase 2) |
| `/api/v1/me/profile`, `/api/v1/me/privacy`, `/api/v1/users/{userId}` | profile-service | Implemented (Phase 2) |
| `/api/v1/users/{userId}/friend-requests`, `/follow`, `/block`, `/api/v1/friend-requests/**`, `/api/v1/me/friend-requests`, `/api/v1/me/friends/**`, `/api/v1/me/followers/**`, `/api/v1/me/following/**`, `/api/v1/me/follow-requests/**`, `/api/v1/me/blocks` | social-graph-service | Implemented (Phase 2) |
| `/api/v1/media/**` | media-service | Implemented (Phase 3) |
| `/api/v1/posts/**`, `/api/v1/comments/**` | content-service | Implemented (Phase 3) |
| `/api/v1/feed/**` | feed-service | Implemented (Phase 4) |
| `/api/v1/stories/**` | story-service | Implemented (Phase 4) |
| `/api/v1/conversations/**`, `/ws/messages/**` | messaging-service | Implemented (Phase 5) |
| `/api/v1/notifications/**` | notification-service | Implemented (Phase 5) |
| `/api/v1/groups/**` | group-service | Implemented (Phase 6) |

Upstream URIs are overridable with `*_SERVICE_URI` environment variables (see
`.env.example`).

## Configuration and environment variables

- `.env.example` documents optional Compose overrides (ports, credentials,
  CORS origin, `JWT_SECRET`, gateway upstream URIs). Copy it to `.env` if you
  need changes.
- Backend services read `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
  `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`,
  and `JWT_SECRET` (HMAC secret for access tokens, minimum 32 bytes; the
  development default is documented in `.env.example`).
- `social-graph-service` reads `PROFILE_SERVICE_URI` (default
  `http://localhost:8082`; Compose sets `http://profile-service:8082`) to look
  up account visibility.
- `auth-service` reads optional `socialhub.auth.refresh-token-ttl`,
  `socialhub.auth.refresh-cookie-secure` (set `true` behind HTTPS) and
  `socialhub.auth.rate-limit.*` settings.
- API Gateway reads `CORS_ALLOWED_ORIGINS` and the `*_SERVICE_URI` variables.
- `messaging-service` reads `PROFILE_SERVICE_URI` and `SOCIAL_GRAPH_SERVICE_URI`
  (internal clients for `message_permission` and blocks; Compose sets the
  service DNS names), `MESSAGING_ALLOWED_ORIGIN_PATTERNS` (default
  `http://localhost:4200`) and `MESSAGING_MAX_MESSAGE_LENGTH` (default `2000`).

## Updating the Instabox deployment

The deployed instance runs on an Instabox cloud box:

- Box: `instabox-box-e44ec1` (user `anass`), code at `/data/home/socialhub`
- SSH: `ssh -p 2222 ibssh_qxoyiufbkgquugs3lntuqh3teq@ssh.instabox.sh`
- Public URL: `https://4200-agq4d2oxtpfuy4y47csu5hndam.instabox.tech/`

Update flow (run on the box, not on the local PC):

```bash
# 1. Push changes from the local PC first: git push origin main

# 2. SSH into the box
ssh -p 2222 ibssh_qxoyiufbkgquugs3lntuqh3teq@ssh.instabox.sh

# 3. Pull latest code
cd /data/home/socialhub
git status
git pull --ff-only origin main

# 4. See which services changed
git diff --name-only HEAD@{1} HEAD \
  | awk -F/ '/^backend\//{print $2} /^frontend\//{print "frontend"}'
```

Rebuild only the changed services, in small batches (the box root disk is
16 GB; building everything at once fills it):

```bash
docker compose --profile apps build content-service profile-service
docker builder prune -af

docker compose --profile apps build api-gateway media-service
docker builder prune -af

# Repeat for other changed services, then:
docker compose --profile apps build frontend
docker builder prune -af
```

Restart and verify:

```bash
docker compose --profile apps up -d --no-build content-service profile-service api-gateway media-service frontend

docker compose --profile apps ps
docker compose --profile apps logs --tail=50 content-service
df -h /
```

Notes:

- `.env` on the box includes the public URL in `CORS_ALLOWED_ORIGINS`
  (`http://localhost:4200,https://4200-agq4d2oxtpfuy4y47csu5hndam.instabox.tech`),
  so cross-origin API calls from the public URL work. Recreate `api-gateway`
  and `messaging-service` if this value changes (`docker compose --profile apps
  up -d --force-recreate api-gateway messaging-service`).
- Always run `docker builder prune -af` after builds to keep disk usage down.
- If the UI looks stale after deploying, hard-refresh the browser
  (`Ctrl+Shift+R`).

## Documentation

- [`docs/architecture/`](docs/architecture/README.md) — architecture notes (Phases 1–6) and the
  [domain event matrix](docs/architecture/events.md)
- [`docs/adr/`](docs/adr/README.md) — Architecture Decision Records (incl. ADR 0001 refresh-token cookies)
- [`docs/api/`](docs/api/README.md) — API contracts (Phases 2–5)
- [`docs/database/`](docs/database/README.md) — database conventions and migration notes
- [`docs/phase-1-wbs.md`](docs/phase-1-wbs.md) through
  [`docs/phase-6-wbs.md`](docs/phase-6-wbs.md) — work breakdown and verification evidence
