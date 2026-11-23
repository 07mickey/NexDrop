# NEXDROP — CURRENT PROJECT STATE

Refer to [.gsd/STATE.md](file://.gsd/STATE.md) for the full canonical project state snapshot.

**Milestone:** NEXDROP: Final Project-Wide Audit and Stabilization  
**Final Project Status:** **COMPLETE, AUDITED & FULLY STABILIZED**  
**Workflow Implementation Status:** **100% COMPLETE & EVIDENCE-VERIFIED**  
**Design Foundation:** **Untitled.pdf 49-Page Master Blueprint & Midnight Evergreen Theme**  
**Brand Palette Applied:**
- **Warm Cream (`#F5F0E5`)**: Dominant background canvas across all pages
- **Olive Green (`#687447`)**: Primary brand and interaction colour (buttons, active tabs, links)
- **Deep Olive (`#414B32`)**: Strong visual emphasis, top navigation, sidebar, hero cards
- **Sage Olive (`#A3A77A`)**: Supporting surfaces, subtle depth, secondary badges
- **Soft Sand (`#E5DDC9`)**: Supporting surfaces, card borders, table dividers
- **White (`#FFFFFF`)**: High-contrast card surfaces and readable text
- **Charcoal (`#302F27`)**: Display headings, dark accents, 3D complex ground plane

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
