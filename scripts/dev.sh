#!/usr/bin/env bash
# =============================================================================
# Primary Developer CLI Entrypoint
#
# Usage:
#   ./scripts/dev.sh              # Start all services
#   ./scripts/dev.sh pos          # Start POS domain slice
#   ./scripts/dev.sh finance      # Start Finance domain slice
#   ./scripts/dev.sh inventory    # Start Inventory domain slice
#   ./scripts/dev.sh infra        # Start Infra + Migrations only (for IDE development)
# =============================================================================
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "$SCRIPT_DIR/start-services.sh" "$@"
