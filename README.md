# SocialHub

SocialHub is a hybrid social networking web application (Instagram-style following,
posts and stories plus Facebook-style friendships, groups and messaging). This
repository is the Phase 1 foundation: an Angular 22 SPA, a Spring Boot 4.2 /
Spring Cloud 2026 microservices backend, and Docker Compose infrastructure.

- Requirements and design: [`SocialHub_SRS.md`](SocialHub_SRS.md)
- Phase 1 work breakdown: [`docs/phase-1-wbs.md`](docs/phase-1-wbs.md)

## Architecture (Phase 1)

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
        +--> messaging-service (:8088) ───── messaging_db (+ WebSocket /ws)
        +--> notification-service (:8089) ── notification_db
        +--> group-service (:8090) ───────── group_db

All business services use RabbitMQ (:5672, management :15672) and own one
PostgreSQL database on the shared local PostgreSQL instance (:5432).
```

Each backend service is an independently deployable Spring Boot application
with Actuator health probes (`/actuator/health`, `/actuator/health/liveness`,
`/actuator/health/readiness`), structured JSON (ECS) console logs and a
`X-Correlation-Id` filter. Flyway migrations are enabled; Phase 1 ships
placeholder `V1__baseline.sql` migrations until domain tables arrive in later
phases.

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
├── docs/                    architecture, ADRs, API and database docs, Phase 1 WBS
├── tests/                   integration and end-to-end test placeholders
├── docker-compose.yml
├── .env.example
└── SocialHub_SRS.md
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
`DB_USERNAME`, `DB_PASSWORD`, `RABBITMQ_*`) or `SPRING_*` properties.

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

## Gateway routes (Phase 1)

| Path prefix | Target service |
|---|---|
| `/api/v1/auth/**` | auth-service |
| `/api/v1/me/profile`, `/api/v1/me/privacy`, `/api/v1/users/{userId}` | profile-service |
| `/api/v1/users/{userId}/friend-requests`, `/follow`, `/block`, `/api/v1/friend-requests/**`, `/api/v1/me/friend-requests` | social-graph-service |
| `/api/v1/media/**` | media-service |
| `/api/v1/posts/**`, `/api/v1/comments/**` | content-service |
| `/api/v1/feed/**` | feed-service |
| `/api/v1/stories/**` | story-service |
| `/api/v1/conversations/**`, `/ws/**` | messaging-service |
| `/api/v1/notifications/**` | notification-service |
| `/api/v1/groups/**` | group-service |

Upstream URIs are overridable with `*_SERVICE_URI` environment variables (see
`.env.example`). Business endpoints are implemented in later phases; until then
the gateway forwards and downstream services return 404.

## Configuration and environment variables

- `.env.example` documents optional Compose overrides (ports, credentials,
  CORS origin, gateway upstream URIs). Copy it to `.env` if you need changes.
- Backend services read `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`,
  `RABBITMQ_HOST`, `RABBITMQ_PORT`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`.
- API Gateway reads `CORS_ALLOWED_ORIGINS` and the `*_SERVICE_URI` variables.

## Documentation

- [`docs/architecture/`](docs/architecture/README.md) — architecture notes
- [`docs/adr/`](docs/adr/README.md) — Architecture Decision Records
- [`docs/api/`](docs/api/README.md) — API contracts (Phase 2+)
- [`docs/database/`](docs/database/README.md) — database conventions and migrations
