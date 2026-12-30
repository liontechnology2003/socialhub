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
