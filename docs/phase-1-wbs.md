# Phase 1 — Infrastructure and Foundations: WBS & To-Do

Source: `MindConnect_SRS.md` §15, §17 (Phase 1).

**Exit criteria:** all service skeletons build, and the local infrastructure starts from documented commands.

## 1.0 Repository foundation

- [x] 1.1 Create monorepo root config (`.gitignore`, `.dockerignore`, `.editorconfig`, `.env.example`)
- [x] 1.2 Initialize `backend/`, `frontend/`, `infrastructure/`, `docs/` layout

## 2.0 Backend foundations

- [x] 2.1 Create Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper`) and backend parent POM
- [x] 2.2 Create `platform-common` module (correlation-ID servlet filter + auto-configuration)
- [x] 2.3 Create 10 business service skeletons (Spring Boot, Actuator, JPA, Flyway, AMQP)
- [x] 2.4 Add per-service env-based config, health/readiness probes, structured JSON logging
- [x] 2.5 Add minimal Flyway baseline migration per DB-backed service
- [x] 2.6 Add smoke test per service
- [x] 2.7 Add multi-stage Dockerfile per service

## 3.0 API Gateway

- [x] 3.1 Create `api-gateway` (Spring Cloud Gateway, WebFlux) with actuator health
- [x] 3.2 Configure routes for all service API path prefixes
- [x] 3.3 Configure CORS for Angular dev origin
- [x] 3.4 Add reactive correlation-ID filter + smoke test + Dockerfile

## 4.0 Frontend

- [x] 4.1 Generate Angular 22 workspace (`frontend/socialhub-web`)
- [x] 4.2 Configure dev proxy (`/api`, `/ws`) to API Gateway
- [x] 4.3 Create feature-based app folder structure and MindConnect app shell
- [x] 4.4 Verify production build and unit tests pass

## 5.0 Local infrastructure

- [x] 5.1 Create PostgreSQL init script (10 databases + service-owned roles)
- [x] 5.2 Create `docker-compose.yml` (Postgres, RabbitMQ, MinIO, MinIO bucket init)
- [x] 5.3 Add optional `apps` profile with gateway + all services
- [x] 5.4 Validate compose config (`docker compose config`)

## 6.0 Documentation

- [x] 6.1 Write root `README.md` (architecture, ports, local startup, Docker startup)
- [x] 6.2 Create `docs/` skeleton for architecture, ADRs, API, database
- [x] 6.3 Mark this WBS complete with verification evidence

## 7.0 Verification

- [x] 7.1 `backend` Maven verify passes for all modules
- [x] 7.2 Frontend build and tests pass
- [x] 7.3 Compose validation passes; runtime check if Docker daemon available
- [x] 7.4 Review final diff and report results

## Verification evidence

| Check | Command | Result |
|---|---|---|
| Backend build & tests | `cd backend && .\mvnw.cmd -B -ntp verify` | **BUILD SUCCESS** — 13 modules (parent + `platform-common` + `api-gateway` + 10 services); 16 tests, 0 failures. Java 25.0.2, Maven 3.10.2, Spring Boot 4.2.1, Spring Cloud 2026.0.1. |
| Frontend production build | `cd frontend/socialhub-web && npm run build` | Success — bundle generated in `dist/socialhub-web` (initial total ~208 kB raw / ~58 kB transfer). |
| Frontend unit tests | `npm test -- --watch=false` | Vitest 5.1.2 — 1 file, 2 tests passed. |
| Compose config validation | `docker compose config --quiet` | Passed; `docker compose --profile apps config --services` lists 15 services (4 infra + 11 app). |
| Docker runtime start | `docker compose up -d` | **Not executed** — Docker Desktop daemon was not running in the environment (`npipe:////./pipe/dockerDesktopLinuxEngine` unreachable). Start Docker Desktop, then run `docker compose up -d` and `docker compose ps` to confirm; follow `README.md` Quick start. |

### Notes

- Dependency/image pins: Spring Boot `4.2.1`, Spring Cloud `2026.0.1` (Gateway 5.1.1 starter `spring-cloud-starter-gateway-server-webflux`, route namespace `spring.cloud.gateway.server.webflux.routes`), PostgreSQL `17-alpine`, RabbitMQ `4-management-alpine`.
- MinIO official Docker Hub images are no longer published; Compose uses the community `pgsty/minio` (`RELEASE.2026-08-04T00-00-00Z`) and `pgsty/mc` (`RELEASE.2026-12-26T00-00-00Z`) images, documented in `README.md`.
- Phase 1 migrations are placeholders (`SELECT 1;`) so services start with an empty schema; domain tables arrive in later phases.
