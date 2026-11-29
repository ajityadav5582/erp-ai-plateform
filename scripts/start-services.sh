#!/usr/bin/env bash
# =============================================================================
# Start local infrastructure + Flyway migrations + selected backend services.
#
# Usage:
#   ./scripts/start-services.sh                     # Start all services (default)
#   ./scripts/start-services.sh all                 # Start all services
#   ./scripts/start-services.sh pos                 # Sliced: POS + Sales + Inventory + Identity + Gateway
#   ./scripts/start-services.sh finance             # Sliced: Finance + Reports + Sales + Procurement + Identity + Gateway
#   ./scripts/start-services.sh inventory           # Sliced: Inventory + Procurement + Identity + Gateway
#   ./scripts/start-services.sh infra               # Infrastructure + Flyway only (for IDE development)
#   ./scripts/start-services.sh identity inventory  # Start specific services
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

# ---------------------------------------------------------------------------
# Profile & Service Resolution
# ---------------------------------------------------------------------------
ARGS=("${@:-all}")
PROFILE="${ARGS[0]:-all}"

SERVICES_TO_START=()

case "$PROFILE" in
    "all")
        SERVICES_TO_START=("identity" "inventory" "procurement" "sales" "pos" "finance" "reports" "gateway")
        ;;
    "pos")
        SERVICES_TO_START=("identity" "inventory" "sales" "pos" "gateway")
        ;;
    "finance")
        SERVICES_TO_START=("identity" "procurement" "sales" "finance" "reports" "gateway")
        ;;
    "inventory")
        SERVICES_TO_START=("identity" "inventory" "procurement" "gateway")
        ;;
    "infra")
        SERVICES_TO_START=()
        ;;
    *)
        # User specified custom list of services
        SERVICES_TO_START=("${ARGS[@]}")
        ;;
esac

# ---------------------------------------------------------------------------
# Environment defaults
# ---------------------------------------------------------------------------
export POSTGRES_HOST="${POSTGRES_HOST:-localhost}"
export POSTGRES_PORT="${POSTGRES_PORT:-5434}"
export POSTGRES_DB="${POSTGRES_DB:-erpai_platform}"
export POSTGRES_USER="${POSTGRES_USER:-erpai}"
export POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-erpai_dev_password}"
export DB_USERNAME="${DB_USERNAME:-$POSTGRES_USER}"
export DB_PASSWORD="${DB_PASSWORD:-$POSTGRES_PASSWORD}"
export KAFKA_BOOTSTRAP_SERVERS="${KAFKA_BOOTSTRAP_SERVERS:-localhost:29092}"
export JWT_SECRET="${JWT_SECRET:-jwt-secret-key-change-me-in-production-32b}"
export JWT_ISSUER="${JWT_ISSUER:-erp-ai-platform-identity}"

export IDENTITY_SERVICE_URI="${IDENTITY_SERVICE_URI:-http://localhost:8081}"
export INVENTORY_SERVICE_URI="${INVENTORY_SERVICE_URI:-http://localhost:8083}"
export PROCUREMENT_SERVICE_URI="${PROCUREMENT_SERVICE_URI:-http://localhost:8084}"
export SALES_SERVICE_URI="${SALES_SERVICE_URI:-http://localhost:8085}"
export POS_SERVICE_URI="${POS_SERVICE_URI:-http://localhost:8086}"
export FINANCE_SERVICE_URI="${FINANCE_SERVICE_URI:-http://localhost:8087}"
export REPORTS_SERVICE_URI="${REPORTS_SERVICE_URI:-http://localhost:8090}"

mkdir -p "$ROOT/logs"
PIDS=()

cleanup() {
    echo ""
    echo "Stopping background services..."
    for pid in "${PIDS[@]:-}"; do
        # Terminate child processes (e.g. Gradle daemon spawned JVMs) before subshell
        pkill -P "$pid" 2>/dev/null || true
        kill "$pid" 2>/dev/null || true
    done
    wait 2>/dev/null || true
    echo "Stopped."
}
trap cleanup INT TERM EXIT

# ---------------------------------------------------------------------------
# Infrastructure: PostgreSQL & Kafka
# ---------------------------------------------------------------------------
echo "=== Starting infrastructure (Profile: $PROFILE) ==="

