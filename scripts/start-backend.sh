#!/usr/bin/env bash
# ==============================================================================
# NEXDROP — LOCAL BACKEND STARTUP SCRIPT
# Starts Spring Boot with MySQL datasource, security keys, and demo role accounts.
# ==============================================================================

set -e

PROJECT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$PROJECT_DIR"

echo "================================================================="
echo "  NEXDROP — Residential Parcel Management Backend Launcher"
echo "================================================================="

# 1. Resolve Java 21 Home
if [ -z "$JAVA_HOME" ]; then
    if [ -d "/opt/homebrew/opt/openjdk@21" ]; then
        export JAVA_HOME="/opt/homebrew/opt/openjdk@21"
    elif [ -d "/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home" ]; then
        export JAVA_HOME="/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home"
    elif command -v /usr/libexec/java_home >/dev/null 2>&1; then
        export JAVA_HOME="$(/usr/libexec/java_home -v 21 2>/dev/null || true)"
    fi
fi
if [ -n "$JAVA_HOME" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
fi

if [ -n "$JAVA_HOME" ]; then
    echo "✔ Java Home: $JAVA_HOME"
else
    echo "⚠ JAVA_HOME not set. Falling back to default system 'java'."
fi

# 2. Source Local .env if present
if [ -f "$PROJECT_DIR/.env" ]; then
    echo "✔ Loading environment variables from .env"
    set -a
    source "$PROJECT_DIR/.env"
    set +a
fi

# 3. Check MySQL Port Availability (Port 3307)
MYSQL_PORT="${MYSQL_PORT:-3307}"
if command -v nc >/dev/null 2>&1; then
    if ! nc -z 127.0.0.1 "$MYSQL_PORT" 2>/dev/null; then
        echo "⚠ WARNING: MySQL does not appear to be listening on 127.0.0.1:$MYSQL_PORT."
        echo "  If running via Docker, execute: docker compose up -d"
    else
        echo "✔ Verified connection to MySQL database on 127.0.0.1:$MYSQL_PORT"
    fi
fi

# 4. Launch Spring Boot
echo "✔ Starting NexDrop Spring Boot Application on http://localhost:8080..."
echo "  Swagger UI: http://localhost:8080/swagger-ui.html"
echo "  Health Check: http://localhost:8080/api/v1/health"
echo "================================================================="

exec ./mvnw spring-boot:run "$@"
