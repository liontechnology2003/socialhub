# Monitoring, Backup and Restore

This document describes operational procedures for running MindConnect in
development and production.

## Monitoring

### Health endpoints

Every backend service exposes Spring Boot Actuator health probes:

| Endpoint | Description |
|----------|-------------|
| `GET /actuator/health` | Overall service health (liveness + readiness) |
| `GET /actuator/health/liveness` | Liveness probe (Kubernetes) |
| `GET /actuator/health/readiness` | Readiness probe (Kubernetes) |
| `GET /actuator/info` | Service name and description |

All services return a JSON body like:

```json
{
  "groups": ["liveness", "readiness"],
  "status": "UP"
}
```

### Infrastructure health

| Component | Health check | URL |
|-----------|-------------|-----|
| PostgreSQL | `pg_isready` | `docker compose ps` |
| RabbitMQ | `rabbitmq-diagnostics -q ping` | `http://localhost:15672` |
| MinIO | `curl /minio/health/live` | `http://localhost:9001` |

### Logs

All backend services emit structured JSON logs in ECS format to stdout,
including a `X-Correlation-Id` trace ID propagated across service calls.
Collect stdout from each container into your log aggregator (ELK, Loki,
CloudWatch, etc.).

### Example: check all services are healthy

```powershell
8080,8081,8082,8083,8084,8085,8086,8087,8088,8089,8090 | ForEach-Object {
    try {
        $r = Invoke-RestMethod "http://localhost:$_/actuator/health" -TimeoutSec 3
        write-host "Port $_ : $($r.status)"
    } catch {
        write-host "Port $_ : DOWN" -ForegroundColor Red
    }
}
```

## Backup and restore

### PostgreSQL

Each service owns its own database on the shared PostgreSQL instance. Back up
each database individually:

```powershell
# Back up a single service database
docker exec socialhub-postgres-1 pg_dump -U postgres -d auth_db > auth_db_$(Get-Date -Format "yyyyMMdd").sql

# Back up all service databases
$databases = @("auth_db","profile_db","social_db","media_db","content_db","feed_db","story_db","messaging_db","notification_db","group_db")
foreach ($db in $databases) {
    docker exec socialhub-postgres-1 pg_dump -U postgres -d $db > "${db}_$(Get-Date -Format "yyyyMMdd").sql"
}
```

Restore:

```powershell
docker exec -i socialhub-postgres-1 psql -U postgres -d auth_db < auth_db_20261230.sql
```

### MinIO object storage

Media objects are stored in the `socialhub-media` bucket on MinIO. Back up the
MinIO data volume:

```powershell
docker run --rm --volumes-from socialhub-minio-1 -v $(Get-Location):/backup alpine tar czf /backup/minio_backup.tar.gz /data
```

Restore:

```powershell
docker run --rm --volumes-from socialhub-minio-1 -v $(Get-Location):/backup alpine tar xzf /backup/minio_backup.tar.gz -C /
```

### RabbitMQ

RabbitMQ state (users, queues, exchanges, bindings) is persisted in the
`rabbitmq_data` volume. Back up the volume:

```powershell
docker run --rm --volumes-from socialhub-rabbitmq-1 -v $(Get-Location):/backup alpine tar czf /backup/rabbitmq_backup.tar.gz /var/lib/rabbitmq
```

### Backup schedule recommendation

| Component | Frequency | Retention |
|-----------|-----------|-----------|
| PostgreSQL (all service DBs) | Daily | 30 days |
| MinIO media bucket | Daily | 90 days |
| RabbitMQ volume | Weekly | 30 days |

### Disaster recovery

1. Restore infrastructure containers (`docker compose up -d` for postgres,
   rabbitmq, minio).
2. Restore PostgreSQL dumps into the corresponding service databases.
3. Restore MinIO data volume.
4. Restore RabbitMQ volume.
5. Restart backend services — Flyway migrations will run automatically on
   startup.

## Security

- All credentials in `.env.example` are **development only**. Replace them
  with strong random values before any shared or production deployment.
- `JWT_SECRET` must be at least 32 bytes and shared by every service that
  validates access tokens.
- Set `socialhub.auth.refresh-cookie-secure=true` when serving over HTTPS.
- Rotate `JWT_SECRET` periodically; existing access tokens will become invalid.
