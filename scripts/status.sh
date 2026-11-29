#!/usr/bin/env bash
# =============================================================================
# ERP AI Platform - Status & Health Dashboard
# Inspects Docker infra containers, Spring Boot microservices, and Next.js frontend.
#
# Usage:
#   ./scripts/status.sh
# =============================================================================
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"

# ANSI Color codes
C_RESET='\033[0m'
C_BOLD='\033[1m'
C_GREEN='\033[0;32m'
C_RED='\033[0;31m'
C_YELLOW='\033[0;33m'
C_BLUE='\033[0;34m'
C_CYAN='\033[0;36m'
C_GRAY='\033[0;90m'

printf "${C_BOLD}${C_CYAN}========================================================================================${C_RESET}\n"
printf "${C_BOLD}${C_CYAN}                           ERP AI Platform Status Dashboard                             ${C_RESET}\n"
printf "${C_BOLD}${C_CYAN}========================================================================================${C_RESET}\n"
printf "\n"

printf "${C_BOLD}%-22s %-8s %-12s %-10s %-25s${C_RESET}\n" "SERVICE" "PORT" "STATUS" "PID" "HEALTH DETAIL"
printf "%-22s %-8s %-12s %-10s %-25s\n" "----------------------" "------" "------------" "----------" "-------------------------"

check_infra_container() {
    local name="$1"
    local container="$2"
    local port="$3"
    local check_type="$4"

    local is_running=false
    local detail="Container stopped"

    if docker ps --format '{{.Names}}' 2>/dev/null | grep -q "^${container}$"; then
        is_running=true
        case "$check_type" in
            "postgres")
                if docker exec "$container" pg_isready -U erpai >/dev/null 2>&1; then
                    detail="Accepting connections (5434)"
                else
                    detail="Starting / initializing"
                fi
                ;;
            "redis")
                if docker exec "$container" redis-cli ping >/dev/null 2>&1; then
                    detail="PONG response OK"
                else
                    detail="PONG check pending"
                fi
                ;;
            "kafka")
                if nc -z localhost "$port" 2>/dev/null; then
                    detail="Broker listening (29092)"
                else
                    detail="Port opening"
                fi
                ;;
            *)
                detail="Container active"
                ;;
        esac
    fi

    if [ "$is_running" = true ]; then
        printf "%-22s %-8s ${C_GREEN}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
            "$name" "$port" "RUNNING" "docker" "$detail"
    else
        printf "%-22s %-8s ${C_RED}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
            "$name" "$port" "STOPPED" "-" "Not running"
    fi
}

check_backend_service() {
    local name="$1"
    local port="$2"

    local pid=""
    if command -v lsof >/dev/null 2>&1; then
        pid=$(lsof -ti :"$port" -sTCP:LISTEN 2>/dev/null | head -1 || echo "")
    fi

    local status="STOPPED"
    local detail="-"
    local color="$C_RED"

    if [ -n "$pid" ] || nc -z localhost "$port" 2>/dev/null; then
        local start_ts
        local end_ts
        start_ts=$(python3 -c 'import time; print(int(time.time()*1000))' 2>/dev/null || date +%s)
        
        local response
        response=$(curl -s --connect-timeout 2 "http://localhost:$port/actuator/health" 2>/dev/null || echo "")
        
        end_ts=$(python3 -c 'import time; print(int(time.time()*1000))' 2>/dev/null || date +%s)
        local elapsed=$((end_ts - start_ts))

        if echo "$response" | grep -q '"status":"UP"'; then
            status="UP"
            color="$C_GREEN"
            detail="Actuator healthy (${elapsed}ms)"
        elif echo "$response" | grep -q '"status":"DOWN"'; then
            status="DEGRADED"
            color="$C_YELLOW"
            local cause
            cause=$(echo "$response" | grep -o '"details":{[^}]*}' | head -1 | tr -d '"{}\\' || echo "")
            detail="Service UP, subsystem DOWN (${cause:-degraded})"
        elif [ -n "$response" ] && [ "$http_code" = "200" ]; then
            status="UP"
            color="$C_GREEN"
            detail="HTTP 200 (${elapsed}ms)"
        elif [ "$http_code" = "403" ] || [ "$http_code" = "401" ]; then
            status="UP (AUTH)"
            color="$C_GREEN"
            detail="Protected endpoint (${elapsed}ms)"
        elif [ "$http_code" = "404" ]; then
            status="LISTENING"
            color="$C_YELLOW"
            detail="Listening (no /actuator)"
        else
            status="STARTING"
            color="$C_YELLOW"
            detail="Port open, HTTP $http_code"
        fi
    fi

    printf "%-22s %-8s ${color}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
        "$name" "$port" "$status" "${pid:--}" "$detail"
}

check_frontend() {
    local name="Frontend (Next.js)"
    local port=3000

    local pid=""
    if command -v lsof >/dev/null 2>&1; then
        pid=$(lsof -ti :"$port" -sTCP:LISTEN 2>/dev/null | head -1 || echo "")
    fi

    if [ -n "$pid" ] || nc -z localhost "$port" 2>/dev/null; then
        local http_code
        http_code=$(curl -s -o /dev/null -w "%{http_code}" --connect-timeout 2 "http://localhost:3000" 2>/dev/null || echo "000")
        if [ "$http_code" = "200" ] || [ "$http_code" = "307" ] || [ "$http_code" = "308" ]; then
            printf "%-22s %-8s ${C_GREEN}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
                "$name" "$port" "UP" "${pid:--}" "HTTP $http_code (Ready)"
        else
            printf "%-22s %-8s ${C_YELLOW}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
                "$name" "$port" "STARTING" "${pid:--}" "HTTP $http_code (Loading)"
        fi
    else
        printf "%-22s %-8s ${C_RED}%-12s${C_RESET} %-10s ${C_GRAY}%-25s${C_RESET}\n" \
            "$name" "$port" "STOPPED" "-" "Run cd frontend && npm run dev"
    fi
}

# 1. Infrastructure Containers
check_infra_container "PostgreSQL 16" "erpai-postgres" 5434 "postgres"
check_infra_container "Redis 7" "erpai-redis" 6379 "redis"
check_infra_container "Kafka (KRaft)" "erpai-kafka" 29092 "kafka"

printf "%-22s %-8s %-12s %-10s %-25s\n" "----------------------" "------" "------------" "----------" "-------------------------"

# 2. Backend Services
check_backend_service "API Gateway" 8080
check_backend_service "Identity Service" 8081
check_backend_service "Inventory Service" 8083
check_backend_service "Procurement Service" 8084
check_backend_service "Sales Service" 8085
check_backend_service "POS Service" 8086
check_backend_service "Finance Service" 8087
check_backend_service "Reports Service" 8090

printf "%-22s %-8s %-12s %-10s %-25s\n" "----------------------" "------" "------------" "----------" "-------------------------"

# 3. Frontend
check_frontend

printf "\n"
printf "${C_GRAY}Quick commands:${C_RESET}\n"
printf "  Start slice:   ${C_BOLD}./scripts/start-services.sh [all|pos|finance|inventory|infra]${C_RESET}\n"
printf "  View logs:     ${C_BOLD}./scripts/tail-logs.sh [service]${C_RESET}\n"
printf "  Reset DB:      ${C_BOLD}./scripts/reset-database.sh${C_RESET}\n"
printf "${C_BOLD}${C_CYAN}========================================================================================${C_RESET}\n"
