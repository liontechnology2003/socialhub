# SocialHub Web

Angular 22 single-page application for SocialHub.

## Scripts

```bash
npm start          # dev server on http://localhost:4200 (proxies /api and /ws to :8080)
npm run build      # production build in dist/
npm test -- --watch=false
```

The dev proxy (`proxy.conf.json`) forwards `/api` and `/ws` to the API Gateway at
`http://localhost:8080`.

See the repository root `README.md` for the full local setup.
