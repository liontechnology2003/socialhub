# Phase 2 API Contracts — Identity and Relationships

Base path: `/api/v1` through the API Gateway (`http://localhost:8080` in local
development). JSON request/response bodies. UUIDs are canonical strings.

## Conventions

- **Authentication:** `Authorization: Bearer <accessToken>` (JWT HS256, default
  15-minute TTL). Missing/invalid/expired tokens on protected endpoints return
  `401` with `{ "code": "UNAUTHORIZED", ... }`.
- **Refresh cookie:** `refresh_token` — `HttpOnly`, `SameSite=Lax`,
  `Path=/api/v1/auth`, 30-day max-age, SHA-256 hash stored server-side, rotated
  on every refresh. See ADR 0001.
- **Error envelope** (shared by all services, SRS §10.4):

  ```json
  {
    "code": "VALIDATION_ERROR",
    "message": "Request validation failed.",
    "traceId": "0f7f7f6e-5b1f-4f5e-9a4a-2f0f6a8c9d10",
    "timestamp": "2026-12-30T12:00:00Z",
    "details": ["email: must be a valid email address"]
  }
  ```

  `traceId` carries the request correlation ID (from `X-Correlation-Id`).
  Validation failures list one `"field: message"` string per violation in
  `details`; other errors return an empty list.

- **Correlation:** clients may send `X-Correlation-Id` (or the gateway generates
  one); it is propagated in logs and echoed as `traceId` in error responses.

## Common error codes

| HTTP | `code` | Meaning |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Bean validation failed; `details` maps fields to messages |
| 400 | `INVALID_REQUEST` | Malformed or incomplete request payload |
| 400 | `SELF_ACTION_NOT_ALLOWED` | User attempted a relationship action with themselves |
| 401 | `UNAUTHORIZED` | Missing/invalid/expired access token |
| 401 | `INVALID_CREDENTIALS` | Wrong email/username or password on login |
| 401 | `INVALID_REFRESH_TOKEN` | Missing, unknown or revoked refresh token |
| 401 | `REFRESH_TOKEN_EXPIRED` | Refresh token exists but has expired |
| 403 | `FORBIDDEN` | Authenticated user is not allowed to perform this action |
| 403 | `ACCOUNT_INACTIVE` | Account status is not `ACTIVE` |
| 403 | `USER_BLOCKED` | A block exists between the two users |
| 404 | `PROFILE_NOT_FOUND` / `USER_NOT_FOUND` | Requested profile/user does not exist |
| 404 | `FRIEND_REQUEST_NOT_FOUND` / `FOLLOW_REQUEST_NOT_FOUND` / `FRIENDSHIP_NOT_FOUND` | Relationship target does not exist |
| 409 | `EMAIL_TAKEN` / `USERNAME_TAKEN` / `ACCOUNT_ALREADY_EXISTS` | Registration uniqueness conflict (normalized, case-insensitive) |
| 409 | `ALREADY_FRIENDS` / `FRIEND_REQUEST_ALREADY_PENDING` / `FRIEND_REQUEST_NOT_PENDING` | Friend-request state conflict |
| 409 | `FOLLOW_REQUEST_NOT_PENDING` | Follow request was already handled |
| 429 | `RATE_LIMIT_EXCEEDED` | Auth rate limit exceeded |
| 503 | `PROFILE_SERVICE_UNAVAILABLE` | Social graph could not verify target visibility (fail closed) |

## Auth Service (`/api/v1/auth`, public)

Password policy: 12–72 characters, at least one lowercase letter, one uppercase
letter, one digit and one symbol (`[^A-Za-z0-9]`). Username: 3–30 characters from
`[A-Za-z0-9._]`. Email max 320 characters. Emails and usernames are compared
case-insensitively after normalization. Sensitive endpoints are rate-limited
(default 20 requests / 60 s per IP and action).

