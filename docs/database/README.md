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
- Phase 1 includes a placeholder `V1__baseline.sql` per service; Phases 2–6
  replace the baselines for all services. Use UUID primary keys, `TIMESTAMPTZ`,
  and database constraints for uniqueness and invariants.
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

## Phase 3 schemas

### `media_db` (media-service `V1__baseline.sql`)

- `media_asset` — `id` UUID PK, `owner_id`, `object_key` (unique), `mime_type`,
  `size_bytes` (>0), `width`/`height` (>0 pair), `checksum` (SHA-256), `status`
  (`PENDING`/`READY`/`REJECTED`), timestamps.
- `media_upload` — `id` UUID PK, `media_id` FK → `media_asset`, `upload_expires_at`,
  `completed_at`, `status` (`INITIATED`/`COMPLETED`/`REJECTED`/`EXPIRED`),
  `declared_mime_type`, `declared_size_bytes`.
- `outbox_event` — transactional outbox table.

### `content_db` (content-service `V1__baseline.sql`)

- `post` — `id` UUID PK, `author_id`, `group_id` NULL, `body` (≤2000), `audience`
  (`PUBLIC`/`FRIENDS`/`FOLLOWERS`/`ONLY_ME`), `status` (`PUBLISHED`/`HIDDEN`/`REMOVED`),
  `comments_enabled`, timestamps, index `(author_id, created_at DESC, id DESC)`.
- `post_media` — `id` UUID PK, `post_id` FK → `post`, `media_id`, `position`,
  unique `(post_id, position)` and `(post_id, media_id)`.
- `comment` — `id` UUID PK, `post_id` FK → `post`, `author_id`,
  `parent_comment_id` self-FK, `body` (≤1000, non-blank), `status` (`ACTIVE`/`DELETED`),
  timestamps.
- `reaction` — `id` UUID PK, `post_id` FK → `post`, `user_id`, `reaction_type`
  (`LIKE`/`LOVE`/`HAHA`/`WOW`/`SAD`/`ANGRY`), unique `(post_id, user_id)`.
- `post_share` — `id` UUID PK, `original_post_id` FK → `post`, `user_id`,
  `message` (≤500), `created_at`.
- `content_report` — `id` UUID PK, `reporter_id`, `resource_type` (`POST`/`COMMENT`),
  `resource_id`, `reason`, `status` (`OPEN`/`REVIEWING`/`RESOLVED`/`DISMISSED`),
  `created_at`.
- `outbox_event` — transactional outbox table.

## Phase 4 schemas

### `feed_db` (feed-service `V1__baseline.sql`)

- `feed_entry` — `id` UUID PK, `owner_user_id`, `post_id`, `author_id`,
  `post_created_at`, `inserted_at`, unique `(owner_user_id, post_id)`, index
  `(owner_user_id, post_created_at DESC, id DESC)`.
- `feed_edge` — local `FRIEND`/`FOLLOW` projection updated from Social Graph events.
- `feed_checkpoint` — `owner_user_id` PK, `last_processed_event_at`, `updated_at`.
- `processed_event` — `event_id` PK, `processed_at`.

### `story_db` (story-service `V1__baseline.sql`)

- `story` — `id` UUID PK, `owner_id`, `media_id`, `caption` (≤500),
  `audience`, `status` (`ACTIVE`/`DELETED`), `created_at`, `expires_at`
  (`expires_at > created_at`).
- `story_view` — `id` UUID PK, `story_id` FK → `story`, `viewer_id`, `viewed_at`,
  unique `(story_id, viewer_id)`.
- `outbox_event` — transactional outbox table.

## Phase 5 schemas

### `notification_db` (notification-service `V1__baseline.sql`)

- `notification` — `id` UUID PK, `user_id`, `type` (`SYSTEM`/`FRIEND_REQUEST`/
  `FOLLOW`/`LIKE`/`COMMENT`/`MENTION`/`STORY`/`MESSAGE`/`WELCOME`), `title`,
  `content`, `related_entity_type`, `related_entity_id`, `read` (boolean),
  `created_at`, `read_at`; index on `(user_id, created_at DESC)` and partial
  index for unread notifications.
- `processed_event` — `event_id` PK, `processed_at` (durable consumer
  idempotency, added in `V2__processed_event.sql`).
- `outbox_event` — transactional outbox table.

### `messaging_db` (messaging-service `V1__baseline.sql` + `V2` + `V3`)

- `conversation` — `id` UUID PK, `type` (`DIRECT`/`GROUP`), `title`, `created_at`,
  `updated_at`, `direct_key` (sorted `min(uuid):max(uuid)` pair, added in
  `V2__direct_conversation_key.sql`; partial unique index
  `uq_conversation_direct_key` where not null; V2 backfills existing direct
  pairs and leaves legacy duplicates unkeyed); index
  `(updated_at DESC)` added in `V3`.
- `conversation_participant` — composite PK (`conversation_id`, `user_id`),
  `joined_at`, `last_read_at`, `last_read_message_id` (added in
  `V3__read_watermark_and_indexes.sql`); index on `user_id`.
- `message` — `id` UUID PK, `conversation_id` FK → `conversation`, `sender_id`,
  `content` (≤2000, trimmed), `message_type` (`TEXT`/`SYSTEM`), `created_at`,
  `edited_at`; index `(conversation_id, created_at DESC, id DESC)` (V3, stable
  cursor ordering).
- `outbox_event` — transactional outbox table.

Migrations are PostgreSQL-targeted; integration tests use H2 with
`ddl-auto=create-drop` and do not run Flyway.

## Phase 6 schemas

### `group_db` (group-service `V1__baseline.sql`)

- `social_group` — `id` UUID PK, `name` (≤100), `description` (≤500),
  `visibility` (`PUBLIC`/`PRIVATE`), `owner_id`, `created_at`, `updated_at`.
- `group_member` — composite PK (`group_id`, `user_id`), `role`
  (`OWNER`/`ADMIN`/`MEMBER`), `joined_at`; index on `user_id`.
- `group_join_request` — `id` UUID PK, `group_id` FK → `social_group`, `user_id`,
  `status` (`PENDING`/`APPROVED`/`REJECTED`), `created_at`, `updated_at`;
  unique `(group_id, user_id)`; indexes on `group_id` and `user_id`.
- `outbox_event` — transactional outbox table.
