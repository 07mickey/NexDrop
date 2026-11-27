#!/usr/bin/env bash
# ==============================================================================
# NEXDROP — SECURE OPERATOR INITIAL ADMIN BOOTSTRAP SCRIPT
# Provisions the initial society administrator account.
# Safe against multiple executions; permanently locked once bootstrap is complete.
# ==============================================================================

set -euo pipefail

BACKEND_URL="${BACKEND_URL:-http://localhost:8080}"
BOOTSTRAP_ENDPOINT="${BACKEND_URL}/api/v1/auth/bootstrap/admin"

echo "================================================================="
echo "  NEXDROP — Initial Administrator Provisioning Utility"
echo "================================================================="

# 1. Resolve Operator Bootstrap Secret
BOOTSTRAP_SECRET="${NEXDROP_BOOTSTRAP_SECRET:-}"
if [ -z "$BOOTSTRAP_SECRET" ]; then
    read -r -s -p "Enter Operator Bootstrap Secret: " BOOTSTRAP_SECRET
    echo ""
fi

if [ -z "$BOOTSTRAP_SECRET" ]; then
    echo "ERROR: Operator bootstrap secret is required."
    exit 1
fi

# 2. Collect Admin Credentials
ADMIN_NAME="${ADMIN_NAME:-}"
if [ -z "$ADMIN_NAME" ]; then
    read -r -p "Enter Administrator Full Name [e.g., Society Manager]: " ADMIN_NAME
fi

ADMIN_PHONE="${ADMIN_PHONE:-}"
if [ -z "$ADMIN_PHONE" ]; then
    read -r -p "Enter Administrator Phone Number [e.g., +919876543210]: " ADMIN_PHONE
fi

ADMIN_EMAIL="${ADMIN_EMAIL:-}"
if [ -z "$ADMIN_EMAIL" ]; then
    read -r -p "Enter Administrator Email Address [e.g., admin@grove.com]: " ADMIN_EMAIL
fi

ADMIN_PASSWORD="${ADMIN_PASSWORD:-}"
if [ -z "$ADMIN_PASSWORD" ]; then
    read -r -s -p "Enter Administrator Password (min 8 chars, letters and digits): " ADMIN_PASSWORD
    echo ""
fi

if [ -z "$ADMIN_PASSWORD" ] || [ ${#ADMIN_PASSWORD} -lt 8 ]; then
    echo "ERROR: Password must be at least 8 characters long."
    exit 1
fi

echo ""
echo "Connecting to NexDrop backend at ${BACKEND_URL}..."

# 3. Securely dispatch bootstrap request using temporary curl config / payload
PAYLOAD=$(python3 -c "
import json
print(json.dumps({
    'fullName': '''$ADMIN_NAME''',
    'phoneNumber': '''$ADMIN_PHONE''',
    'email': '''$ADMIN_EMAIL''',
    'password': '''$ADMIN_PASSWORD'''
}))
")

HTTP_RESPONSE=$(curl -s -w "\nHTTP_STATUS:%{http_code}" \
    -H "Content-Type: application/json" \
    -H "X-Bootstrap-Secret: ${BOOTSTRAP_SECRET}" \
    -X POST \
    -d "${PAYLOAD}" \
    "${BOOTSTRAP_ENDPOINT}")

HTTP_BODY=$(echo "$HTTP_RESPONSE" | sed -e '$d')
HTTP_STATUS=$(echo "$HTTP_RESPONSE" | tail -n 1 | cut -d: -f2)

if [ "$HTTP_STATUS" -eq 201 ] || [ "$HTTP_STATUS" -eq 200 ]; then
    echo "================================================================="
    echo "✔ SUCCESS: Initial administrator account provisioned successfully!"
    echo "  Admin Name : $ADMIN_NAME"
    echo "  Phone      : $ADMIN_PHONE"
    echo "  Role       : ADMIN"
    echo "  Portal URL : http://localhost:5555/admin/login"
    echo "================================================================="
    echo "Notice: System bootstrap is now permanently locked."
else
    echo "================================================================="
    echo "✖ FAILED (HTTP Status: $HTTP_STATUS)"
    echo "Server response: $HTTP_BODY"
    echo "================================================================="
    exit 1
fi
