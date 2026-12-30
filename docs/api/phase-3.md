# Phase 3 API Contracts — Media and Content

Base path: `/api/v1` through the API Gateway (`http://localhost:8080`). All Phase 3 endpoints require `Authorization: Bearer <accessToken>`. Error responses use `{ code, message, traceId, timestamp, details }`.

## Media Service (`/api/v1/media`)

- `POST /api/v1/media/uploads` — Request `{ "contentType": "image/jpeg|image/png|image/gif", "sizeBytes": 12345 }`.
  - Validates supported MIME type (`415 UNSUPPORTED_MEDIA_TYPE`) and max size (`413 MEDIA_TOO_LARGE`, default 5 MB).
  - Returns `201 Created`: `{ uploadId, mediaId, uploadUrl, method: "PUT", headers: { "Content-Type": ... }, expiresAt }`.
- `POST /api/v1/media/uploads/{uploadId}/complete` — Owner-only (`403 UPLOAD_NOT_OWNED`).
  - Downloads object from MinIO (`409 UPLOAD_NOT_RECEIVED` if missing, `409 UPLOAD_EXPIRED` if past TTL), verifies magic bytes + `ImageIO` dimensions (max 6000 px), computes SHA-256 checksum.
  - Marks asset `READY` and emits `MediaReady`, or marks `REJECTED`, deletes object, emits `MediaRejected`, and returns `415`/`400`.
- `GET /api/v1/media/{mediaId}` — Returns `{ id, ownerId, mimeType, sizeBytes, width, height, checksum, status, createdAt, url }`.
  - Owner sees own assets (`url` included when `READY`); non-owners receive `url` only when attached to a post visible to them (via Content Service `/internal/media/{mediaId}/visibility`), otherwise `404 MEDIA_NOT_FOUND`.

## Content Service (`/api/v1/posts`, `/api/v1/comments`, `/api/v1/reports`)

- `POST /api/v1/posts` — `{ body, audience: "PUBLIC|FRIENDS|FOLLOWERS|ONLY_ME", commentsEnabled?, mediaIds? }`.
  - Validates body (<= 2000 chars) or >= 1 image, max 4 media IDs, no duplicates, all owned by requester (`403 MEDIA_NOT_OWNED`) and `READY` (`409 MEDIA_NOT_READY`).
  - Returns `201 Created` `PostResponse`; emits `PostPublished`.
- `GET /api/v1/posts?authorId={uuid}&cursor={cursor}&limit={n}` — Cursor-paginated author posts filtered by `PostVisibilityService`.
- `GET /api/v1/posts/{postId}` — Returns `PostResponse` with `comments` if authorized, else `404 POST_NOT_FOUND`.
- `PATCH /api/v1/posts/{postId}` — Owner-only (`403 POST_NOT_OWNED` if visible, `404` if hidden); emits `PostUpdated`.
- `DELETE /api/v1/posts/{postId}` — Owner-only; emits `PostDeleted`; returns `204 No Content`.
- `PUT /api/v1/posts/{postId}/reactions/me` — `{ type: "LIKE|LOVE|HAHA|WOW|SAD|ANGRY" }`. Upserts single reaction per user/post; emits `PostLiked` on create/change.
- `DELETE /api/v1/posts/{postId}/reactions/me` — Removes viewer's reaction (`204 No Content`).
- `POST /api/v1/posts/{postId}/comments` — `{ body, parentCommentId? }`. Requires post visible and `commentsEnabled=true` (`403 COMMENTS_DISABLED`); emits `CommentCreated`.
- `PATCH /api/v1/comments/{commentId}` / `DELETE /api/v1/comments/{commentId}` — Comment author only (`403 COMMENT_NOT_OWNED`).
- `POST /api/v1/posts/{postId}/shares` — `{ message? }`. Re-authorizes original post visibility; returns `201 Created`.
- `POST /api/v1/reports` — `{ resourceType: "POST|COMMENT", resourceId, reason }`. Reason 5–500 chars; target must be visible to reporter; returns `201 Created` with status `OPEN`.

## Internal Service-to-Service Endpoints (not routed by API Gateway)

- `GET /internal/users/{userId}/relationship-context` (Social Graph Service) — Returns `{ friend, following, followedBy, blocked }`.
- `GET /internal/media/{mediaId}/visibility?viewerId={uuid}` (Content Service) — Returns `{ mediaId, viewerId, visible }`.
