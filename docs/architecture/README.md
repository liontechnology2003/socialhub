# Architecture

Architecture notes and diagrams for SocialHub. The baseline is defined in
`SocialHub_SRS.md` (§8 System architecture and §15 Deployment and operations).

## Phase 1 foundations

- Maven multi-module backend under `backend/`:
  - `platform-common`: shared servlet correlation-ID filter and auto-configuration.
  - `api-gateway`: Spring Cloud Gateway (WebFlux), CORS, routing, correlation-ID filter.
  - 10 business services: WebMVC, JPA, Flyway, RabbitMQ, Actuator, ECS JSON logs.
- Angular 22 SPA under `frontend/socialhub-web/` with dev proxy to the gateway.
- Docker Compose infrastructure (PostgreSQL 17, RabbitMQ 4, MinIO-compatible
  `pgsty/minio`) plus an optional `apps` profile for the full backend stack.
- Service boundaries and ownership rules follow SRS §8.4: one database per
  service, no cross-service database access, UUID references across services.
