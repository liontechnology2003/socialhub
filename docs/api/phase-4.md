# Phase 4 API Contracts — Feed and Stories

Base path: `/api/v1` through the API Gateway (`http://localhost:8080`). All Phase 4 endpoints require `Authorization: Bearer <accessToken>`.

## Feed Service (`/api/v1/feed`)

- `GET /api/v1/feed?limit={n}&cursor={cursor}` — Returns `{ items: [PostResponse...], nextCursor, hasMore }`.
  - Reads chronological candidate entries (`post_created_at DESC, id DESC`) maintained by `FeedEventListener`.
  - Re-authorizes every candidate post against `content-service` (`GET /api/v1/posts/{postId}`); filtered (`404`) entries are omitted and dependency failures return `503 CONTENT_SERVICE_UNAVAILABLE`.

## Story Service (`/api/v1/stories`)

- `POST /api/v1/stories` — `{ mediaId, caption?, audience: "PUBLIC|FRIENDS|FOLLOWERS|ONLY_ME" }`.
  - Verifies media ownership and `READY` status via `media-service`; sets `expiresAt = createdAt + 24h`; emits `StoryPublished`.
  - Returns `201 Created` `StoryResponse`.
- `GET /api/v1/stories/feed` — Returns `{ items: [StoryResponse...] }` for active (`expiresAt > now`) authorized stories from self, friends, and followed accounts.
- `POST /api/v1/stories/{storyId}/views` — Records first view idempotently (`200 OK` `{ storyId, viewerId, viewedAt, viewCount }`); expired or unauthorized stories return `404 STORY_NOT_FOUND`.
- `DELETE /api/v1/stories/{storyId}` — Owner-only (`403 STORY_NOT_OWNED` if visible to non-owner, `404` otherwise); returns `204 No Content`.