ensure_postgresql() {
    local host="${POSTGRES_HOST:-localhost}"
    local port="${POSTGRES_PORT:-5434}"
    local user="${POSTGRES_USER:-erpai}"

    if command -v pg_isready >/dev/null 2>&1 && pg_isready -h "$host" -p "$port" -U "$user" >/dev/null 2>&1; then
        echo "PostgreSQL is already running at $host:$port."
        return 0
    fi

    echo "PostgreSQL is not reachable at $host:$port. Attempting to start..."

    if command -v docker >/dev/null 2>&1; then
        if docker ps -a --format '{{.Names}}' 2>/dev/null | grep -q "^erpai-postgres$"; then
            echo "Starting existing erpai-postgres container..."
            docker start erpai-postgres >/dev/null 2>&1 || true
        else
            echo "Starting erpai-postgres via Docker Compose..."
            docker compose -f compose.base.yml -f compose.infrastructure.yml --profile infrastructure up -d postgres >/dev/null 2>&1 || true
        fi
    fi

    echo "Waiting for PostgreSQL to be ready..."
    for i in $(seq 1 30); do
        if command -v pg_isready >/dev/null 2>&1 && pg_isready -h "$host" -p "$port" -U "$user" >/dev/null 2>&1; then
            echo "PostgreSQL is ready."
            return 0
        fi
        if docker exec erpai-postgres pg_isready -U "$user" >/dev/null 2>&1; then
            echo "PostgreSQL is ready (via container)."
            return 0
        fi
        sleep 1
    done

    echo "WARNING: PostgreSQL did not become ready within 30 seconds."
    return 1
}

ensure_postgresql

echo "=== Running unified Flyway migrations (identity, platform, inventory) ==="
docker run --rm --network host \
    --entrypoint /bin/sh \
    -v "$ROOT/infrastructure/postgres/flyway:/flyway/sql:ro" \
    -e POSTGRES_HOST="$POSTGRES_HOST" \
    -e POSTGRES_PORT="$POSTGRES_PORT" \
    -e POSTGRES_DB="$POSTGRES_DB" \
    -e POSTGRES_USER="$POSTGRES_USER" \
    -e POSTGRES_PASSWORD="$POSTGRES_PASSWORD" \
    flyway/flyway:11.7.2-alpine \
    /flyway/sql/migrate-all.sh

# If infra profile was requested, stop here
if [ "$PROFILE" = "infra" ]; then
    echo ""
    echo "============================================================================="
    echo "Infrastructure and migrations are ready!"
    echo "  PostgreSQL:  localhost:$POSTGRES_PORT (db: $POSTGRES_DB)"
    echo "  Kafka:       $KAFKA_BOOTSTRAP_SERVERS"
    echo ""
    echo "You can now run your service directly from your IDE or via ./gradlew :module:bootRun."
    echo "============================================================================="
    exit 0
fi

# ---------------------------------------------------------------------------
# Backend Service Launcher with Log Rotation
# ---------------------------------------------------------------------------
start_backend() {
    local name="$1"
    local module="$2"
    local port="$3"

    # Check if this service is scheduled to start
    local should_start=false
    for s in "${SERVICES_TO_START[@]}"; do
        if [ "$s" = "$name" ]; then
            should_start=true
            break
        fi
    done

    if [ "$should_start" != "true" ]; then
        return 0
    fi

    # Terminate any stale process occupying the target port before starting
    local stale_pids
    stale_pids=$(lsof -ti :"$port" -sTCP:LISTEN 2>/dev/null || true)
    if [ -n "$stale_pids" ]; then
        echo "Port $port is currently in use by PID(s): $stale_pids. Terminating stale process..."
        for spid in $stale_pids; do
            kill -15 "$spid" 2>/dev/null || true
        done
        sleep 1
        for spid in $stale_pids; do
            if kill -0 "$spid" 2>/dev/null; then
                kill -9 "$spid" 2>/dev/null || true
            fi
        done
    fi

    local log_file="$ROOT/logs/$name.log"
    # Auto-rotate log if greater than 10MB
    if [ -f "$log_file" ]; then
        local size_bytes
        size_bytes=$(wc -c < "$log_file" 2>/dev/null || stat -f%z "$log_file" 2>/dev/null || echo 0)
        if [ "$size_bytes" -gt 10485760 ]; then
            mv "$log_file" "$log_file.prev" 2>/dev/null || true
        fi
    fi

    echo "Starting $name on port $port (logs: logs/$name.log)..."
    (
        cd "$ROOT"
        SERVER_PORT="$port" \
        POSTGRES_HOST="$POSTGRES_HOST" \
        POSTGRES_PORT="$POSTGRES_PORT" \
        POSTGRES_DB="$POSTGRES_DB" \
        POSTGRES_USER="$POSTGRES_USER" \
        POSTGRES_PASSWORD="$POSTGRES_PASSWORD" \
        DB_USERNAME="$DB_USERNAME" \
        DB_PASSWORD="$DB_PASSWORD" \
        KAFKA_BOOTSTRAP_SERVERS="$KAFKA_BOOTSTRAP_SERVERS" \
        SPRING_JPA_HIBERNATE_DDL_AUTO=validate \
        SPRING_JPA_GENERATE_DDL=false \
        JWT_SECRET="$JWT_SECRET" \
        JWT_ISSUER="$JWT_ISSUER" \
        IDENTITY_SERVICE_URI="$IDENTITY_SERVICE_URI" \
        INVENTORY_SERVICE_URI="$INVENTORY_SERVICE_URI" \
        PROCUREMENT_SERVICE_URI="$PROCUREMENT_SERVICE_URI" \
        SALES_SERVICE_URI="$SALES_SERVICE_URI" \
        POS_SERVICE_URI="$POS_SERVICE_URI" \
        FINANCE_SERVICE_URI="$FINANCE_SERVICE_URI" \
        REPORTS_SERVICE_URI="$REPORTS_SERVICE_URI" \
        ./gradlew "$module:bootRun" > "$log_file" 2>&1
    ) &
    PIDS+=("$!")
}

