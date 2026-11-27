# NEXDROP — CURRENT PROJECT STATE

Refer to [.gsd/STATE.md](.gsd/STATE.md) for the full canonical project state snapshot.

**Milestone:** NEXDROP: Final Technical Problem Resolution & Stabilization
**Final Project Status:** **COMPLETE, STABILIZED, REGRESSION-VERIFIED & AUDITED**
**Workflow Implementation Status:** **100% COMPLETE & EVIDENCE-VERIFIED**
**Design Foundation:** **Midnight Evergreen Theme, Watermelon Motion Architecture & 13 Audited Portals**
**Platform Owner Portal:** **CENTRALIZED COMMAND CENTRE FULLY OPERATIONAL**
**Backend & Multi-Tenant Security:** **344 MAVEN TESTS: 310 PASSED, 34 MYSQL-GATED TESTS SKIPPED IN DEFAULT RUN (0 FAILURES / ERRORS); 34 LIVE MYSQL INTEGRATION TESTS PASSED (100%)**
**Authentication & Security:** **DETERMINISTIC CRYPTOGRAPHIC PASSWORD-FINGERPRINT JWT INVALIDATION VERIFIED**

---

## 0. Technical Stabilization & JWT Invalidation Architecture

1. **Sub-Second Password Invalidation Boundary Issue Resolved**:
   - **Root Cause**: MySQL `DATETIME(0)` rounds timestamps $\ge 500\text{ ms}$ up to the next integer second ($T+1$), while JWT standard `iat` truncates timestamps down to integer epoch seconds ($T$). In sub-second login-then-change-password sequences, this created an artificial window where a freshly issued token with `iat == T` could be rejected if compared against an invalidation timestamp stored as $T+1$, or conversely where same-second tokens could not be distinguished by timestamp comparison alone.
   - **Deterministic Cryptographic Resolution**: Implemented a password fingerprint claim (`"pwd"`) in all issued JWT tokens, computed as a 16-hex-character SHA-256 digest of the user's BCrypt password hash.
   - **Zero-Latency Invalidation**: In `JwtAuthenticationFilter`, incoming tokens are validated against `principal.passwordFingerprint().equals(jwtTokenService.computeFingerprint(user.getPasswordHash()))`. When a password is changed or reset, the BCrypt hash changes immediately, rendering all previously issued tokens invalid across all devices in 0 milliseconds without time-rounding or clock-skew vulnerabilities.
   - **Defense-in-Depth**: Retained `tokenInvalidatedAt` comparison with explicit `.truncatedTo(ChronoUnit.SECONDS)` normalization in `AuthService` and `AdminMonitoringService` for staff deactivation, role revocation, and society suspension.
   - **Verification**: Created `JwtTokenInvalidationDeterministicTest` with 6 dedicated test cases covering all 8 boundary scenarios. All 6 passed. Removed artificial `time.sleep(1.2)` from `scripts/test_society_self_registration_e2e.py`. Both E2E suites passed seamlessly.

2. **Test Suites & Verification Metrics**:
   - **Maven Default Test Run**: 344 tests executed (310 passed, 0 failures, 0 errors, 34 skipped).
   - **MySQL 8.4 LTS Live Integration Suite**: 34 tests executed against live MySQL 8.4 container (`nexdrop_test` schema on port 3307): 34 passed (100% pass rate).
   - **Flyway Clean Migration Suite**: V1 through V12 verified from clean schema state.
   - **End-to-End Test Automation**:
     - `test_society_self_registration_e2e.py`: 9 phases passed (Exit Code 0).
     - `test_platform_e2e.py`: 14 phases passed (Exit Code 0).

---

## 1. NexDrop Platform Owner Command Centre Delivered

1. **Platform Owner Dashboard & Live Aggregations**:
   - Live metrics across all societies: Total Societies, Active Societies, Suspended Societies, Pending Onboarding Applications, Total Society Admins, Total Registered Residents, Total Staff Accounts, Total Parcels Registered, Received at Reception, Assigned to Runners, Completed Deliveries, Open Support Tickets, and Critical Unresolved Issues.
   - Real-time Platform Audit Log feed showing actors, action codes, target entities, IP addresses, and timestamps.
   - Zero mock or hardcoded statistics; 100% backed by relational MySQL aggregations.

