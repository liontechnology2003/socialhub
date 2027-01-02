# Phase 5 — Notifications and Messaging: WBS & To-Do

Source: `MindConnect_SRS.md` §5.5 (BR-30–BR-31), §6 FR-07–FR-08, §9.9–9.10, §11.1–11.3, §14.2, §17 (Phase 5).

**Exit criteria:** Users can exchange direct/group messages and receive
idempotent notifications for relevant events through the API and UI.

## 1.0 Notification Service

- [x] 1.1 Flyway schema (`notification`, `outbox_event`, and `processed_event` added in `V2__processed_event.sql`)
- [x] 1.2 Authenticated notification API (`GET /api/v1/notifications`, `GET/PATCH` read state, unread count)
- [x] 1.3 Idempotent RabbitMQ consumer (`NotificationEventConsumer`) bound to `UserRegistered`, `FriendRequestCreated`, `FriendshipEstablished`, `FollowAccepted`, `PostPublished`, `StoryPublished`, `MessageSent`, `PostLiked`, `CommentCreated` with DLQ `notification.events.dlq`
- [x] 1.4 Durable idempotency: consumed event IDs recorded in `processed_event` in the same transaction as notification creation (BR-36, FR-07.5); duplicate deliveries are skipped
- [x] 1.5 Notification types rendered by the Angular notifications page (`WELCOME`, `FRIEND_REQUEST`, `FOLLOW`, `LIKE`, `COMMENT`, `SYSTEM`, `STORY`, `MESSAGE`)
- [x] 1.6 Decision: `UserBlocked` is not bound/handled by notification-service (notifying the blocked user would disclose the block and no notification type exists for it); documented in [`docs/architecture/events.md`](architecture/events.md)
- [x] 1.7 Tests (`NotificationEventConsumerTests`) covering `MessageSent` notification creation, `StoryPublished`, and duplicate delivery idempotency

## 2.0 Messaging Service

- [x] 2.1 Flyway schema (`conversation`, `conversation_participant`, `message`, `outbox_event`) with transactional outbox enabled
- [x] 2.2 REST conversations and message history endpoints (`GET/POST /api/v1/conversations`, `GET/POST/PATCH /api/v1/conversations/{id}/messages`) with participant checks
- [x] 2.3 STOMP over WebSocket delivery at `/ws/messages` (legacy raw `/ws` handler removed): JWT handshake/CONNECT auth, membership-checked `SUBSCRIBE` to conversation topics, single-delivery `/user/queue/messages`, typing and read-receipt topics, configured allowed origins; see [`docs/api/phase-5.md`](api/phase-5.md)
- [x] 2.4 Publish `MessageSent` from `MessageService` in the same transaction as message persistence, one event per non-sender participant (covers DIRECT and GROUP conversations; sender is skipped); payload `{ messageId, conversationId, senderId, recipientId, createdAt }` excludes the message body
- [x] 2.5 Outbox publisher enabled (`socialhub.outbox.enabled=true`, `publisher-enabled=true`) publishing to `socialhub.events` with routing key `MessageSent`
- [x] 2.6 Tests (`MessagingOutboxTests`) verifying one outbox row per recipient for direct and group conversations and that the message body is absent from the event payload
- [x] 2.7 Tests (`NotificationEventConsumerTests`) verifying duplicate `MessageSent` delivery creates a single notification

## 3.0 Frontend

- [x] 3.1 Typed `NotificationService`, `MessagingService`, `MessagingInboxService` and `WebSocketService`
- [x] 3.2 Notification centre page with unread state, mark-as-read, and navigation per notification type (story notifications route to home, where the story strip lives)
- [x] 3.3 Messaging inbox and conversation pages with real-time message updates

## 4.0 Event wiring follow-up

- [x] 4.1 `MessageSent` producer implemented and verified end to end with the existing notification consumer
- [x] 4.2 `MessageSent` payload contract documented in [`docs/architecture/events.md`](architecture/events.md)
- [x] 4.3 Producer → consumer matrix and `UserBlocked` decision documented

## 5.0 Messaging hardening follow-up

- [x] 5.1 Resource errors (`403 CONVERSATION_FORBIDDEN`, `404 CONVERSATION_NOT_FOUND`, `404 MESSAGE_NOT_FOUND`, `400 VALIDATION_ERROR`) and fail-closed dependency errors (`503`)
- [x] 5.2 Block and `message_permission` enforcement on direct conversation creation and message send via internal social-graph/profile endpoints
- [x] 5.3 Direct conversation uniqueness (`direct_key` + partial unique index, race-safe get-or-create)
- [x] 5.4 Per-participant read watermark (`last_read_message_id`/`last_read_at`), idempotent mark-read, read-receipt broadcast
- [x] 5.5 Cursor pagination `GET /api/v1/conversations/{id}/messages/cursor?before=&limit=` with `(created_at, id)` stability, alongside legacy `page`/`size`
- [x] 5.6 Inbox listing batch queries (participants, last message, unread counts) and query indexes; message validation (trim, max 2000)
- [x] 5.7 Angular: cursor "Load earlier", user-queue thread updates, reconnect refresh, slow poll only while disconnected, debounced typing UI, "Seen" receipts in direct threads
- [x] 5.8 Tests: messaging API/authorization/validation/dependency-failure, direct-pair concurrency, STOMP subscription authorization, single broadcast/outbox, cursor stability; Angular service and messages-page specs
- [x] 5.9 Docs: messaging API contract (`docs/api/phase-5.md`), architecture, database and event notes updated
