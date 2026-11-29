#!/usr/bin/env bash
# =============================================================================
# Multi-Service Log Viewer
#
# Usage:
#   ./scripts/tail-logs.sh           # Tail all active service logs simultaneously
#   ./scripts/tail-logs.sh inventory # Tail a specific service log
#   ./scripts/tail-logs.sh gateway   # Tail API gateway log
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
LOG_DIR="$ROOT/logs"

mkdir -p "$LOG_DIR"

TARGET="${1:-all}"

# Colors
C_RESET='\033[0m'
C_CYAN='\033[0;36m'
C_GREEN='\033[0;32m'
C_YELLOW='\033[0;33m'
C_BLUE='\033[0;34m'
C_PURPLE='\033[0;35m'
C_RED='\033[0;31m'
C_GRAY='\033[1;30m'

if [ "$TARGET" != "all" ]; then
    LOG_FILE="$LOG_DIR/$TARGET.log"
    if [ ! -f "$LOG_FILE" ]; then
        echo -e "${C_YELLOW}Log file $LOG_FILE does not exist yet.${C_RESET}"
        echo "Has the service '$TARGET' been started?"
        exit 1
    fi
    echo -e "${C_GREEN}Tailing $TARGET log ($LOG_FILE)...${C_RESET}"
    exec tail -n 50 -f "$LOG_FILE"
fi

echo -e "${C_CYAN}=============================================================================${C_RESET}"
echo -e "${C_CYAN}ERP AI Platform - Unified Log Streamer${C_RESET}"
echo -e "${C_GRAY}Tailing active service logs from $LOG_DIR/*.log (Press Ctrl+C to exit)${C_RESET}"
echo -e "${C_CYAN}=============================================================================${C_RESET}"

# Find active log files
ACTIVE_LOGS=()
for s in gateway identity inventory procurement sales pos finance reports; do
    if [ -f "$LOG_DIR/$s.log" ]; then
        ACTIVE_LOGS+=("$LOG_DIR/$s.log")
    fi
done

if [ ${#ACTIVE_LOGS[@]} -eq 0 ]; then
    echo -e "${C_YELLOW}No active service logs found in $LOG_DIR.${C_RESET}"
    echo "Start services with ./scripts/start-services.sh first."
    exit 0
fi

# Multi-tail using tail -f with filenames
exec tail -n 20 -f "${ACTIVE_LOGS[@]}"