2. **Society Management & Governance**:
   - Complete directory of all registered societies with status filtering (Active, Pending, Suspended) and search.
   - Detailed inspection drawer: Overview, Staff & Admin roster, Usage Telemetry, and Support history.
   - Society suspension with mandatory compliance reason: immediately invalidates existing JWT access and prevents logins for all tenant users.
   - Instant society reactivation restoring full access without data loss.

3. **Administrator Access & Provisioning**:
   - Automated `ADM-XXXX` login identifier generation upon society application approval.
   - Cryptographically secure single-use activation invitation token (SHA-256 hashed, 24-72h expiry).
   - Platform Owner single-use password reset initiation with human-friendly code generation and expiring reset links.
   - Staff activation and reset lifecycle verified with strict tenant isolation.

4. **Central Support Desk & Issue Management (`/platform/support` & `/admin/support`)**:
   - **Society Admin Portal (`/admin/support`)**: Ticket submission (`ISS-XXXX`), categorisation, priority rating, attachment handling, conversation thread, and ticket reopening.
   - **Platform Support Desk (`/platform/support`)**: Multi-society filtering by priority/status/society, thread inspection, public responses, and private internal investigation notes.
   - **Strict Privacy Invariant Verified**: Internal investigation notes are strictly isolated on the backend and filtered out from Society Admin queries; validated in both unit tests and live browser CDP runs.
   - Lifecycle transitions: `OPEN` -> `IN_PROGRESS` -> `WAITING_FOR_RESPONSE` -> `RESOLVED` -> `CLOSED`.

5. **Empirical Verification & E2E Validation**:
   - **Integration Test Suites**: `SupportIssueIntegrationTest` (1/1 passed) and `PlatformOwnerCommandCentreIntegrationTest` (5/5 passed).
   - **Multi-Society Backend E2E Suite (`scripts/test_platform_e2e.py`)**: 14/14 tests passed (100% success).
   - **Browser E2E CDP Script (`scripts/verify_platform_owner_command_centre.mjs`)**: 6/6 stages passed with full visual screenshot artifacts.
   - **Flyway Database Migration**: V10 applied cleanly to MySQL 8.4 schema history.

**Backend Status:** **ONLINE & VERIFIED (`http://localhost:8080`), as checked on November 25, 2026**
**Dev Proxy Status:** **ONLINE & VERIFIED (`http://localhost:5555`), as checked on November 25, 2026**
**Verified On:** November 25, 2026

---

## 1. UI Motion System & Watermelon UI Integration Delivered

1. **Centralized Motion Tokens (`tokens.css`)**:
   - Durations: `--nd-motion-duration-fast: 140ms`, `--nd-motion-duration-normal: 200ms`, `--nd-motion-duration-slow: 260ms`, `--nd-motion-duration-deliberate: 320ms`.
   - Easing: `--nd-ease-default: cubic-bezier(0.16, 1, 0.3, 1)`, `--nd-ease-out: cubic-bezier(0, 0, 0.2, 1)`, `--nd-ease-spring: cubic-bezier(0.34, 1.35, 0.64, 1)` (Watermelon UI spring curve).
   - Offsets: `--nd-motion-slide-y: 8px`, `--nd-motion-slide-x: 12px`.

2. **Universal Motion Stylesheet (`motion.css`)**:
   - Imported into `components.css` to govern all pages without duplicate overrides.
   - Comprehensive `@media (prefers-reduced-motion: reduce)` rules dropping animations to `0.001ms` / `none` for WCAG 2.1 AAA accessibility.
   - Keyframe animations: `ndFadeIn`, `ndFadeInScale`, `ndSlideUpFade`, `ndShimmer`, `ndSpinnerRotate`, `ndPulseRing`, `ndModalSpringIn`, `ndModalBackdropFadeIn`, `ndToastProgress`.
   - Modals: Backdrop blur (`backdrop-filter: blur(4px)`), spring scale entrance (`scale(0.95) translateY(14px)` to `scale(1) translateY(0)`), closing fade-out (`.is-closing`).
   - Skeletons: Shimmering placeholders (`.nd-skeleton`, `.nd-skeleton-text`, `.nd-skeleton-title`, `.nd-skeleton-avatar`, `.nd-skeleton-btn`) replacing static text while loading.
   - Buttons: Active pressed scale (`scale(0.98)`), loading spinners (`.is-loading`), disabled double-submit prevention.
   - Mobile: Sliding navigation drawer with backdrop click dismissal and smooth ease-spring transitions.

