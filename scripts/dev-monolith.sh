#!/usr/bin/env bash
# =============================================================================
# ERP AI Platform - Unified Modular Monolith Launcher
# Runs the entire backend in a single Spring Boot runtime on port 8080.
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

export POSTGRES_HOST="${POSTGRES_HOST:-localhost}"
export POSTGRES_PORT="${POSTGRES_PORT:-5434}"
export POSTGRES_DB="${POSTGRES_DB:-erpai_platform}"
export POSTGRES_USER="${POSTGRES_USER:-erpai}"
export POSTGRES_PASSWORD="${POSTGRES_PASSWORD:-erpai_dev_password}"
export DB_USERNAME="${DB_USERNAME:-$POSTGRES_USER}"
export DB_PASSWORD="${DB_PASSWORD:-$POSTGRES_PASSWORD}"
export JWT_SECRET="${JWT_SECRET:-jwt-secret-key-change-me-in-production-32b}"
export SERVER_PORT="${SERVER_PORT:-8080}"

echo "============================================================================="
echo " Starting ERP AI Platform - Unified Modular Monolith"
echo " Port:       $SERVER_PORT"
echo " Database:   $POSTGRES_HOST:$POSTGRES_PORT/$POSTGRES_DB"
echo "============================================================================="

# Free port 8080 if occupied
stale_pids=$(lsof -ti :"$SERVER_PORT" -sTCP:LISTEN 2>/dev/null || true)
if [ -n "$stale_pids" ]; then
    echo "Terminating stale process on port $SERVER_PORT (PID: $stale_pids)..."
    kill -9 $stale_pids 2>/dev/null || true
    sleep 1
fi

mkdir -p "$ROOT/logs"

echo "Booting Unified Modular Monolith..."
exec ./gradlew :platform:monolith:bootRun --no-daemon "$@"

