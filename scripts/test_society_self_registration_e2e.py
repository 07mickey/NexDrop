#!/usr/bin/env python3
"""
NEXDROP — SOCIETY SELF-REGISTRATION, IMMEDIATE ADMIN ACCESS & PLATFORM OWNER OVERSIGHT
Automated End-to-End Verification Script
"""

import json
import urllib.request
import urllib.error
import sys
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
        except Exception:
            parsed = {"raw": content}
        return e.code, parsed

def main():
    print("======================================================================")
    print("NEXDROP — SELF-REGISTRATION & PLATFORM REVIEW E2E VERIFICATION")
    print("======================================================================")

    # 1. Login as Platform Super Admin
    print("\n[PHASE 1] Authenticating as Platform Super Admin...")
    status, resp = request("POST", "/api/v1/auth/platform/login", {
        "loginIdentifier": "platform@nexdrop.internal",
        "password": "PlatformPassword123!"
    })
    if status != 200:
        # Try bootstrap first if not already bootstrapped
        request("POST", "/api/v1/auth/bootstrap/platform-super-admin", {
            "fullName": "Platform Super Admin",
            "email": "platform@nexdrop.internal",
            "phoneNumber": "+919999900000",
            "password": "PlatformPassword123!"
        }, headers={"X-Platform-Bootstrap-Secret": "nexdrop-platform-superadmin-secret-2026"})
        status, resp = request("POST", "/api/v1/auth/platform/login", {
            "loginIdentifier": "platform@nexdrop.internal",
            "password": "PlatformPassword123!"
        })
    assert status == 200, f"Failed to login as Platform Super Admin: {resp}"
    SUPER_TOKEN = resp.get("accessToken") or resp.get("token")
    print(f"✔ Platform Super Admin logged in successfully (Role: {resp.get('user', {}).get('role')})")

    # 2. Public Society Self-Registration
    ts = int(time.time())
    soc_name = f"Skyline Residency {ts}"
    soc_phone = f"+919{ts % 1000000000:09d}"
    soc_email = f"admin.{ts}@skylineresidency.in"

    print(f"\n[PHASE 2] Submitting Public Self-Registration for '{soc_name}'...")
    reg_payload = {
        "societyName": soc_name,
        "address": "Tower 4, Electronic City Phase 1",
        "city": "Bengaluru",
        "state": "Karnataka",
        "pincode": "560100",
        "unitCount": 240,
        "applicantName": "Kavita Rao",
        "applicantPhone": soc_phone,
        "applicantEmail": soc_email,
        "additionalNotes": "High-rise residential society with 240 units"
    }
    status, reg_resp = request("POST", "/api/v1/public/society-registrations", reg_payload)
    print(f"Status: {status}")
    print(f"Response: {json.dumps(reg_resp, indent=2)}")
    assert status in (200, 201), f"Expected 200/201, got {status}: {reg_resp}"

    soc_id = reg_resp.get("societyId")
    soc_code = reg_resp.get("societyCode")
    soc_status = reg_resp.get("societyStatus")
    admin_login_id = reg_resp.get("adminLoginId")
    temp_password = reg_resp.get("temporaryPassword")
    must_change = reg_resp.get("mustChangePassword")

    assert soc_id is not None, "Missing societyId"
    assert soc_code is not None, "Missing societyCode"
    assert soc_status == "PENDING_REVIEW", f"Expected PENDING_REVIEW, got {soc_status}"
    assert admin_login_id and admin_login_id.startswith("ADM-"), f"Invalid adminLoginId: {admin_login_id}"
    assert temp_password is not None and len(temp_password) >= 12, "Invalid temporary password"
    assert must_change is True, "mustChangePassword must be True"
    print(f"✔ Society provisioned in PENDING_REVIEW status: ID={soc_id}, Code={soc_code}")
    print(f"✔ Admin account provisioned: StaffID={admin_login_id}, TempPassword={temp_password[:4]}****")

    # 3. Immediate Society Admin Login while PENDING_REVIEW
    print("\n[PHASE 3] Immediate Society Admin Login using temporary credentials...")
    status, login_resp = request("POST", "/api/v1/auth/login", {
        "loginIdentifier": admin_login_id,
        "password": temp_password
    })
    print(f"Login status: {status}")
    assert status == 200, f"Admin login failed: {login_resp}"
    admin_token = login_resp.get("accessToken") or login_resp.get("token")
    user_info = login_resp.get("user", {})
    assert user_info.get("role") == "ADMIN", f"Expected ADMIN role, got {user_info.get('role')}"
    assert user_info.get("societyId") == soc_id, "Society ID mismatch"
    assert user_info.get("staffLoginId") == admin_login_id, "Staff Login ID mismatch"
    print(f"✔ Admin authenticated immediately while society is PENDING_REVIEW")

    # 4. Check /auth/me Profile flags
    print("\n[PHASE 4] Checking User Profile flags via /api/v1/auth/me...")
    status, me_resp = request("GET", "/api/v1/auth/me", headers={"Authorization": f"Bearer {admin_token}"})
    print(f"Profile: mustChangePassword={me_resp.get('mustChangePassword')}, societyStatus={me_resp.get('societyStatus')}")
    assert status == 200
    assert me_resp.get("mustChangePassword") is True, "Profile must reflect mustChangePassword=true"
    assert me_resp.get("societyStatus") == "PENDING_REVIEW", "Profile must reflect societyStatus=PENDING_REVIEW"
    print("✔ Profile flags accurately returned")

    # 5. Admin Changes Temporary Password
    print("\n[PHASE 5] Society Admin changes temporary password...")
    new_password = "PermanentAdminPass2026!"
    status, chg_resp = request("POST", "/api/v1/auth/staff/change-password", {
        "currentPassword": temp_password,
        "newPassword": new_password
    }, headers={"Authorization": f"Bearer {admin_token}"})
    print(f"Password change status: {status}, resp: {chg_resp}")
    assert status == 200, f"Password change failed: {chg_resp}"

    # Verify old password no longer works
    status, old_login_resp = request("POST", "/api/v1/auth/login", {
        "loginIdentifier": admin_login_id,
        "password": temp_password
    })
    assert status in (400, 401), f"Expected 401 for old password, got {status}"
    print("✔ Old temporary password invalid")

    # Login with new permanent password immediately (no artificial delay required)
    status, new_login_resp = request("POST", "/api/v1/auth/login", {
        "loginIdentifier": admin_login_id,
        "password": new_password
    })
    assert status == 200, f"Login with new password failed: {new_login_resp}"
    admin_token = new_login_resp.get("accessToken") or new_login_resp.get("token")
    print("✔ Logged in with new permanent password")

    # Verify mustChangePassword is now False
    status, me_resp = request("GET", "/api/v1/auth/me", headers={"Authorization": f"Bearer {admin_token}"})
    print(f"Me check status: {status}, response: {me_resp}")
    assert me_resp.get("mustChangePassword") is False, f"mustChangePassword must be false after change, got: {me_resp.get('mustChangePassword')}"
    print("✔ Profile mustChangePassword updated to false")

    # 6. Platform Owner Oversight: View pending societies
    print("\n[PHASE 6] Platform Owner inspecting societies by status...")
    status, pending_socs = request("GET", "/api/v1/platform/societies?status=PENDING_REVIEW", headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
    assert status == 200
    found = any(s.get("id") == soc_id and s.get("status") == "PENDING_REVIEW" for s in pending_socs)
    assert found, f"Newly registered society {soc_id} not found in PENDING_REVIEW list"
    print(f"✔ Society {soc_id} found in Platform Owner PENDING_REVIEW list ({len(pending_socs)} total pending)")

    # 7. Platform Owner Approves the Society
    print(f"\n[PHASE 7] Platform Owner approving society ID {soc_id}...")
    status, app_resp = request("POST", f"/api/v1/platform/societies/{soc_id}/approve", {}, headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
    print(f"Approve status: {status}, resp: {app_resp}")
    assert status == 200, f"Approval failed: {app_resp}"
    assert app_resp.get("status") == "APPROVED", f"Expected APPROVED, got {app_resp.get('status')}"
    print(f"✔ Society approved: status={app_resp.get('status')}, approvedAt={app_resp.get('approvedAt')}")

    # 8. Society Admin Continues Uninterrupted Access with same credentials
    print("\n[PHASE 8] Verifying Society Admin uninterrupted access post-approval...")
    status, me_resp = request("GET", "/api/v1/auth/me", headers={"Authorization": f"Bearer {admin_token}"})
    assert status == 200
    assert me_resp.get("societyStatus") == "APPROVED", f"Expected societyStatus APPROVED, got {me_resp.get('societyStatus')}"
    print("✔ Society Admin retains uninterrupted access with status updated to APPROVED")

    # 9. Verify Rejection Flow on another society
    print("\n[PHASE 9] Verifying Rejection Workflow on a second test society...")
    ts2 = ts + 1
    soc2_name = f"Rejected Residency {ts2}"
    status, reg2_resp = request("POST", "/api/v1/public/society-registrations", {
        "societyName": soc2_name,
        "address": "Bannur Road",
        "city": "Mysuru",
        "state": "Karnataka",
        "pincode": "570028",
        "unitCount": 50,
        "applicantName": "Ramesh Kumar",
        "applicantPhone": f"+919{ts2 % 1000000000:09d}",
        "applicantEmail": f"ramesh.{ts2}@rejectedresidency.in"
    })
    assert status in (200, 201)
    soc2_id = reg2_resp["societyId"]
    admin2_id = reg2_resp["adminLoginId"]
    temp2_pass = reg2_resp["temporaryPassword"]

    # Reject society with mandatory reason
    rejection_reason = "Incomplete RERA building registration documentation"
    status, rej_resp = request("POST", f"/api/v1/platform/societies/{soc2_id}/reject", {
        "reason": rejection_reason
    }, headers={"Authorization": f"Bearer {SUPER_TOKEN}"})
    print(f"Rejection status: {status}, response: {rej_resp}")
    assert status == 200
    assert rej_resp.get("status") == "REJECTED"
    assert rej_resp.get("rejectionReason") == rejection_reason

    # Verify admin is immediately blocked from logging in
    status, rej_login = request("POST", "/api/v1/auth/login", {
        "loginIdentifier": admin2_id,
        "password": temp2_pass
    })
    print(f"Login attempt on rejected society status: {status}, response: {rej_login}")
    assert status in (401, 403), f"Expected 401 or 403 for rejected society login, got {status}"
    print("✔ Rejected society admin is immediately blocked from logging in")

    print("\n======================================================================")
    print("✔ ALL 9 VERIFICATION PHASES PASSED WITH 100% SUCCESS!")
    print("======================================================================")

if __name__ == "__main__":
    main()