# Start configured services
start_backend "identity"     "platform:identity"                8081
start_backend "inventory"    "business:inventory:application"  8083
start_backend "procurement"  "business:procurement:application" 8084
start_backend "sales"        "business:sales:application"      8085
start_backend "pos"          "business:pos:application"        8086
start_backend "finance"      "business:finance:application"    8087
start_backend "reports"      "business:reports:application"    8090
start_backend "gateway"      "platform:gateway"                8080

# ---------------------------------------------------------------------------
# Smart Health Wait Loop
# ---------------------------------------------------------------------------
echo ""
echo "Waiting for backend services to become ready..."
WAIT_TIMEOUT=180
START_TIME=$(date +%s)

while true; do
    ALL_READY=true
    for name in "${SERVICES_TO_START[@]}"; do
        port=""
        case "$name" in
            "gateway") port=8080 ;;
            "identity") port=8081 ;;
            "inventory") port=8083 ;;
            "procurement") port=8084 ;;
            "sales") port=8085 ;;
            "pos") port=8086 ;;
            "finance") port=8087 ;;
            "reports") port=8090 ;;
        esac

        if [ -n "$port" ]; then
            if ! curl -s -f "http://localhost:$port/actuator/health" >/dev/null 2>&1 && \
               ! nc -z localhost "$port" 2>/dev/null; then
                ALL_READY=false
                break
            fi
        fi
    done

    if [ "$ALL_READY" = "true" ]; then
        echo " All selected services are UP!"
        break
    fi

    NOW=$(date +%s)
    ELAPSED=$((NOW - START_TIME))
    if [ "$ELAPSED" -ge "$WAIT_TIMEOUT" ]; then
        echo ""
        echo "Note: Reached wait timeout (${WAIT_TIMEOUT}s). Some services may still be bootstrapping."
        echo "Check specific service logs in logs/<service>.log for progress."
        break
    fi

    echo -n "."
    sleep 3
done

echo ""
echo "=========================================="
echo "Running Services (Profile: $PROFILE):"
for name in "${SERVICES_TO_START[@]}"; do
    case "$name" in
        "gateway")     echo "  Gateway:      http://localhost:8080" ;;
        "identity")    echo "  Identity:     http://localhost:8081" ;;
        "inventory")   echo "  Inventory:    http://localhost:8083" ;;
        "procurement") echo "  Procurement:  http://localhost:8084" ;;
        "sales")       echo "  Sales:        http://localhost:8085" ;;
        "pos")         echo "  POS:          http://localhost:8086" ;;
        "finance")     echo "  Finance:      http://localhost:8087" ;;
        "reports")     echo "  Reports:      http://localhost:8090" ;;
    esac
done
echo "  Frontend:     http://localhost:3000 (cd frontend && npm run dev)"
echo ""
echo "Logs: $ROOT/logs/*.log (use ./scripts/tail-logs.sh to view)"
echo "Press Ctrl+C to stop all services."
echo "=========================================="

wait
