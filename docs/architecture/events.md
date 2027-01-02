# Domain Events — Producer → Consumer Matrix

Source: `MindConnect_SRS.md` §11.1–11.3. Every outbox event is published to the
durable topic exchange `socialhub.events` with routing key = `eventType` and
the common envelope `{ eventId, eventType, schemaVersion, producer, aggregateId,
occurredAt, correlationId, payload }`. Publishing is at-least-once; consumers
deduplicate on `eventId` using a durable `processed_event` table in the same
transaction as their side effects (profile, feed, notification). Failed
consumer deliveries are retried and then dead-lettered to
`socialhub.events.dlx` using the queue name as the dead-letter routing key.

## Consumer bindings

| Queue | Service | Bound routing keys | Dead-letter queue | Idempotency store |
|---|---|---|---|---|
| `profile.user-registered` | profile-service | `UserRegistered` | `profile.user-registered.dlq` | `profile_db.processed_event` |
| `feed.events` | feed-service | `PostPublished`, `PostUpdated`, `PostDeleted`, `ProfilePrivacyChanged`, `FriendshipEstablished`, `FriendshipRemoved`, `FollowAccepted`, `FollowRemoved`, `UserBlocked` | `feed.events.dlq` | `feed_db.processed_event` |
| `notification.events` | notification-service | `UserRegistered`, `FriendRequestCreated`, `FriendshipEstablished`, `FollowAccepted`, `PostPublished`, `StoryPublished`, `MessageSent`, `PostLiked`, `CommentCreated` | `notification.events.dlq` | `notification_db.processed_event` |
| `group.events` | (no consumer in Release 1) | `GroupMembershipChanged` | `group.events.dlq` | — |

## Producer → consumer matrix

| SRS §11.1 event | Producer | Published? | Consumed by | Decision / notes |
|---|---|---|---|---|
| `UserRegistered` | auth-service | Yes | profile-service (create default profile/privacy), notification-service (`WELCOME`) | — |
| `UserDeactivated` | auth-service | No | — | Account deactivation is out of Release 1 scope; no producer endpoint exists. Documented as intentionally unconsumed. |
| `ProfilePrivacyChanged` | profile-service | Yes | feed-service | Feed reconciles candidate entries when an account switches visibility; social-graph-service evaluates privacy at read/request time (fail closed) and notification-service does not notify privacy changes. |
| `FriendRequestCreated` | social-graph-service | Yes | notification-service (`FRIEND_REQUEST`) | — |
| `FriendshipEstablished` | social-graph-service | Yes | feed-service, notification-service (`SYSTEM`) | — |
| `FriendshipRemoved` | social-graph-service | Yes | feed-service | Messaging checks conversation membership and `message_permission` for new conversations synchronously via internal clients; no event consumer needed. |
| `FollowAccepted` | social-graph-service | Yes | feed-service, notification-service (`FOLLOW`) | — |
| `FollowRemoved` | social-graph-service | Yes | feed-service | — |
| `UserBlocked` | social-graph-service | Yes | feed-service | Deliberately **not** bound by notification-service: notifying the blocked user would reveal the block, and no notification type exists for it. Messaging enforces blocks synchronously on conversation creation and message send via `social-graph-service` `/internal/users/{userId}/relationship-context` (fail closed `503`, denial `403 CONVERSATION_FORBIDDEN`). |
| `MediaReady` | media-service | Yes | — | Intentionally unconsumed: content/story services validate media ownership and `READY` status synchronously through internal HTTP calls. Consumers can be added later with idempotency. |
| `MediaRejected` | media-service | Yes | — | Intentionally unconsumed: the uploader receives the rejection synchronously from `POST /api/v1/media/uploads/{id}/complete`. |
| `PostPublished` | content-service | Yes | feed-service, notification-service (`SYSTEM`) | — |
| `PostUpdated` | content-service | Yes | feed-service | Feed reconciles audience changes: narrowing removes ineligible candidate entries, widening adds newly eligible ones. |
| `PostDeleted` | content-service | Yes | feed-service | — |
| `PostLiked` | content-service | Yes | notification-service (`LIKE`) | — |
| `CommentCreated` | content-service | Yes | notification-service (`COMMENT`) | — |
| `StoryPublished` | story-service | Yes | notification-service (`STORY`) | — |
| `StoryExpired` | story-service | No | — | Expiry is enforced at read time (`expiresAt > now` on story feed/viewers); no background expiry job exists in Release 1. |
| `MessageSent` | messaging-service | Yes | notification-service (`MESSAGE`) | One event per non-sender participant; message content is never included in the payload. Conversation creation/send also consult `profile-service` `/internal/users/{userId}/messaging-policy` for `message_permission` on new direct conversations (fail closed `503`). |
| `GroupMembershipChanged` | group-service | Yes | — | Published and bound to `group.events` for future consumers, but no consumer in Release 1 (groups are not yet integrated with feed or notifications). Documented as published-but-unconsumed. |

