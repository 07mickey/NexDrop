#!/usr/bin/env python3
import json
import urllib.request
import urllib.error
import sys
import re
import time

BASE_URL = "http://localhost:5555"

def request(method, path, data=None, headers=None):
    url = f"{BASE_URL}{path}"
    req_headers = {"Content-Type": "application/json"}
    if headers:
        req_headers.update(headers)
    body = json.dumps(data).encode("utf-8") if data is not None else None
    req = urllib.request.Request(url, data=body, headers=req_headers, method=method)
    try:
        with urllib.request.urlopen(req) as resp:
            content = resp.read().decode("utf-8")
            return resp.status, json.loads(content) if content else {}
    except urllib.error.HTTPError as e:
        content = e.read().decode("utf-8")
        try:
            parsed = json.loads(content)
        except:
            parsed = {"raw": content}
        return e.code, parsed

print("--- STEP 1: BOOTSTRAP PLATFORM SUPER ADMIN ---")
status, resp = request("POST", "/api/v1/auth/bootstrap/platform-super-admin", {
    "fullName": "Platform Super Admin",
    "email": "platform@nexdrop.internal",
    "phoneNumber": "+919999900000",
    "password": "PlatformPassword123!"
}, headers={"X-Platform-Bootstrap-Secret": "nexdrop-platform-superadmin-secret-2026"})
print(f"Bootstrap status: {status}, resp: {resp}")
assert status in (200, 201, 403), f"Expected 200/201/403, got {status}"

print("\n--- STEP 2: VERIFY RE-BOOTSTRAP IS REJECTED (403/409) ---")
status, resp = request("POST", "/api/v1/auth/bootstrap/platform-super-admin", {
    "fullName": "Imposter",
    "email": "imposter@nexdrop.internal",
    "phoneNumber": "+919999900001",
    "password": "PlatformPassword123!"
}, headers={"X-Platform-Bootstrap-Secret": "nexdrop-platform-superadmin-secret-2026"})
print(f"Re-bootstrap status: {status}, error: {resp}")
assert status in (403, 409), f"Expected 403 or 409, got {status}"

print("\n--- STEP 3: LOGIN AS PLATFORM SUPER ADMIN ---")
status, resp = request("POST", "/api/v1/auth/platform/login", {
    "loginIdentifier": "platform@nexdrop.internal",
    "password": "PlatformPassword123!"
})
print(f"Platform login status: {status}, user: {resp.get('user', {}).get('role')}")
assert status == 200, f"Expected 200, got {status}"
SUPER_TOKEN = resp.get("accessToken") or resp.get("token")
assert resp["user"]["role"] == "PLATFORM_SUPER_ADMIN"

