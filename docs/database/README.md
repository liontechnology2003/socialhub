# Database

Database conventions and migration notes (SRS §9).

- Each business service owns one PostgreSQL database and connects with its own
  role. Local development creates all databases via
  `infrastructure/postgres/init/01-create-databases.sql`.

| Service | Database | Role |
|---|---|---|
| auth-service | `auth_db` | `auth_user` |
| profile-service | `profile_db` | `profile_user` |
| social-graph-service | `social_db` | `social_user` |
| media-service | `media_db` | `media_user` |
| content-service | `content_db` | `content_user` |
| feed-service | `feed_db` | `feed_user` |
| story-service | `story_db` | `story_user` |
| messaging-service | `messaging_db` | `messaging_user` |
| notification-service | `notification_db` | `notification_user` |
| group-service | `group_db` | `group_user` |

- Migrations use Flyway at `src/main/resources/db/migration` per service.
- Phase 1 includes a placeholder `V1__baseline.sql` per service (domain tables
  are introduced in Phases 2–6). Use UUID primary keys, `TIMESTAMPTZ`, and
  database constraints for uniqueness and invariants.
- Never create cross-database foreign keys; reference other services by UUID.
