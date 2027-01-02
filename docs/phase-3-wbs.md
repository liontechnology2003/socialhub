# Phase 3 — Media and Content: WBS & To-Do

Source: `MindConnect_SRS.md` §5.3–5.4 (BR-14–BR-25), §8.7, §9.5–9.6, §10.2–10.6, §11.1–11.4, §12.4, §14.2, §17 (Phase 3).

**Exit criteria:** Users can publish and interact with image/text posts without bypassing visibility rules.

## 1.0 Media Service

- [x] 1.1 Flyway schema (`media_asset`, `media_upload`, `outbox_event`) replacing Phase 1 placeholder
- [x] 1.2 Dependency-free SigV4 MinIO object storage client (`MinioObjectStorage`) with private-by-default presigned PUT/GET URLs
- [x] 1.3 Upload initialization (`POST /api/v1/media/uploads`) with declared type/size checks and server-generated object keys
- [x] 1.4 Upload completion (`POST /api/v1/media/uploads/{uploadId}/complete`) with magic-byte + `ImageIO` dimension validation (`JPEG`/`PNG`/`GIF`), SHA-256 checksum, `MediaReady`/`MediaRejected` outbox events
- [x] 1.5 Authorized retrieval (`GET /api/v1/media/{mediaId}`) consulting Content Service for non-owner access
- [x] 1.6 API/integration tests (`MediaApiTests`)

## 2.0 Social Graph Internal Context

- [x] 2.1 Internal relationship-context endpoint (`GET /internal/users/{userId}/relationship-context`) returning `friend`, `following`, `followedBy`, `blocked`
- [x] 2.2 API test coverage in `SocialGraphApiTests`

## 3.0 Content Service

- [x] 3.1 Flyway schema (`post`, `post_media`, `comment`, `reaction`, `post_share`, `content_report`, `outbox_event`)
- [x] 3.2 Fail-closed HTTP clients (`MediaServiceClient`, `ProfileServiceClient`, `RelationshipClient`) forwarding bearer token
- [x] 3.3 Visibility engine (`PostVisibilityService`) enforcing BR-14–BR-24 (private account + post audience intersection, block override)
- [x] 3.4 Posts CRUD + author cursor list (`POST/GET/PATCH/DELETE /api/v1/posts`) with media ownership/`READY` verification
- [x] 3.5 Reactions (`PUT/DELETE /api/v1/posts/{postId}/reactions/me`), comments (`POST /api/v1/posts/{postId}/comments`, `PATCH/DELETE /api/v1/comments/{commentId}`), shares (`POST /api/v1/posts/{postId}/shares`), reports (`POST /api/v1/reports`)
- [x] 3.6 Internal media visibility endpoint (`GET /internal/media/{mediaId}/visibility`)
- [x] 3.7 Outbox events: `PostPublished`, `PostUpdated`, `PostDeleted`, `PostLiked`, `CommentCreated`
- [x] 3.8 API/integration tests (`ContentApiTests`) covering audience matrix, blocks, media checks, ownership, reactions, comments, shares, reports, pagination, and 503 fail-closed behavior

## 4.0 Gateway & Compose

- [x] 4.1 API Gateway routes for `/api/v1/posts`, `/api/v1/comments/**`, `/api/v1/reports`, `/api/v1/media/**` (internal endpoints unrouted)
- [x] 4.2 Docker Compose environment variables (`MINIO_PUBLIC_ENDPOINT`, `CONTENT_SERVICE_URI`, `MEDIA_SERVICE_URI`, `PROFILE_SERVICE_URI`, `SOCIAL_GRAPH_SERVICE_URI`)

## 5.0 Frontend

- [x] 5.1 Typed Media and Content services (`MediaService`, `PostService`) and models
- [x] 5.2 Create-post page (`/posts/new`) with direct presigned MinIO upload workflow and audience/comments controls
- [x] 5.3 Post-detail page (`/posts/:postId`) with gallery, reactions, comments, share, report, edit/delete
- [x] 5.4 Profile posts list with cursor pagination and navigation links
- [x] 5.5 Frontend build and unit tests pass
