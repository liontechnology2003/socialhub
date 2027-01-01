# Messaging API (Phase 5)

Base path `/api/v1`; every endpoint requires `Authorization: Bearer <JWT>`.
Conversations are addressed by UUID; participants are identified by user UUID.

## Authorization rules

- **Membership**: every conversation read/write requires the caller to be a
  participant. Unknown conversations and conversations the caller does not
  belong to both return `404 CONVERSATION_NOT_FOUND` (existence is not leaked).
- **Blocks**: creating a direct conversation or sending a message while either
  party blocks the other returns `403 CONVERSATION_FORBIDDEN` (no block details).
- **`message_permission`** (recipient's privacy setting) is enforced when
  creating a **new** direct conversation:
  - `EVERYONE` — allowed.
  - `FOLLOWERS` — allowed when the caller follows the recipient or they are
    friends.
  - `NOBODY` — new conversations rejected with `403 CONVERSATION_FORBIDDEN`;
    existing conversations continue to work.
- Direct conversations are unique per unordered user pair (`direct_key`), even
  under concurrent `POST /api/v1/conversations` requests.

## Error codes

Standard error body `{ code, message, traceId, timestamp, details }`:

| HTTP | `code` | When |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Malformed body, self-conversation, blank message, content over `socialhub.messaging.max-message-length` (default 2000), invalid cursor/limit |
| 403 | `CONVERSATION_FORBIDDEN` | Blocked pair or recipient `message_permission` denies a new conversation |
| 404 | `CONVERSATION_NOT_FOUND` | Unknown conversation or caller is not a participant |
| 404 | `MESSAGE_NOT_FOUND` | Mark-read `messageId` does not belong to the conversation |
| 404 | `USER_NOT_FOUND` | Direct conversation target profile does not exist |
| 503 | `PROFILE_SERVICE_UNAVAILABLE` / `SOCIAL_GRAPH_SERVICE_UNAVAILABLE` | Fail-closed when permission or relationship lookup fails |

## REST endpoints

### `GET /api/v1/conversations`

Returns the caller's conversations ordered by `updated_at DESC`. Each summary
contains `{ id, type, title, updatedAt, participantIds, lastMessage, unreadCount }`.
Participants, last message and unread counts are loaded in batch queries.

### `POST /api/v1/conversations`

Body `{ "otherUserId": "<uuid>" }`. Get-or-create for the direct pair; returns
`201` with `{ id, type, title, createdAt, updatedAt, participantIds }`. Calling
it again for the same pair returns the same conversation.

### `GET /api/v1/conversations/{id}`

Returns the conversation detail. `404 CONVERSATION_NOT_FOUND` for
non-participants.

### `GET /api/v1/conversations/{id}/messages`

Legacy offset pagination: `page`, `size` (default `50`), newest-first, response
`{ messages, page, size, totalElements, totalPages }`.

### `GET /api/v1/conversations/{id}/messages/cursor`

Cursor pagination (newest-first) with deterministic ordering by
`(created_at DESC, id DESC)` so equal timestamps never skip or duplicate rows.

- Query params: `before` (opaque cursor from a previous `nextCursor`), `limit`
  (`1`–`100`, default `50`).
- Response: `{ items: MessageResponse[], nextCursor }`; `nextCursor` is `null`
  when there are no older messages. Pass it verbatim as `before` to load the
  next older page.
- Invalid cursors return `400 VALIDATION_ERROR`.

### `POST /api/v1/conversations/{id}/messages`

Body `{ "content": "..." }`. Content is trimmed; blank or longer than the
configured maximum is rejected with `400 VALIDATION_ERROR`. Persists the
message, advances the sender's read watermark, updates conversation
`updatedAt`, enqueues one `MessageSent` outbox event per non-sender participant
(payload excludes the message body) and broadcasts the message to each
participant's `/user/queue/messages`. Returns `201` with the message.

### `PATCH /api/v1/conversations/{id}/messages/{messageId}/read`

Marks the conversation read up to `messageId` (body optional/empty). The read
watermark is the target message's `createdAt`; messages after it stay unread.
Idempotent: marking at or before the current watermark is a no-op (no receipt
broadcast). On advance broadcasts a read receipt (see below) and returns `204`.

### `GET /api/v1/conversations/{id}/messages/since?after=<ISO-8601 instant>`

Returns messages created after `after`, oldest-first (used as the fallback poll
when the WebSocket is disconnected).

## STOMP over WebSocket

Endpoint: `/ws/messages` (SockJS-compatible client; JWT accepted in the
`Authorization` header at handshake or in the STOMP `CONNECT` frame; query token
also supported). Allowed origins are configured with
`socialhub.messaging.allowed-origin-patterns` (`MESSAGING_ALLOWED_ORIGIN_PATTERNS`,
default `http://localhost:4200`). The legacy raw `/ws` endpoint is removed.

### Client → server (`/app`)

| Destination | Payload | Notes |
|---|---|---|
| `/app/chat.sendMessage` | `{ conversationId, content, tempId }` | Persists and broadcasts; ACK on `/user/queue/messages.ack`. |
| `/app/chat.join` | `{ conversationId }` | Membership check only. |
| `/app/chat.leave` | `{ conversationId }` | No-op logging. |
| `/app/chat.typing` | `{ conversationId, isTyping }` | Membership check, then broadcasts typing indicator. |
| `/app/chat.read` | `{ conversationId, messageId? }` | Marks read up to `messageId` (or latest) and broadcasts a receipt. |

### Server → client

| Destination | Payload | Notes |
|---|---|---|
| `/user/queue/messages` | `{ id, conversationId, senderId, content, type, createdAt, status }` | Single delivery path for new messages; every participant receives it once. Clients filter by active conversation. |
| `/user/queue/messages.ack` | `{ tempId, messageId, status }` | `SENT` or `ERROR` for WebSocket sends. |
| `/topic/conversation.{id}.typing` | `{ conversationId, userId, username, isTyping }` | Typing indicators. |
| `/topic/conversation.{id}.read` | `{ conversationId, userId, messageId, readAt }` | Read receipt when a participant's watermark advances. |
| `/topic/conversation.{id}` | — | Authorized for participants but no longer used for new-message broadcast (single-delivery rule). |

### `SUBSCRIBE` authorization

Subscribing to `/topic/conversation.{id}`, `/topic/conversation.{id}.typing` or
`/topic/conversation.{id}.read` requires the connected user to be a participant
of that conversation; otherwise the subscription is rejected with a STOMP error
frame.

Clients subscribe to `/user/queue/messages` and `/user/queue/messages.ack`, but
RabbitMQ's STOMP broker has no `/user` namespace. The server therefore rewrites
those subscriptions to the per-user topics `/topic/user.{userId}.messages` and
`/topic/user.{userId}.messages.ack`, and publishes directly to them. Direct
subscriptions to another user's `/topic/user.{userId}.*` topic are rejected
with a STOMP error frame, as are unknown `/user/**` destinations.

## Frontend behavior

- The thread loads history via `/messages/cursor`, shows "Load earlier" while
  `nextCursor` is non-null, and marks read only up to the newest visible
  message.
- New messages arrive on `/user/queue/messages`; the inbox and active thread
  both update from that one delivery.
- Polling (15 s fallback) only runs while the WebSocket is disconnected; on
  reconnect the inbox and active thread refresh and subscriptions are restored.
- Typing indicators are sent on composer input and cleared after 3 s idle or on
  send; the peer's "typing…" state shows in the thread header and auto-hides.
- Direct threads show "Seen" on the latest own message covered by a peer read
  receipt; stale receipts are ignored.
