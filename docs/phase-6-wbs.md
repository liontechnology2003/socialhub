# Phase 6 — Groups (Communities): WBS & To-Do

Source: `MindConnect_SRS.md` §5.5 (BR-32–BR-34), §6 FR-09, §9.11, §10.2, §11.1, §17 (Phase 6).

**Exit criteria:** Users can create, discover and join public/private groups
with owner/admin/member roles, and membership changes are emitted for
downstream consumers.

## 1.0 Group Service

- [x] 1.1 Flyway schema (`social_group`, `group_member`, `group_join_request`, `outbox_event`)
- [x] 1.2 Group lifecycle (`POST/GET/PATCH/DELETE /api/v1/groups`) with public/private visibility and owner-only update/delete
- [x] 1.3 Discovery (`GET /api/v1/groups`, `GET /api/v1/groups/public`, `GET /api/v1/groups/{id}`) respecting private-group membership
- [x] 1.4 Membership management (`GET/POST/DELETE /api/v1/groups/{id}/members`) with `OWNER`/`ADMIN`/`MEMBER` roles
- [x] 1.5 Join requests (`GET/POST /api/v1/groups/{id}/join-requests`, `POST .../{requestId}/decide`) approved/rejected by owner or admin
- [x] 1.6 Resource-based errors return `403 FORBIDDEN` for non-owners/non-admins/non-members and `404 GROUP_NOT_FOUND` for unknown groups
- [x] 1.7 Publish `GroupMembershipChanged` via the transactional outbox on owner creation (`CREATED`), direct add (`ADDED`), join-request approval (`APPROVED`), member removal (`REMOVED`) and group deletion (`REMOVED` for remaining members)
- [x] 1.8 Payload `{ groupId, userId, role, action }` documented in [`docs/architecture/events.md`](architecture/events.md)
- [x] 1.9 Decision: no Release 1 consumer for `GroupMembershipChanged`; routing key bound to `group.events` ready for future feed/notification projections, documented as published-but-unconsumed
- [x] 1.10 Tests (`GroupIntegrationTests`) covering the group/join-request lifecycle, authorization errors, and one outbox row per membership change with the expected payload

## 2.0 Gateway & Docs

- [x] 2.1 API Gateway route `/api/v1/groups/**` → group-service
- [x] 2.2 Docker Compose service definition and database role/database (`group_db`) configured
- [x] 2.3 Phase 6 architecture/database notes updated

## 3.0 Verification

- [x] 3.1 `backend`: `.\mvnw.cmd verify` passes for all modules including group-service
