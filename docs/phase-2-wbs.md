# Phase 2 — Identity and Relationships: WBS & To-Do

Source: `MindConnect_SRS.md` §5.1–5.3, §6 FR-01–FR-03, §9.2–9.4, §10.2, §11.1–11.3, §12, §17 (Phase 2).

**Exit criteria:** a user can register, sign in, manage a profile and create/manage relationships with another user; JWT validation and service authorization are in place.

## 1.0 Shared platform

- [x] 1.1 Standard error response + global exception handler in `platform-common`
- [x] 1.2 JWT properties, decoder/encoder, stateless resource-server security auto-configuration, `CurrentUser` helper
- [x] 1.3 Transactional outbox (entity, service, RabbitMQ publisher, event envelope) in `platform-common`
- [x] 1.4 Shared configuration in every service (`JWT_SECRET`, public paths where needed)

## 2.0 Auth Service

- [x] 2.1 Flyway schema: `auth_user`, `refresh_session`, `password_reset_token`, `role`, `user_role`, `outbox_event`
- [x] 2.2 Register with normalized unique email/username, password policy, BCrypt hashing, default USER role
- [x] 2.3 Login with short-lived JWT access token + rotating refresh token (hashed, HttpOnly cookie)
- [x] 2.4 Refresh rotation, logout revocation, replay rejection
- [x] 2.5 Rate limiting for sensitive auth endpoints
- [x] 2.6 `UserRegistered` outbox event
- [x] 2.7 API/integration tests (registration, duplicates, login, refresh rotation, logout, rate limit)

## 3.0 Profile Service

- [x] 3.1 Flyway schema: `user_profile`, `privacy_settings`, `processed_event`, `outbox_event`
- [x] 3.2 Consume `UserRegistered` idempotently to create default profile/privacy
- [x] 3.3 Profile retrieval with privacy rules (`GET /api/v1/users/{userId}`), self profile/privacy endpoints
- [x] 3.4 Update profile and privacy settings; publish `ProfilePrivacyChanged` via outbox
- [x] 3.5 API/integration tests (privacy concealment, owner edit, listener idempotency)

## 4.0 Social Graph Service

- [x] 4.1 Flyway schema: `friend_request`, `friendship`, `follow_relationship`, `user_block`, `outbox_event`
- [x] 4.2 Friend requests: send, list, accept, reject, cancel, remove friend, list friends (BR-02, 05, 07, 10)
- [x] 4.3 Follow: public auto-accept, private approval, unfollow, pending follow request lists/approve/reject (BR-06, 08, 09, 11)
- [x] 4.4 Block/unblock with cascade removal of friendship/follows/pending requests and block enforcement (BR-12, 13)
- [x] 4.5 Cross-service privacy lookup client with fail-closed behavior
- [x] 4.6 Outbox events: `FriendRequestCreated`, `FriendshipEstablished`, `FriendshipRemoved`, `FollowAccepted`, `FollowRemoved`, `UserBlocked`
- [x] 4.7 API/integration tests (friend lifecycle, duplicates, private follow approval, block cascade, auth)

## 5.0 Gateway & infrastructure

- [x] 5.1 Update gateway routes for new profile/social-graph endpoints
- [x] 5.2 Update Compose env (`JWT_SECRET`, social-graph → profile-service URL) and `.env.example`

## 6.0 Frontend

- [x] 6.1 Core auth service (in-memory access token, session restore via refresh cookie), HTTP interceptors (bearer, correlation ID, refresh-on-401), route guards
- [x] 6.2 Login and register pages with reactive forms and password policy hints
- [x] 6.3 Profile page with privacy-aware rendering and relationship actions
- [x] 6.4 Profile edit and privacy settings pages
- [x] 6.5 Connections page (friend requests, friends, followers/following, follow requests, blocks)
- [x] 6.6 Navigation/layout updates and frontend unit tests/build

## 7.0 Documentation & verification

- [x] 7.1 Update README, API docs, ADR for refresh-token cookie handling
- [x] 7.2 Backend Maven verify passes
- [x] 7.3 Frontend build and tests pass
- [x] 7.4 Compose config validation passes
- [x] 7.5 Record verification evidence and complete this WBS

## Verification evidence

### 7.1 Documentation

- `docs/adr/0001-refresh-token-cookie-and-jwt-access-tokens.md` — refresh-token
  cookie transport, rotation, replay rejection, CSRF posture and rate limiting.
- `docs/adr/README.md` — ADR index and Phase 2 implementation choices.
- `docs/api/phase-2.md` — Phase 2 endpoint contracts, error codes and domain
  events; linked from `docs/api/README.md`.
- `README.md` — Phase 2 capabilities, routes, environment variables and local
  run notes; `docs/architecture/README.md`, `docs/database/README.md` updated
  with Phase 2 architecture and schemas.
- `MindConnect_SRS.md` left untouched.

### 7.2 Backend (`cd backend; .\mvnw.cmd -B -ntp verify`)

`BUILD SUCCESS` across all 13 modules (32 tests, 0 failures/errors):