3. **Motion Controller (`motion.js`)**:
   - `openModal(modalOrId)`: Spring entrance, body scroll lock, initial element focus, auto-binds Escape key dismissal.
   - `closeModal(modalOrId)`: Smooth spring exit transition with reflow-safe timeout cleanup.
   - `setButtonLoading(btn, isLoading, loadingText)`: Injects spinner, disables button, prevents double-clicks, and restores state on completion.
   - `showToast(message, type, duration)`: Accessible notifications with semantic icons and duration progress bars.
   - `initGlobalMotion()`: Automatically binds backdrop clicks for all modal overlays and sets up mobile responsive drawer toggling.

4. **Multi-Role Portal Integrations Verified**:
   - **Resident**: Skeletons during ledger fetches in `resident/parcels.html`; button loading in `resident/pre-register.html`; timeline modal transitions in `resident/requests.html`.
   - **Reception**: Skeletons during directory queries in `reception/parcels.html`; spring entrance on OTP reveal modal dialog; button loading in `reception/receive-parcel.html`.
   - **Runner**: Shimmer skeletons in `delivery/assignments.html` and `delivery/history.html`; active pressed button states.
   - **Admin**: Staff management modals (`#inviteModal`, `#oneTimeLinkModal`, `#resetModal`) animated via `openModal`/`closeModal`; parcel lifecycle modal in `admin/parcels.html`; reassignment modal in `admin/assignments.html`.
   - **Platform Super Admin**: Multi-society metrics and registration approval modals.

5. **Empirical Verification**:
   - Full automated browser CDP test script (`scripts/verify_ui_motion_audit.mjs`) verified tokens, reduced motion, all 4 role portals, and mobile viewports.
   - 5 high-resolution audit screenshots captured in artifact directory.
   - Full Maven backend test suite passed: **330/330 tests passing (100% success)**.

**Backend Status:** **ONLINE & VERIFIED (`http://localhost:8080`), as checked on November 24, 2026**
**Dev Proxy Status:** **ONLINE & VERIFIED (`http://localhost:5555`), as checked on November 24, 2026**
**Verified On:** November 24, 2026

**Resident Parcel Request & One-Time OTP Workflow Delivered:**
1. **Resident Parcel Request with OTP Toggle**:
   - Pre-registration form in `resident/pre-register.html` allows specifying courier partner, description, optional tracking code, expected date, delivery instructions, and "OTP required: Yes / No" toggle.
   - When Yes: Encrypted at rest using AES-256-GCM (`AesGcmCryptoService`). Plaintext OTP is never exposed in regular parcel listings or APIs.
   - When No: Direct front desk intake permitted without OTP authorization workflow.
2. **Initial One-Time Reveal (Direct Reception Access Without Prior Approval)**:
   - Initial reveal is immediately available to authenticated reception staff on delivery arrival without requiring an initial access request or resident approval.
   - Reception staff clicks `👁 Reveal OTP (One-Time)` in `reception/parcels.html` or `reception/receive-parcel.html`.
   - Backend authenticates receptionist, verifies society tenancy, and atomically consumes the parcel's initial reveal entitlement directly in the database (`UPDATE parcels SET initial_reveal_consumed = true WHERE id = :parcelId AND initial_reveal_consumed = false`).
   - OTP is decrypted via AES-256-GCM and returned ephemerally in a temporary modal.
   - Resident immediately receives an automated notification: `"Reception staff [staff name] viewed your delivery OTP at [timestamp]."`.
   - Initial reveal is permanently consumed; repeated calls are strictly rejected (HTTP 400 Bad Request / 409 Conflict).
