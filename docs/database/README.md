# Database

Database conventions and migration notes (SRS §9).

- Each business service owns one PostgreSQL database and connects with its own
  role. Local development creates all databases via
  `infrastructure/postgres/init/01-create-databases.sql`.

| Service | Database | Role |
|---|---|---|
| auth-service | `auth_db` | `auth_user` |
| profile-service | `profile_db` | `profile_user` |
| social-graph-service | `social_db` | `social_user` |
| media-service | `media_db` | `media_user` |
| content-service | `content_db` | `content_user` |
| feed-service | `feed_db` | `feed_user` |
| story-service | `story_db` | `story_user` |
| messaging-service | `messaging_db` | `messaging_user` |
| notification-service | `notification_db` | `notification_user` |
| group-service | `group_db` | `group_user` |

- Migrations use Flyway at `src/main/resources/db/migration` per service.
- Phase 1 includes a placeholder `V1__baseline.sql` per service; Phase 2
  replaces the baseline for auth, profile and social graph with their domain
  schemas (Phases 3–6 keep placeholders until their domain tables arrive). Use
  UUID primary keys, `TIMESTAMPTZ`, and database constraints for uniqueness and
  invariants.
- Never create cross-database foreign keys; reference other services by UUID.

## Phase 2 schemas

### `auth_db` (auth-service `V1__baseline.sql`)

- `auth_user` — `id` UUID PK, `email`, `normalized_email` (unique),
  `username`, `normalized_username` (unique), `password_hash` (BCrypt),
  `status` (`ACTIVE`/`INACTIVE`/`SUSPENDED`/`DELETED`), timestamps.
- `refresh_session` — `id` UUID PK, `user_id` FK → `auth_user`, `token_hash`
  (unique SHA-256 hex), `expires_at`, `revoked_at`, `created_at`.
- `password_reset_token` — reserved for the password-reset workflow (FR-01.7).
- `role` seeded with fixed UUIDs for `USER`, `MODERATOR`, `ADMIN`;
  `user_role` composite PK (`user_id`, `role_id`).
- `outbox_event` — transactional outbox rows (`event_id` unique, envelope text,
  `status`, `attempts`, `published_at`) with a pending index.

### `profile_db` (profile-service `V1__baseline.sql`)

- `user_profile` — `user_id` UUID PK, `display_name` (≤100), `bio` (≤500),
  `avatar_media_id`, `cover_media_id`, `created_at`, `updated_at`.
- `privacy_settings` — `user_id` PK/FK → `user_profile` (cascade),
  `account_visibility` (`PUBLIC`/`PRIVATE`), `message_permission`
  (`EVERYONE`/`FOLLOWERS`/`NOBODY`), `show_activity`, `updated_at`, with check
  constraints for enum values.
- `processed_event` — `event_id` PK, `processed_at` (idempotent consumer
  bookkeeping).
- `outbox_event` — same structure as auth service.

### `social_db` (social-graph-service `V1__baseline.sql`)

- `friend_request` — `id` UUID PK, `sender_id`, `recipient_id`, `status`
  (`PENDING`/`ACCEPTED`/`REJECTED`/`CANCELLED`), `created_at`, `responded_at`;
  partial unique index `uq_friend_request_pending_pair` on
  `(LEAST(sender_id, recipient_id), GREATEST(sender_id, recipient_id)) WHERE
  status = 'PENDING'`; sender/recipient lookup indexes.
- `friendship` — `id` UUID PK, ordered pair `user_low_id < user_high_id`
  (check constraint), unique pair, `created_at`.
- `follow_relationship` — `id` UUID PK, `follower_id`, `followee_id`,
  `status` (`PENDING`/`ACTIVE`), timestamps, unique `(follower_id, followee_id)`
  and check against self-follow.
- `user_block` — composite PK (`blocker_id`, `blocked_id`), `created_at`,
  check against self-block, index on `blocked_id`.
- `outbox_event` — same structure as auth service.
