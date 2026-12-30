# ADR 0002 — Direct Presigned MinIO Uploads and Content-Authorized Media Access

- **Status:** Accepted (Phase 3)
- **Context:** SRS §8.7 and §12.4 require private object storage, server-generated object keys, short-lived single-object upload URLs, content/dimension inspection beyond file extensions, and prevention of unauthorized direct access to media attached to restricted posts.

## Decision

1. **Direct presigned upload & server validation:** `media-service` issues a short-lived SigV4 presigned `PUT` URL targeting a server-generated key (`{ownerId}/{mediaId}/{random}.{ext}`) via a dependency-free `MinioObjectStorage` client. On `POST /api/v1/media/uploads/{uploadId}/complete`, `media-service` downloads the uploaded object, verifies actual magic bytes and `ImageIO` dimensions (`image/jpeg`, `image/png`, `image/gif`), records its SHA-256 checksum, and either marks it `READY` (`MediaReady`) or deletes the object and marks it `REJECTED` (`MediaRejected`).
2. **Private bucket + gated read URLs:** The MinIO bucket remains private (`anonymous none`). `media-service` only issues short-lived presigned `GET` URLs after confirming either ownership or (for non-owners) querying `content-service` (`/internal/media/{mediaId}/visibility`), forwarding the caller's JWT and failing closed (`503`) if `content-service` is unreachable.

## Consequences

- Binary image payloads never pass through the API Gateway or `media-service` on upload/download, keeping application memory low while retaining strict server-side content validation before an asset can be attached to any post.
- Changing post audience, account privacy, or blocking immediately revokes future media URL generation for unauthorized viewers.
