#!/usr/bin/env bash
# Drops and recreates the configured local PostgreSQL database, then applies platform migrations.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

DB_NAME="${POSTGRES_DB:-erpai_platform}"
DB_USER="${POSTGRES_USER:-erpai}"
DB_PASS="${POSTGRES_PASSWORD:-erpai_dev_password}"
DB_PORT="${POSTGRES_PORT:-5434}"
CONTAINER="${POSTGRES_CONTAINER:-erpai-postgres}"

if ! command -v docker >/dev/null 2>&1; then
    echo "Error: Docker is required to reset the local database." >&2
    exit 1
fi
if ! docker ps --format '{{.Names}}' | grep -Fxq "$CONTAINER"; then
    echo "PostgreSQL container '$CONTAINER' is not running. Attempting to start it..."
    if docker ps -a --format '{{.Names}}' | grep -Fxq "$CONTAINER"; then
        echo "Found existing container '$CONTAINER'. Starting..."
        docker start "$CONTAINER" >/dev/null
    else
        echo "Starting '$CONTAINER' via Docker Compose..."
        if [ -f "compose.base.yml" ] && [ -f "compose.infrastructure.yml" ]; then
            docker compose -f compose.base.yml -f compose.infrastructure.yml --profile infrastructure up -d postgres 2>/dev/null || docker compose up -d postgres
        else
            docker compose up -d postgres
        fi
    fi

    echo "Waiting for PostgreSQL to be ready..."
    for i in $(seq 1 30); do
        if docker exec "$CONTAINER" pg_isready -U "$DB_USER" >/dev/null 2>&1; then
            echo "PostgreSQL is ready."
            break
        fi
        sleep 1
    done

    if ! docker ps --format '{{.Names}}' | grep -Fxq "$CONTAINER"; then
        echo "Error: Failed to start PostgreSQL container '$CONTAINER'." >&2
        exit 1
    fi
fi

echo "This will permanently delete all data in database '$DB_NAME' and recreate its tables."
read -r -p "Type '$DB_NAME' to continue: " CONFIRM
if [[ "$CONFIRM" != "$DB_NAME" ]]; then
    echo "Database reset cancelled."
    exit 1
fi

echo "Terminating connections, dropping, and recreating '$DB_NAME'..."
docker exec -i "$CONTAINER" psql -v ON_ERROR_STOP=1 -U "$DB_USER" -d postgres \
    -v db_name="$DB_NAME" <<'SQL'
SELECT format('ALTER DATABASE %I WITH ALLOW_CONNECTIONS false', :'db_name')
WHERE EXISTS (SELECT 1 FROM pg_database WHERE datname = :'db_name') \gexec

SELECT pg_terminate_backend(pid)
FROM pg_stat_activity
WHERE datname = :'db_name' AND pid <> pg_backend_pid();

SELECT format('DROP DATABASE IF EXISTS %I WITH (FORCE)', :'db_name') \gexec
SELECT format('CREATE DATABASE %I', :'db_name') \gexec
SQL

echo "Applying unified Flyway migrations (identity, platform, inventory)..."
docker run --rm --network host \
    --entrypoint /bin/sh \
    -v "$ROOT/infrastructure/postgres/flyway:/flyway/sql:ro" \
    -e POSTGRES_HOST=localhost \
    -e POSTGRES_PORT="$DB_PORT" \
    -e POSTGRES_DB="$DB_NAME" \
    -e POSTGRES_USER="$DB_USER" \
    -e POSTGRES_PASSWORD="$DB_PASS" \
    flyway/flyway:11.7.2-alpine \
    /flyway/sql/migrate-all.sh

echo "Database '$DB_NAME' has been reset and identity, platform, and inventory migrations were applied."
