#!/usr/bin/env bash
# Fast infrastructure launcher for IDE-driven development
# Starts PostgreSQL + Kafka + applies Flyway migrations, then exits leaving infra ready.
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$SCRIPT_DIR/start-services.sh" infra "$@"

