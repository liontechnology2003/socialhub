# 0001 — JWT access tokens with rotating refresh-token cookies

- **Status:** Accepted (Phase 2)
- **Date:** 2026-12-30
- **Related:** SRS §11.1–11.3 (authentication and authorization), FR-01.4–FR-01.6, FR-01.10

## Context

MindConnect is a browser SPA (Angular) talking to stateless Spring Boot
microservices through the API Gateway. The SRS requires short-lived access
tokens, refresh-token rotation, revocation on logout and token validation in
every service. Storing long-lived credentials in `localStorage` would expose
them to cross-site scripting; sending a long-lived bearer token on every call
would widen the blast radius of a leaked token.

## Decision

1. **Access token** — a short-lived (default 15 minutes) HS256 JWT signed by
   `auth-service` with the shared secret `socialhub.security.secret`
   (`JWT_SECRET` environment variable, minimum 32 bytes). Claims: `sub` (user
   UUID), `username`, `roles`, `iss=socialhub-auth`, `aud=socialhub-api`, `jti`,
   `iat`, `exp`. The SPA keeps it **in memory only** and attaches it as
   `Authorization: Bearer …`. Every service validates the signature, issuer,
   audience and expiry as an OAuth2 resource server (shared auto-configuration
   in `platform-common`).
2. **Refresh token** — an opaque, cryptographically random 256-bit value
   (Base64URL). Only its SHA-256 hex digest is stored in `refresh_session`, so
   a database leak cannot be replayed directly. It is delivered as an
   `HttpOnly`, `SameSite=Lax` cookie named `refresh_token` scoped to
   `Path=/api/v1/auth`, with `Max-Age` matching the refresh TTL (default 30
   days). `Secure` is enabled in non-local deployments through
   `socialhub.auth.refresh-cookie-secure` (configurable per environment); local
   development over HTTP leaves it off.
3. **Rotation and replay protection** — `POST /api/v1/auth/refresh` revokes the
   presented session inside the same transaction and issues a new refresh
   token and access token. A replayed, revoked or expired token returns `401`.
4. **Logout** — `POST /api/v1/auth/logout` revokes the presented refresh session
   and clears the cookie (`Max-Age=0`).
5. **CSRF posture** — the refresh cookie is only sent to `/api/v1/auth/*`
   endpoints; state-changing endpoints are authenticated with the in-memory
   bearer token, not the cookie. `SameSite=Lax` blocks the cookie on cross-site
   POST requests. The SPA calls the API same-origin through the gateway/dev
   proxy (`withCredentials: true`).
6. **Rate limiting** — login, register and refresh are protected by an
   in-memory per-IP fixed-window limiter in `auth-service`
   (`socialhub.auth.rate-limit.*`, default 20 requests / 60 s, `429
   RATE_LIMIT_EXCEEDED`). The limiter is intentionally per-instance for the
   current single-replica deployment; a shared Redis-backed limiter is a
   future scaling step.

## Consequences

- Positive: refresh tokens are never readable by JavaScript, access tokens
  expire quickly, stolen refresh tokens become useless after rotation, and
  logout revocation is server-side. Services stay stateless and only need the
  shared verification key.
- Negative: the symmetric HS256 secret is shared across services; production
  should inject a strong secret via environment/secret manager. The client must
  keep the refresh cookie path stable (`/api/v1/auth`) and use `withCredentials`
  when calling through a cross-origin deployment. In-memory rate limiting does
  not coordinate across replicas.
- Cross-service authorization: the gateway currently forwards requests with the
  bearer token and each service validates it independently; fine-grained
  ownership checks (e.g. only the recipient can accept a friend request, only
  the owner can edit a profile) are enforced inside the owning service.
