# Architecture Decision Records (ADRs)

Record significant architecture decisions here (SRS §17 Phase 0/1). Suggested
file naming: `0001-short-title.md`, using the standard sections Context,
Decision, Status and Consequences.

Decisions already fixed by the SRS baseline:

- Full microservices architecture with Spring Boot and an API Gateway.
- PostgreSQL with independent database ownership per service.
- RabbitMQ with transactional outbox and idempotent consumers for async events.
- MinIO-compatible object storage for images; metadata in PostgreSQL.
- Angular SPA with TypeScript.

Phase 1 implementation choices to record as ADRs if desired:

- Java 25 LTS, Maven Wrapper, Spring Boot 4.2.1, Spring Cloud 2026.0.1.
- Shared `platform-common` module for correlation IDs.
- Compose `apps` profile for full-stack local runs; `pgsty/minio` compatible
  image because official MinIO images are no longer on Docker Hub.

## Recorded ADRs

| ADR | Title | Status |
|---|---|---|
| [0001](0001-refresh-token-cookie-and-jwt-access-tokens.md) | JWT access tokens with rotating refresh-token cookies | Accepted (Phase 2) |
| [0002](0002-media-upload-and-access.md) | Direct presigned MinIO uploads and content-authorized media access | Accepted (Phase 3) |

## Phase 2 implementation choices

- Shared `platform-common` auto-configurations: standard error responses,
  stateless JWT resource-server security, and transactional outbox publisher
  (`socialhub.events` topic exchange).
- Password hashing: BCrypt (strength 10). Access token TTL 15 minutes, refresh
  token TTL 30 days.
- Public profile/account visibility is enforced by `profile-service`; the
  social graph service reads visibility over HTTP (`profile-service:/api/v1/users/{id}`)
  and fails closed with `503 PROFILE_SERVICE_UNAVAILABLE`.
- Profile creation is asynchronous: `auth-service` writes `UserRegistered` to
  its outbox; `profile-service` consumes it idempotently (DLQ after retries) and
  also lazily creates a profile if the user calls profile endpoints first.
- Angular SPA keeps access tokens in memory only and restores sessions via the
  HttpOnly refresh cookie at startup (see ADR 0001).
