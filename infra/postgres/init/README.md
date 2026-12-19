Optional init scripts for the local Postgres container. The schema itself is owned by Flyway (backend/platform-api/src/main/resources/db/migration).
To load demo catalog data after the API has migrated the schema:

    docker compose exec -T postgres psql -U lms -d lms < infra/seed/demo-catalog.sql
