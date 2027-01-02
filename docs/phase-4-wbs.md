# Phase 4 — Feed and Stories: WBS & To-Do

Source: `MindConnect_SRS.md` §5.3–5.4 (BR-23, BR-24, BR-27–BR-29), §6 FR-05–FR-06, §9.7–9.8, §10.2, §11.1, §14.2 #11–13, §17 (Phase 4).

**Exit criteria:** Eligible users receive a stable chronological feed and can publish/view stories with correct expiry.

## 1.0 Feed Service

- [x] 1.1 Flyway schema (`feed_entry`, `feed_edge`, `feed_checkpoint`, `processed_event`)
- [x] 1.2 Idempotent RabbitMQ consumer (`FeedEventListener`) subscribing to `PostPublished`, `PostUpdated`, `PostDeleted`, `ProfilePrivacyChanged`, `FriendshipEstablished`, `FriendshipRemoved`, `FollowAccepted`, `FollowRemoved`, `UserBlocked` with DLQ
- [x] 1.3 Cursor-paginated chronological feed (`GET /api/v1/feed?limit=&cursor=`) re-authorizing every candidate post via Content Service (fail closed 503)
- [x] 1.4 API/integration tests (`FeedApiTests`) verifying event-driven fan-out, post audience reconcile (`PostUpdated`), privacy cleanup (`ProfilePrivacyChanged`), duplicate-event idempotency, cursor stability, block cleanup, and Content Service re-authorization

## 2.0 Story Service & Media Access

- [x] 2.1 Flyway schema (`story`, `story_view`, `outbox_event`) with 24h expiry constraint
- [x] 2.2 Publish story (`POST /api/v1/stories`) validating media ownership & `READY` status, emitting `StoryPublished`
- [x] 2.3 Active story feed (`GET /api/v1/stories/feed`) enforcing 24h expiry, privacy/audience rules, and blocks
- [x] 2.4 Idempotent story view recording (`POST /api/v1/stories/{storyId}/views`) and owner delete (`DELETE /api/v1/stories/{storyId}`)
- [x] 2.5 Internal story media visibility endpoint (`/internal/media/{mediaId}/visibility`) + `MediaService` integration
- [x] 2.6 API/integration tests (`StoryApiTests`) verifying 24h expiry, audience enforcement, idempotent views, and ownership

## 3.0 Frontend & Docs

- [x] 3.1 `FeedService` and `StoryService` Angular clients
- [x] 3.2 Story publisher (`/stories/new`) and home feed + story strip/viewer on `/`
- [x] 3.3 Phase 4 API, architecture, and database documentation
