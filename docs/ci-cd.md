# MindConnect CI/CD Pipeline

This project uses GitHub Actions for continuous integration. The pipeline runs on
every push and pull request to `main`.

## Pipeline stages

| Job | Description |
|-----|-------------|
| **Backend Build & Test** | Builds the Maven multi-module backend and runs unit tests against ephemeral PostgreSQL and RabbitMQ service containers. |
| **Frontend Build & Test** | Installs Node.js dependencies, runs the Angular test suite headlessly, and verifies the production build. |
| **Docker Compose Build** | Builds the full Docker Compose stack (infrastructure + all backend services) using the `apps` profile and verifies containers start. |

## Running locally

### Backend
```powershell
cd backend
.\mvnw.cmd verify
```

### Frontend
```powershell
cd frontend/socialhub-web
npm ci
npm test -- --watch=false
npm run build
```

### Full stack (Docker)
```powershell
docker compose --profile apps up -d --build
```

### Secrets

No repository secrets are required for CI. All credentials use development-only
defaults defined in `.env.example`.
