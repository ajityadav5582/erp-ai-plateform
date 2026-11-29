#!/bin/bash
# Delegate to the unified status dashboard
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$SCRIPT_DIR/../status.sh" "$@"
