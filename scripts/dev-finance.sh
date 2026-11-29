#!/usr/bin/env bash
# Sliced development launcher for Finance domain
# Starts: Identity + Procurement + Sales + Finance + Reports + Gateway + PostgreSQL + Kafka
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$SCRIPT_DIR/start-services.sh" finance "$@"