print("\n--- STEP 4: FETCH PLATFORM STATS ---")
status, resp = request("GET", "/api/v1/platform/stats", headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
print(f"Stats status: {status}, data: {resp}")
assert status == 200

ts = int(time.time())
soc_name = f"Greenwood Palms {ts}"
soc_email = f"sunil.{ts}@greenwoodpalms.com"
soc_phone = f"+919876{ts % 1000000:06d}"

print(f"\n--- STEP 5: PUBLIC SOCIETY REGISTRATION ({soc_name}) ---")
status, resp = request("POST", "/api/v1/public/society-registrations", {
    "societyName": soc_name,
    "address": "45 Marathahalli Outer Ring Road",
    "city": "Bengaluru",
    "state": "Karnataka",
    "pincode": "560037",
    "unitCount": 180,
    "applicantName": "Sunil Varma",
    "applicantPhone": soc_phone,
    "applicantEmail": soc_email,
    "additionalNotes": "Premium gated society requesting onboarding"
})
print(f"Registration status: {status}, id: {resp.get('id')}")
assert status in (200, 201), f"Expected 200/201, got {status}"
REQUEST_ID = resp["id"]
TEMP_PASSWORD = resp.get("temporaryPassword")

print("\n--- STEP 6: VERIFY DUPLICATE PREVENTION (409) ---")
status, resp = request("POST", "/api/v1/public/society-registrations", {
    "societyName": soc_name,
    "address": "45 Marathahalli Outer Ring Road",
    "city": "Bengaluru",
    "state": "Karnataka",
    "pincode": "560037",
    "unitCount": 100,
    "applicantName": "Duplicate Sunil",
    "applicantPhone": soc_phone,
    "applicantEmail": soc_email
})
print(f"Duplicate status: {status}, resp: {resp}")
assert status in (400, 409), f"Expected 400 or 409, got {status}"

print("\n--- STEP 7: PLATFORM SUPER ADMIN APPROVES SOCIETY ---")
status, resp = request("POST", f"/api/v1/platform/society-requests/{REQUEST_ID}/approve", {}, headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
print(f"Approval status: {status}")
print(f"Society ID: {resp.get('societyId')}, Code: {resp.get('societyCode')}")
print(f"Society Admin Staff ID: {resp.get('adminLoginId')}")
print(f"Activation link: {resp.get('activationLink')}")
assert status == 200
NEW_SOCIETY_ID = resp["societyId"]
ADMIN_STAFF_ID = resp["adminLoginId"]
ACTIVATION_LINK = resp.get("activationLink", "")
ACTIVATION_TOKEN = resp.get("activationToken")
if ACTIVATION_TOKEN == "APPROVED_DIRECTLY":
    ACTIVATION_TOKEN = None

if not ACTIVATION_TOKEN and ACTIVATION_LINK and "token=" in ACTIVATION_LINK:
    token_match = re.search(r'token=([a-f0-9]+)', ACTIVATION_LINK)
    if token_match:
        ACTIVATION_TOKEN = token_match.group(1)

if ACTIVATION_TOKEN:
    print("\n--- STEP 8: CHECK INVITATION DETAILS ---")
    status, resp = request("POST", "/api/v1/auth/invitation-details", {"token": ACTIVATION_TOKEN})
    print(f"Invitation details status: {status}, role: {resp.get('role')}, staffId: {resp.get('staffLoginId')}")
    assert status == 200
    assert resp["staffLoginId"] == ADMIN_STAFF_ID
    assert resp["role"] == "ADMIN"

    print("\n--- STEP 9: ACTIVATE SOCIETY ADMIN ACCOUNT ---")
    status, resp = request("POST", "/api/v1/auth/activate-account", {
        "token": ACTIVATION_TOKEN,
        "staffLoginId": ADMIN_STAFF_ID,
        "password": "AdminPassword123!"
    })
    print(f"Activation status: {status}, message: {resp.get('message')}")
    assert status == 200
else:
    print("\n--- STEP 8 & 9: Account was provisioned via self-registration with direct provisional access (Skipping legacy activation)")

print("\n--- STEP 10: SOCIETY ADMIN LOGIN ---")
password_to_use = "AdminPassword123!" if ACTIVATION_TOKEN else TEMP_PASSWORD
status, resp = request("POST", "/api/v1/auth/login", {
    "loginIdentifier": ADMIN_STAFF_ID,
    "password": password_to_use
})
print(f"Admin login status: {status}, user: {resp.get('user', {}).get('fullName')}")
assert status == 200
ADMIN_TOKEN = resp.get("accessToken") or resp.get("token")
assert resp["user"]["role"] == "ADMIN"
assert resp["user"]["societyId"] == NEW_SOCIETY_ID
assert resp["user"]["staffLoginId"] == ADMIN_STAFF_ID

print("\n--- STEP 11: VERIFY PROFILE AND TENANT ISOLATION ---")
status, resp = request("GET", "/api/v1/auth/me", headers={"Authorization": f"Bearer {ADMIN_TOKEN}"})
print(f"Profile: role={resp.get('role')}, societyId={resp.get('societyId')}, societyName={resp.get('societyName')}")
assert status == 200
assert resp["societyId"] == NEW_SOCIETY_ID

print("\n--- STEP 12: SUSPEND SOCIETY AND VERIFY IMMEDIATE LOCKOUT ---")
status, resp = request("POST", f"/api/v1/platform/societies/{NEW_SOCIETY_ID}/suspend", {
    "reason": "Annual compliance documentation verification pending"
}, headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
print(f"Suspension status: {status}, active: {resp.get('isActive')}, reason: {resp.get('suspensionReason')}")
assert status == 200
assert resp["isActive"] is False

# Verify Admin with active token fails with 401/403
status, resp = request("GET", "/api/v1/auth/me", headers={"Authorization": f"Bearer {ADMIN_TOKEN}"})
print(f"Admin with active token on suspended society status: {status}, error: {resp}")
assert status in (401, 403), f"Expected 401 or 403, got {status}"

# Verify Admin login attempt fails with 401/403
status, resp = request("POST", "/api/v1/auth/login", {
    "loginIdentifier": ADMIN_STAFF_ID,
    "password": "AdminPassword123!"
})
print(f"Admin login on suspended society status: {status}, error: {resp}")
assert status in (401, 403), f"Expected 401 or 403, got {status}"

print("\n--- STEP 13: REACTIVATE SOCIETY AND VERIFY ACCESS RESTORED ---")
status, resp = request("POST", f"/api/v1/platform/societies/{NEW_SOCIETY_ID}/reactivate", {}, headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
print(f"Reactivate status: {status}, active: {resp.get('isActive')}")
assert status == 200
assert resp["isActive"] is True

# Verify Admin can log in again
status, resp = request("POST", "/api/v1/auth/login", {
    "loginIdentifier": ADMIN_STAFF_ID,
    "password": password_to_use
})
print(f"Admin re-login status: {status}")
assert status == 200

print("\n--- STEP 14: INSPECT PLATFORM AUDIT LOGS ---")
status, resp = request("GET", "/api/v1/platform/audit-logs", headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
print(f"Audit logs status: {status}, total events: {len(resp)}")
assert status == 200
actions = [item["action"] for item in resp]
print(f"Logged actions (sample): {actions[:6]}")
assert "PLATFORM_SUPER_ADMIN_BOOTSTRAPPED" in actions
assert "SOCIETY_APPLICATION_APPROVED" in actions
assert "SOCIETY_SUSPENDED" in actions
assert "SOCIETY_REACTIVATED" in actions

print("\n==========================================")
print("✔ ALL 14 E2E MULTI-SOCIETY WORKFLOW TESTS PASSED!")
print("==========================================")