## Event payload contracts

Only fields consumed by a service are required; timestamps are ISO-8601
instants. Private message bodies are intentionally excluded from
`MessageSent`.

| Event | Payload |
|---|---|
| `UserRegistered` | `{ userId, email, username, registeredAt }` |
| `ProfilePrivacyChanged` | `{ userId, accountVisibility, changedAt }` |
| `FriendRequestCreated` | `{ requestId, senderId, recipientId, createdAt }` |
| `FriendshipEstablished` | `{ friendshipId, userLowId, userHighId, createdAt }` |
| `FriendshipRemoved` | `{ friendshipId, userLowId, userHighId, removedAt, reason? }` |
| `FollowAccepted` | `{ relationshipId, followerId, followeeId, acceptedAt }` |
| `FollowRemoved` | `{ relationshipId, followerId, followeeId, removedAt, reason? }` |
| `UserBlocked` | `{ blockerId, blockedId, blockedAt }` |
| `MediaReady` | `{ mediaId, ownerId, mimeType, sizeBytes, width, height }` |
| `MediaRejected` | `{ mediaId, ownerId, reason }` |
| `PostPublished` | `{ postId, authorId, audience, mediaIds, createdAt }` |
| `PostUpdated` | `{ postId, authorId, audience, updatedAt }` |
| `PostDeleted` | `{ postId, authorId }` |
| `PostLiked` | `{ postId, userId, reactionType, postAuthorId }` |
| `CommentCreated` | `{ commentId, postId, authorId, parentCommentId, createdAt, postAuthorId }` |
| `StoryPublished` | `{ storyId, ownerId, audience, expiresAt }` |
| `MessageSent` | `{ messageId, conversationId, senderId, recipientId, createdAt }` |
| `GroupMembershipChanged` | `{ groupId, userId, role, action }` — `role` is `OWNER`/`ADMIN`/`MEMBER`; `action` is `CREATED` (owner on group creation), `ADDED`, `APPROVED`, or `REMOVED` (member removal or group deletion). |

## Feed projection behaviour for the added events

- `PostUpdated`: recomputes eligible candidate owners from the author's
  current feed edges and the new audience (`PUBLIC` = all edges, `FRIENDS` =
  friendship edges, `FOLLOWERS` = follow edges, `ONLY_ME` = author only).
  Entries for ineligible owners are deleted, missing eligible entries are
  inserted, and checkpoints advance for newly added owners. Duplicate
  deliveries are ignored via `processed_event`.
- `ProfilePrivacyChanged`: when an account becomes `PRIVATE`, candidate entries
  authored by that account whose owner has no remaining edge to the author are
  removed. Entries backed by a friendship/follow edge are retained because
  read-time authorization in content-service remains authoritative. A switch to
  `PUBLIC` requires no backfill: existing edges already generate candidates
  for future posts and read-time checks allow current content.
