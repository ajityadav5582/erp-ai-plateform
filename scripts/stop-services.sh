#!/usr/bin/env bash
# =============================================================================
# ERP AI Platform - Stop Backend Services
# Gracefully terminates all background Spring Boot services and API Gateway.
#
# Usage:
#   ./scripts/stop-services.sh
# =============================================================================
set -euo pipefail

PORTS=(
    8080 # API Gateway
    8081 # Identity Service
    8083 # Inventory Service
    8084 # Procurement Service
    8085 # Sales Service
    8086 # POS Service
    8087 # Finance Service
    8090 # Reports Service
)

echo "=== Stopping ERP AI Platform Backend Services ==="

stopped_any=false

for port in "${PORTS[@]}"; do
    pids=$(lsof -ti :"$port" -sTCP:LISTEN 2>/dev/null || true)
    if [ -n "$pids" ]; then
        for pid in $pids; do
            echo "Stopping service on port $port (PID: $pid)..."
            kill -15 "$pid" 2>/dev/null || true
            stopped_any=true
        done
    fi
done

# Wait up to 2 seconds for graceful shutdown, then force kill if any remain
sleep 1
for port in "${PORTS[@]}"; do
    pids=$(lsof -ti :"$port" -sTCP:LISTEN 2>/dev/null || true)
    if [ -n "$pids" ]; then
        for pid in $pids; do
            echo "Force killing remaining process on port $port (PID: $pid)..."
            kill -9 "$pid" 2>/dev/null || true
        done
    fi
done

if [ "$stopped_any" = true ]; then
    echo "All backend services stopped."
else
    echo "No running backend services found on ports 8080-8090."
fi