3. **Subsequent Reveal Requires Resident Approval**:
   - Once the initial reveal is consumed, the status transitions to `INITIAL_CONSUMED` / `CONSUMED`.
   - Reception cannot reveal the OTP directly; the UI displays `✓ OTP Already Viewed` with a `Request Access Again` button.
   - Clicking `Request Access Again` creates a new repeat authorization request in `REQUESTED` status, triggering a resident approval banner on `resident/parcels.html`.
   - Resident must explicitly click `Approve` (granting a single-use 15-minute window) before reception can reveal the OTP again.
   - Each subsequent reveal consumes the individual grant atomically.
4. **Security Hardening & Access Control Verified**:
   - **Role Boundaries**: Endpoints strictly enforced for `UserRole.RECEPTION`. Administrators cannot silently reveal delivery OTPs (least-privilege principle).
   - **Staff Identity Pinning**: Repeat authorization grants are strictly bound to the requesting receptionist; another receptionist cannot reveal a grant approved for someone else (HTTP 403 Forbidden).
   - **NULL Expiry Bypass Prevention**: Fixed `ParcelOtpAuthorization.isExpired()` to evaluate `expiresAt == null` as expired (`true`).
   - **Atomic Transaction & Decryption Rollback**: Decryption failure rolls back database consumption so entitlements/grants are not lost due to transient errors.
   - **Legacy OTP Isolation**: Pre-registered resident parcel OTPs cannot be queried or recovered via commercial courier delegation endpoints (`CourierOtpDelegationController`).
5. **Database Migrations & Flyway Validation (`V4` & `V5`)**:
   - `V4__parcel_otp_authorization.sql`: AES-256-GCM columns on `parcels`, `parcel_otp_authorizations` table, and append-only `parcel_otp_authorization_history` audit table.
   - `V5__initial_reveal_entitlement.sql`: Added `initial_reveal_consumed`, `initial_revealed_at`, `initial_revealed_by_staff_id`, and composite foreign key `fk_parcels_initial_revealed_staff` to `parcels`.
   - Dedicated `FlywayCleanMigrationVerificationTest` executed against clean MySQL 8.4 database (`nexdrop_clean_test`): clean schema, migrated all 5 scripts (V1 through V5) from scratch, validated checksums and foreign keys with 100% success.
6. **Empirical Verification**:
   - 15 automated unit/integration/concurrency tests in `ParcelOtpAuthorizationIntegrationTest` (100% passing).
   - Atomic concurrency verified using multi-threaded `CountDownLatch` (exactly 1 thread succeeds on initial reveal, remaining 3 fail safely).
   - Live MySQL integration tests passed: `MySqlParcelIntegrationVerificationTest`, `MySqlParcelManagementIntegrationVerificationTest`, and `FlywayCleanMigrationVerificationTest` (8/8 passing).
   - 8 live browser E2E workflow screenshots captured with headless Chrome via CDP.
7. **Brand & Logo Alignment**:
   - Primary Logo Color: Midnight Evergreen (`#0B2418`) on light card surfaces; Warm Cream (`#F5F0E5`) on dark surfaces.
   - "SINCE 2026" removed from all production logo assets.
8. **Project-Wide Stabilization & Comprehensive Audit**:
   - **Test Suite Pass Rate**: **286/286 unit/integration tests passing (100%)** + **8/8 live MySQL 8.4 database tests passing (100%)**.
   - **Inter-Test Isolation Fixed**: Resolved in-memory `LoginRateLimiter` cache accumulation and dynamic `societyId` resolution across test suites.
   - **SSE Decision**: **KEEP**. Evaluated as high-value, robust, lightweight (native Spring `SseEmitter`), with 13/13 passing tests and clean browser polling fallback.
   - **Security Audit**: All role boundaries, IDOR protections, AES-256-GCM encryption, single-use OTP reveal invariants, and composite society tenancy verified.

**Public Shareable Link:** `https://started-celebs-inner-northern.trycloudflare.com/index.html`  
**Backend Status:** **ONLINE & VERIFIED (`http://localhost:8080`)**  
**Reverse Proxy & Dev Server:** **ONLINE (`http://localhost:5555`)**  
**Verified On:** November 23, 2026  
