#!/usr/bin/env bash
# Sliced development launcher for POS & Sales domain
# Starts: Identity + Inventory + Sales + POS + Gateway + PostgreSQL + Kafka
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$SCRIPT_DIR/start-services.sh" pos "$@"

