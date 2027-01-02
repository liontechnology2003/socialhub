# MindConnect Web

Angular 22 single-page application for MindConnect.

## Scripts

```bash
npm start          # dev server on http://localhost:4200 (proxies /api and /ws to :8080)
npm run build      # production build in dist/
npm test -- --watch=false
```

The dev proxy (`proxy.conf.json`) forwards `/api` and `/ws` to the API Gateway at
`http://localhost:8080`.

## Features (Phase 2)

- **Auth**: `/login`, `/register`; access token kept in memory, session restored
  from the HttpOnly refresh cookie at startup, transparent refresh-and-retry on
  `401`, route guards (`authGuard`, `guestGuard`).
- **Profile**: `/profile` (self), `/users/:userId` (privacy-aware public view
  with follow/add-friend/block actions), `/profile/edit`, `/profile/privacy`.
- **Connections**: `/connections` with friend requests (incoming/outgoing),
  friends, follow requests, followers, following and blocked accounts.
- `apiInterceptor` adds the bearer token and `X-Correlation-Id` to `/api`
  requests and coordinates refresh through `AuthService`.

See the repository root `README.md` for the full local setup and
`docs/api/phase-2.md` for backend contracts.
