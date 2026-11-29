#!/bin/sh
# =============================================================================
# Unified Flyway Migration Runner for ERP AI Platform
# Runs identity, platform, and inventory migrations sequentially with appropriate
# schema history tables.
#
# Can be run inside flyway/flyway container or directly with flyway CLI.
# =============================================================================
set -e

# Detect flyway binary
if command -v flyway >/dev/null 2>&1; then
    FLYWAY_BIN="flyway"
elif [ -x "/flyway/flyway" ]; then
    FLYWAY_BIN="/flyway/flyway"
else
    echo "Error: Flyway executable not found." >&2
    exit 1
fi

# Detect SQL locations (container vs host)
if [ -d "/flyway/sql/platform" ]; then
    SQL_ROOT="/flyway/sql"
elif [ -d "$(dirname "$0")/platform" ]; then
    SQL_ROOT="$(cd "$(dirname "$0")" && pwd)"
else
    SQL_ROOT="infrastructure/postgres/flyway"
fi

DB_URL="${FLYWAY_URL:-jdbc:postgresql://${POSTGRES_HOST:-postgres}:${POSTGRES_PORT:-5432}/${POSTGRES_DB:-erpai_platform}}"
DB_USER="${FLYWAY_USER:-${POSTGRES_USER:-erpai}}"
DB_PASSWORD="${FLYWAY_PASSWORD:-${POSTGRES_PASSWORD:-erpai_dev_password}}"

echo "============================================================================="
echo "Starting unified Flyway migrations..."
echo "Database: $DB_URL"
echo "SQL Root: $SQL_ROOT"
echo "============================================================================="

echo ""
echo "--- 1/3 Applying Identity Migrations ---"
"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="identity_flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/identity" \
    repair || true

"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="identity_flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/identity" \
    migrate

echo ""
echo "--- 2/3 Applying Platform Migrations ---"
"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/platform" \
    repair || true

"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/platform" \
    migrate

echo ""
echo "--- 3/3 Applying Inventory Migrations ---"
"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="inventory_flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/inventory" \
    repair || true

"$FLYWAY_BIN" \
    -url="$DB_URL" \
    -user="$DB_USER" \
    -password="$DB_PASSWORD" \
    -table="inventory_flyway_schema_history" \
    -baselineOnMigrate=true \
    -baselineVersion=0 \
    -validateMigrationNaming=true \
    -locations="filesystem:$SQL_ROOT/inventory" \
    migrate

echo ""
echo "============================================================================="
echo "All migrations (identity, platform, inventory) completed successfully."
echo "============================================================================="