- `platform-common` (3): correlation filter tests.
- `api-gateway` (3): context loads, correlation filter tests.
- `auth-service` (5): `AuthServiceApplicationTests` (register/login/JWT claims,
  refresh rotation + replay rejection, logout revocation, duplicate/validation
  failures, outbox `UserRegistered` count) and `AuthRateLimiterTest` (limit
  window, disabled limiter).
- `profile-service` (2): `ProfileServiceApplicationTests` (self profile update,
  PRIVATE concealment for anonymous vs. owner, `ProfilePrivacyChanged` emitted
  once per visibility change, unauthorized `401`, invalid privacy update `400`;
  idempotent `UserRegistered` listener with `processed_event` dedupe).
- `social-graph-service` (12): `SocialGraphApiTests` (friend request lifecycle,
  duplicate/self rejections, accept/reject/cancel, public immediate follow,
  private follow request approval/rejection, block cascade + interaction
  `403 USER_BLOCKED`, unblock, unauthenticated `401`, outbox events),
  `ProfileServiceClientTest` (visibility lookup, `404 USER_NOT_FOUND`,
  fail-closed `503 PROFILE_SERVICE_UNAVAILABLE`), `UuidOrderTest` (unsigned
  PostgreSQL-compatible UUID ordering for the friendship pair) and context test.
- Remaining 7 services (1 each): Spring context loads.

Note: tests use H2 (`MODE=PostgreSQL`) with `ddl-auto=create-drop` and Flyway
disabled; PostgreSQL-specific Flyway migrations (including the partial unique
index on `friend_request`) are validated by Compose config and SQL syntax but
not executed against a live PostgreSQL in this environment.

### 7.3 Frontend (`cd frontend/socialhub-web`)

- `npm run build` — `Application bundle generation complete` (production build,
  lazy-loaded feature chunks).
- `npm test -- --watch=false` — 3 test files, 8 tests passed:
  `app.spec.ts` (shell/brand/guest navigation), `auth.service.spec.ts` (login
  session storage, failed restore clears session, concurrent refresh shared),
  `api.interceptor.spec.ts` (bearer + correlation headers, refresh-and-retry
  once on `401`, non-API passthrough).

### 7.4 Compose

- `docker compose config --quiet` — exit code 0 (valid configuration including
  `JWT_SECRET`, `PROFILE_SERVICE_URI` for social-graph-service and routes).

### 7.5 Live end-to-end verification (Docker infrastructure + services)

Run against real PostgreSQL 17, RabbitMQ 4 (management) and MinIO containers
from `docker compose up -d` (all healthy), with `auth-service`,
`profile-service`, `social-graph-service` and `api-gateway` running the built
jars and reached through the gateway on `:8080`; Angular dev server on `:4200`
proxying `/api`.

- **API smoke test — 42 checks passed** across registration validation,
  case-insensitive duplicate email rejection, `UserRegistered` outbox →
  RabbitMQ → profile-service consumer creating profiles (9/9 processed events,
  all outbox rows `PUBLISHED`), JWT authorization (missing/malformed token
  `401`), profile edit, privacy switch to `PRIVATE`, restricted public profile
  view vs. owner full view, private follow `PENDING` → approval → followers/
  following lists, public immediate follow, friend request send/duplicate
  `409`/list/accept, block cascade removing friendship and follows in both
  directions, `403 USER_BLOCKED` enforcement, unblock, refresh-token rotation,
  replay rejection `401` and logout revocation.
- **Browser E2E (real Chrome via browse tool)** on `http://localhost:4200`:
  register form client-side validation, account creation → login banner →
  sign in, authenticated home, profile page, profile edit saved and displayed,
  privacy settings switched to `PRIVATE`/`FOLLOWERS`/hidden activity and
  verified in `profile_db`, connections page with counts, accepting an
  incoming friend request, approving a follow request, blocking from a public
  profile with cascade notice, unblocking from the Blocked tab, guest view of
  a private profile showing the restricted state, and the `authGuard`
  redirecting `/profile` to `/login?returnUrl=%2Fprofile`.
- **Bugs found by the live run and fixed** (both missed by H2-based tests):
  1. `OutboxAutoConfiguration#outboxPublisher` used
     `@ConditionalOnBean({RabbitTemplate, EntityManager})`; the shared
     `EntityManager` bean is not visible to `@ConditionalOnBean` at
     auto-configuration time, so the publisher was never created and outbox
     events stayed `PENDING`. The condition now only checks `RabbitTemplate`
     and the auto-configuration is ordered after
     `HibernateJpaAutoConfiguration`/`RabbitAutoConfiguration`.
  2. `FriendshipService`/`BlockService`/`Friendship` canonicalized the friend
     pair with `UUID.compareTo` (signed comparison), while PostgreSQL orders
     `uuid` values as unsigned bytes; pairs containing a UUID with the high bit
     set violated `ck_friendship_order` on insert. Added `UuidOrder` using
     unsigned comparisons plus unit tests.
- **Still not run:** building/running all 13 backend containers through
  `docker compose --profile apps up -d --build`. The Docker build was started
  but Maven dependency downloads inside the image builds were too slow in this
  environment and were cancelled; container runtime images remain unverified
  while the live application flow above was verified with the same jars and
  Compose infrastructure.
