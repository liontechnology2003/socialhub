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

## Phase 2 additions — identity and relationships

### Shared platform (`platform-common`)

- **Error contract**: `ApiException`, `ErrorResponse`,
  `GlobalExceptionHandler` (validation, conflict, not-found, malformed body,
  generic fallback) and `WebExceptionAutoConfiguration`.
- **Security**: `JwtProperties` + `SocialHubSecurityAutoConfiguration` provide a
  stateless OAuth2 resource server (`JwtEncoder`/`JwtDecoder`, Nimbus HS256),
  reject missing/expired/wrong-audience tokens with a JSON `401`, and return
  JSON `403` for insufficient authority. Public paths are configurable per
  service (`socialhub.security.public-paths`); actuator health/info are always
  open. `CurrentUser` exposes the authenticated JWT subject (user UUID) and
  `username` claim to controllers/services.
- **Transactional outbox**: every event-producing service owns an
  `outbox_event` table and writes an event envelope in the same transaction as
  the business change (`OutboxService.enqueue`, propagation `MANDATORY`). A
  scheduled `OutboxPublisher` (enabled with `socialhub.outbox.enabled=true`)
  publishes to the durable topic exchange `socialhub.events` (routing key =
  event type) and retries failed rows up to 5 attempts before marking them
  `FAILED`.

### Service collaboration

```text
Browser SPA ──> API Gateway ──> auth-service (auth_db)
                    │              │ UserRegistered (outbox -> socialhub.events)
                    │              v
                    ├──────> profile-service (profile_db) ── consumes UserRegistered
                    │              ^  (idempotent via processed_event, DLQ on failure)
                    │              │ GET /api/v1/users/{id} (account visibility)
                    └──────> social-graph-service (social_db)
                                   └─ ProfileServiceClient (RestClient, fail closed)
```

- **Auth Service** owns credentials, refresh sessions and roles, issues the
  15-minute JWT access tokens and rotating refresh-token cookies (ADR 0001),
  and rate-limits login/register/refresh per IP and action.
- **Profile Service** owns display profile and privacy settings. Public profile
  responses hide bio/avatar/cover for `PRIVATE` accounts viewed by non-owners.
  Profiles are created asynchronously from `UserRegistered` (idempotent
  consumer with retry → dead-letter queue) and lazily on first profile API use.
- **Social Graph Service** owns friend requests, friendships, follows and
  blocks. Follow requests consult Profile Service visibility (fail closed with
  `503` when unavailable) to decide auto-accept vs. approval. Blocking
  cascades to friendships/follows/pending friend requests and emits outbox
  events.

### Frontend (`frontend/socialhub-web`)

- `core/`: `AuthService` (in-memory access token, session restore via refresh
  cookie, concurrent-refresh de-duplication), `apiInterceptor` (bearer token,
  `X-Correlation-Id`, single retry after transparent refresh on `401`),
  route guards (`authGuard`, `guestGuard`), typed Profile and Social Graph
  clients.
- Feature pages: login/register, profile view (self and `/users/:userId` with
  privacy-aware restricted rendering and relationship actions), profile edit,
  privacy settings, connections management (friend requests, friends, follow
  requests, followers/following, blocks), and an auth-aware home/navigation
  shell.