| Method | Path | Body | Success | Notes |
|---|---|---|---|---|
| POST | `/register` | `{ email, username, password }` | `201` `UserSummary` | Creates account + `USER` role, emits `UserRegistered` via outbox |
| POST | `/login` | `{ identifier, password }` | `200` `AuthResponse` + `Set-Cookie: refresh_token` | `identifier` is email or username |
| POST | `/refresh` | — (cookie) | `200` `AuthResponse` + rotated cookie | Old refresh token is revoked; replay → `401` |
| POST | `/logout` | — (cookie) | `204` + cleared cookie | Revokes the refresh session |

`UserSummary`: `{ "id", "email", "username", "status", "createdAt" }`.

`AuthResponse`: `{ "accessToken", "tokenType": "Bearer", "expiresIn": 900, "user": UserSummary }`.

Access token claims: `sub` (user UUID), `username`, `roles` (e.g. `["USER"]`),
`iss=socialhub-auth`, `aud=socialhub-api`, `iat`, `exp`, `jti`.

## Profile Service

| Method | Path | Auth | Body | Success |
|---|---|---|---|---|
| GET | `/api/v1/me/profile` | Bearer | — | `200` `MyProfile` |
| PATCH | `/api/v1/me/profile` | Bearer | `{ displayName?, bio?, avatarMediaId?, coverMediaId? }` | `200` `MyProfile` |
| GET | `/api/v1/me/privacy` | Bearer | — | `200` `PrivacySettings` |
| PATCH | `/api/v1/me/privacy` | Bearer | `{ accountVisibility?, messagePermission?, showActivity? }` | `200` `PrivacySettings` |
| GET | `/api/v1/users/{userId}` | optional Bearer | — | `200` `PublicProfile` |

- `MyProfile`: `{ userId, displayName, bio, avatarMediaId, coverMediaId, accountVisibility, messagePermission, showActivity, createdAt, updatedAt }`.
- `PrivacySettings`: `{ accountVisibility, messagePermission, showActivity, updatedAt }`.
  - `accountVisibility`: `PUBLIC` | `PRIVATE` (default `PUBLIC`).
  - `messagePermission`: `EVERYONE` | `FOLLOWERS` | `NOBODY` (default `EVERYONE`).
  - `showActivity`: boolean (default `true`).
- `PublicProfile`: `{ userId, displayName, bio, avatarMediaId, coverMediaId, accountVisibility, restricted }`.
  - For a `PUBLIC` account (or the owner), `restricted=false` and all fields are
    returned.
  - For a `PRIVATE` account viewed by anyone else, `restricted=true`; `bio`,
    `avatarMediaId` and `coverMediaId` are `null` (only `userId`, `displayName`,
    `accountVisibility` and `restricted` are exposed).
  - Unknown user → `404 PROFILE_NOT_FOUND`.
- Profile updates use partial semantics: omitted/null fields are unchanged.
  `PATCH /me/privacy` with no fields → `400 INVALID_REQUEST`.
- Changing `accountVisibility` emits `ProfilePrivacyChanged` (outbox).
- Profiles are created automatically from `UserRegistered` (idempotent
  consumer with `processed_event` dedupe and retry → DLQ
  `profile.user-registered.dlq`); if a profile endpoint is called before the
  event arrives, the profile is lazily created from JWT claims.

## Social Graph Service

All endpoints require a valid Bearer token. Lists are returned as
`{ "items": [ ... ] }`.

### Friend requests and friendships

