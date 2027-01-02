# Architecture

Architecture notes and diagrams for MindConnect. The baseline is defined in
`MindConnect_SRS.md` (§8 System architecture and §15 Deployment and operations).
See [`events.md`](events.md) for the domain event producer → consumer matrix
and payload contracts.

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
  requests, followers/following, blocks), post composer and post detail/comments,
  and an auth-aware home/navigation shell.

## Phase 3 additions — media and content

- **Media Service (`media_db`)**: issues short-lived SigV4 presigned MinIO `PUT`
  URLs (`ADR 0002`), validates uploaded bytes (magic bytes + `ImageIO`
  dimensions for JPEG/PNG/GIF + SHA-256 checksum), emits `MediaReady` /
  `MediaRejected` outbox events, and checks `content-service`
  (`/internal/media/{mediaId}/visibility`) before issuing presigned `GET` URLs
  to non-owners.
- **Content Service (`content_db`)**: owns posts, media links, comments,
  reactions, shares and reports. Enforces SRS BR-14–BR-25 via fail-closed HTTP
  calls to `media-service`, `profile-service` and `social-graph-service`
  (`/internal/users/{userId}/relationship-context`), and emits `PostPublished`,
  `PostUpdated`, `PostDeleted`, `PostLiked` and `CommentCreated` outbox events.

## Phase 4 additions — feed and stories

- **Feed Service (`feed_db`)**: consumes `PostPublished`, `PostUpdated`,
  `PostDeleted`, `ProfilePrivacyChanged`, `FriendshipEstablished`,
  `FriendshipRemoved`, `FollowAccepted`, `FollowRemoved` and `UserBlocked`
  idempotently (`processed_event`, DLQ `feed.events.dlq`) to maintain candidate
  `feed_entry` rows and `feed_edge` projections. Post audience edits reconcile
  candidate entries (widen/narrow) and account privacy changes remove stale
  entries. Every `GET /api/v1/feed` query re-authorizes candidates via
  `content-service` before returning them (fail closed `503`).
- **Story Service (`story_db`)**: owns 24-hour expiring image stories (`story`,
  `story_view`), enforces visibility rules on `/api/v1/stories/feed` and view
  recording, and answers `media-service` `/internal/media/{mediaId}/visibility`
  for active story images.

## Phase 5 additions — notifications and messaging

- **Notification Service (`notification_db`)**: owns notifications (`notification`,
  `processed_event`, `outbox_event`). Consumes outbox events from other services
  (`UserRegistered`, `FriendRequestCreated`, `FriendshipEstablished`,
  `FollowAccepted`, `PostPublished`, `StoryPublished`, `MessageSent`,
  `PostLiked`, `CommentCreated`) idempotently via `NotificationEventConsumer`
  using the durable `processed_event` table (DLQ on repeated failure) and
  creates `WELCOME`, `FRIEND_REQUEST`, `FOLLOW`, `LIKE`, `COMMENT`, `STORY`,
  `MESSAGE` and `SYSTEM` notifications. `UserBlocked` is intentionally not
  bound (see [`events.md`](events.md)). Exposes
  `GET/POST/PATCH /api/v1/notifications` with unread counts and mark-as-read.
- **Messaging Service (`messaging_db`)**: owns conversations and messages
  (`conversation`, `conversation_participant`, `message`, `outbox_event`).
  Exposes REST endpoints `GET/POST /api/v1/conversations`,
  `GET/POST/PATCH /api/v1/conversations/{id}/messages` (offset pagination),
  `GET .../messages/cursor` (cursor pagination) and STOMP over WebSocket at
  `/ws/messages` (the legacy raw `/ws` handler was removed). Membership is
  enforced on every read/write (`404 CONVERSATION_NOT_FOUND` for unknown or
  non-participant conversations); blocks and new-conversation
  `message_permission` are enforced synchronously through fail-closed internal
  calls to `social-graph-service` (`/internal/users/{userId}/relationship-context`)
  and `profile-service` (`/internal/users/{userId}/messaging-policy`), returning
  `403 CONVERSATION_FORBIDDEN` on denial. Direct conversations are unique per
  participant pair via a sorted `direct_key` with race-safe get-or-create.
  STOMP `SUBSCRIBE` to conversation topics (`.typing`, `.read`) requires
  membership; new messages are delivered once per participant via
  `/user/queue/messages`, while `/topic/conversation.{id}.read` carries read
  receipts and `/topic/conversation.{id}.typing` carries typing indicators.
  Mark-read advances a per-participant watermark (`last_read_message_id` /
  `last_read_at`) and is idempotent. Sending a message writes one `MessageSent`
  outbox row per non-sender participant in the same transaction (payload
  excludes the message body). Session-based fan-out within a single instance;
  multi-instance deployments require a distributed message broker for
  cross-instance broadcast. See [`docs/api/phase-5.md`](../api/phase-5.md).

## Phase 6 additions — communities (groups)

- **Group Service (`group_db`)**: owns groups, membership and join requests
  (`social_group`, `group_member`, `group_join_request`, `outbox_event`).
  Groups are `PUBLIC` (anyone can view/join) or `PRIVATE` (membership requires
  an approved join request). Roles: `OWNER`, `ADMIN`, `MEMBER`. Only the owner
  can create/update/delete groups and add/remove members directly; admins can
  decide join requests. Exposes `GET/POST/PATCH/DELETE /api/v1/groups`,
  `GET/POST/DELETE /api/v1/groups/{id}/members`, and
  `GET/POST/POST /api/v1/groups/{id}/join-requests`. Publishes
  `GroupMembershipChanged` (`CREATED`, `ADDED`, `APPROVED`, `REMOVED`) through
  the outbox; no consumer is wired in Release 1 (bound to `group.events`).

## Complete service map

```text
Browser SPA (:4200)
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

All business services use RabbitMQ (:5672) via the transactional outbox
pattern (exchange: socialhub.events) and own one PostgreSQL database on the
shared local PostgreSQL instance (:5432).
```
