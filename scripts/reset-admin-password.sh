#!/usr/bin/env bash
# ==============================================================================
# NEXDROP — SECURE OPERATOR ADMINISTRATOR PASSWORD RESET WRAPPER
# Prompts silently for a new password, validates strength, generates BCrypt hash
# using Spring Security PasswordEncoder, and performs an atomic DB update + audit.
# ==============================================================================

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

cd "${ROOT_DIR}"

CP_FILE="/tmp/nexdrop-cp.txt"
if [ ! -f "$CP_FILE" ]; then
    echo "Resolving project runtime classpath..."
    ./mvnw dependency:build-classpath -Dmdep.outputFile="$CP_FILE" -q
fi

# Ensure classes are compiled
if [ ! -d "target/classes/com/nexdrop/tools" ]; then
    echo "Compiling reset utility..."
    ./mvnw compile -DskipTests -q
fi

FULL_CP="target/classes:$(cat "$CP_FILE")"

exec java -cp "$FULL_CP" com.nexdrop.tools.AdminPasswordResetTool "$@"