| Method | Path | Body | Success |
|---|---|---|---|
| POST | `/api/v1/users/{userId}/friend-requests` | — | `201` `FriendRequest` |
| GET | `/api/v1/me/friend-requests?direction=incoming\|outgoing\|all&status=PENDING\|ACCEPTED\|REJECTED\|CANCELLED` | — | `200` `{ items: FriendRequest[] }` |
| POST | `/api/v1/friend-requests/{requestId}/accept` | — | `200` `Friendship` (from caller's perspective) |
| POST | `/api/v1/friend-requests/{requestId}/reject` | — | `204` |
| DELETE | `/api/v1/friend-requests/{requestId}` | — | `204` (sender cancels) |
| GET | `/api/v1/me/friends` | — | `200` `{ items: Friendship[] }` (`{ id, userId, createdAt }`) |
| DELETE | `/api/v1/me/friends/{userId}` | — | `204` |

- `FriendRequest`: `{ id, senderId, recipientId, status, createdAt, respondedAt }`.
- One pending request per unordered pair (enforced by a partial unique index);
  duplicates in either direction → `409 FRIEND_REQUEST_ALREADY_PENDING`.
- Only the recipient can accept/reject; only the sender can cancel (`403`).
- Accepting creates the unordered friendship and emits `FriendshipEstablished`;
  if the users were already friends the existing friendship is returned.
- Sending/accepting when a block exists → `403 USER_BLOCKED`.

### Following

| Method | Path | Body | Success |
|---|---|---|---|
| PUT | `/api/v1/users/{userId}/follow` | — | `200` `FollowRelationship` (`ACTIVE` or `PENDING`) |
| DELETE | `/api/v1/users/{userId}/follow` | — | `204` |
| GET | `/api/v1/me/follow-requests` | — | `200` `{ items: [{ id, followerId, createdAt }] }` (incoming pending) |
| POST | `/api/v1/me/follow-requests/{relationshipId}/accept` | — | `200` `FollowRelationship` (`ACTIVE`) |
| POST | `/api/v1/me/follow-requests/{relationshipId}/reject` | — | `204` |
| GET | `/api/v1/me/followers` | — | `200` `{ items: [{ userId, since }] }` (active only) |
| GET | `/api/v1/me/following` | — | `200` `{ items: [{ userId, since }] }` (active only) |

- `FollowRelationship`: `{ id, followerId, followeeId, status, createdAt, updatedAt }`.
- Target visibility is read from Profile Service at follow time: `PUBLIC` →
  `ACTIVE` immediately (+ `FollowAccepted` event); `PRIVATE` → `PENDING`
  (approved by the followee via the follow-request endpoints).
- Unknown target → `404 USER_NOT_FOUND`; profile lookup failure → `503
  PROFILE_SERVICE_UNAVAILABLE`.
- Repeating `PUT /follow` is idempotent and returns the existing relationship.
- Unfollowing a pending request also removes it; unfollowing an active follow
  emits `FollowRemoved`.

### Blocking

| Method | Path | Body | Success |
|---|---|---|---|
| PUT | `/api/v1/users/{userId}/block` | — | `204` |
| DELETE | `/api/v1/users/{userId}/block` | — | `204` |
| GET | `/api/v1/me/blocks` | — | `200` `{ items: [{ userId, since }] }` |

- Blocking is idempotent and atomically removes any friendship, follow
  relationships in both directions, and pending friend requests between the
  two users; emits `UserBlocked` plus `FriendshipRemoved`/`FollowRemoved` for
  removed relationships.
- While a block exists in either direction, friend-request and follow actions
  between the pair return `403 USER_BLOCKED`.

## Domain events (RabbitMQ)

Published through the transactional `outbox_event` table to the durable topic
exchange `socialhub.events` with routing key = `eventType`, envelope
`{ eventId, eventType, schemaVersion, producer, aggregateId, occurredAt, correlationId, payload }`.
Failed publishes are retried up to 5 attempts before being marked `FAILED`.

| Event | Producer | Payload |
|---|---|---|
| `UserRegistered` | auth-service | `{ userId, email, username, registeredAt }` |
| `ProfilePrivacyChanged` | profile-service | `{ userId, accountVisibility, changedAt }` |
| `FriendRequestCreated` | social-graph-service | `{ requestId, senderId, recipientId, createdAt }` |
| `FriendshipEstablished` | social-graph-service | `{ friendshipId, userLowId, userHighId, createdAt }` |
| `FriendshipRemoved` | social-graph-service | `{ friendshipId, userLowId, userHighId, removedAt, reason? }` |
| `FollowAccepted` | social-graph-service | `{ relationshipId, followerId, followeeId, acceptedAt }` |
| `FollowRemoved` | social-graph-service | `{ relationshipId, followerId, followeeId, removedAt, reason? }` |
| `UserBlocked` | social-graph-service | `{ blockerId, blockedId, blockedAt }` |

Current consumer: `profile.user-registered` (bound to `socialhub.events` with
key `UserRegistered`; DLQ `profile.user-registered.dlq` on
`socialhub.events.dlx`).
