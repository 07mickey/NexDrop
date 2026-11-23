# Security Policy & Guidelines

This document details the security principles, risk mitigations, encryption standards, and role-based access rules governing **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Threat Model & Mitigations

| Threat | Impact | Mitigation Strategy |
| :--- | :--- | :--- |
| **Unauthorized Courier OTP Reading** | Staff or intruder intercepts delivery OTP without resident knowledge | AES-256-GCM authenticated encryption at rest; strict one-time access operation bound to staff identity; instant notification dispatched to resident upon initial access; full audit logging. |
| **Lost OTP from Network Disconnection** | Courier stuck at gate if staff device loses connection during view | Client-supplied `Idempotency-Key` (persisted as SHA-256 hash) allows a short recovery window (`[PROPOSED]`) strictly for the same authenticated staff member. |
| **Duplicate Booking / Replay Attacks** | Network hiccups cause resident booking to execute multiple times, consuming slot capacity | Resident-scoped booking idempotency with SHA-256 `idempotency_key_hash` and `request_payload_hash`. Isolated transaction boundary (`REQUIRES_NEW`) ensures failed duplicate-key attempts roll back completely, and a fresh boundary returns the original booking without re-decrementing capacity. |
| **Handover OTP Tampering or Replay** | Attacker attempts to reuse expired or regenerated handover OTPs | Handover OTP history maintains immutable past records while enforcing at most one active OTP per booking via `UNIQUE(active_booking_id)`. Regeneration marks old OTPs as `SUPERSEDED`. CHECK constraint guarantees active booking ID matches parent. |
| **Lockout Bypass via Regeneration** | Attacker triggers 3 failed attempts and attempts to reset the counter via self-service regeneration | **Anti-Bypass Rule**: If an active OTP is `LOCKED`, resident self-service regeneration is blocked; supervisor override is required to reset the lockout. |
| **Cross-Flat Parcel Hijacking** | Malicious resident bundles neighbor's parcel into their own booking | Database-level composite foreign keys in `booking_parcels` physically enforce `FOREIGN KEY (booking_id, society_id, unit_id)` and `(parcel_id, society_id, unit_id)`. CHECK constraint `chk_booking_parcel_active` ensures active pointers match parcel ID. |
| **Cross-Parcel Photo / Intake Tampering** | Malicious staff links damage photo to wrong parcel | `parcel_photos` enforces `FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes(id, parcel_id, society_id)`. |
| **Orphaned Delivery Attempts** | Runner logs attempt against wrong booking or runner | `delivery_attempts` enforces composite constraint `(assignment_id, booking_id, runner_id, society_id) REFERENCES delivery_assignments(id, booking_id, runner_id, society_id)`. |
| **Doorstep / Self-Pickup Impersonation** | Package handed to wrong neighbor or unauthorized person | Unified NexDrop Handover OTP (independent of courier OTP) generated at booking, salted/hashed in `handover_otps`, and verified from resident at doorstep or reception desk. |
| **Handover OTP Brute Force** | Attacker attempts to guess resident's handover OTP | Handover OTP verification locked after 3 consecutive failed attempts (`max_attempts = 3`), complemented by rate limiting on verification endpoints. |
| **Slot Overbooking / Race Conditions** | Excessive delivery demand overwhelming runners | Atomic database updates on apartment-visit slots (`UPDATE delivery_slots ... WHERE booked_count < capacity_limit`) ensuring strict capacity enforcement for `DOORSTEP_DELIVERY`. |

---

## 2. Courier OTP Encryption, Expiry & Controlled Recovery Protocol

### 2.1 The Three Expiry Boundaries
1. **External Courier OTP Validity**: Governed solely by the external merchant/carrier (Amazon, Flipkart, etc.). NexDrop has no external API integration to detect third-party expiration and **never** invents arbitrary courier expiry timeouts.
2. **NexDrop Resident Authorisation Validity**: Controlled directly by the resident. Active while `status = 'PENDING'` or during an open recovery window; terminates when consumed, explicitly revoked, or atomically superseded.
3. **One-Time Access Recovery Window `[PROPOSED]`**: A short, bounded internal window (`first_accessed_at + 60s` `[PROPOSED]`), strictly bound to the authenticated staff ID and hashed idempotency key, protecting against mobile network packet drops.

### 2.2 Authenticated Encryption at Rest (AES-256-GCM)
- Plain courier OTP values are encrypted using **AES-256-GCM** (Galois/Counter Mode).
- **Nonce/IV**: A fresh, cryptographically secure 12-byte random IV (`SecureRandom`) is generated for every encryption event and stored in `initialization_vector`. Nonces are never reused.
- **Authentication Tag**: A 16-byte (128-bit) GCM authentication tag is generated and stored in `auth_tag` to verify ciphertext integrity.
- **Key Versioning**: Stored with `key_version` to support zero-downtime key rotation. Master keys reside strictly in environment variables (`NEXDROP_SECURITY_OTP_KEY`), never in the database or Git repository.

### 2.3 Single-Active Invariant & Active Parcel ID Resolution
- Table `courier_otp_delegations` enforces:
  ```sql
  UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id),
  CONSTRAINT chk_delegation_active_parcel CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
  ```
- **State Transitions & Invariant Boundaries**:
  - While a delegation is `PENDING`, `active_parcel_id = parcel_id`.
  - When accessed at the gate, `status` becomes `ACCESSED`, `first_accessed_by_staff_id = :staffId`, and `recovery_expires_at = NOW() + INTERVAL 60 SECOND`. **`active_parcel_id` remains equal to `parcel_id` throughout the open recovery window.**
  - When physical reception intake is confirmed (or when the recovery window expires naturally), `active_parcel_id` is updated to `NULL`.
  - **Resident Reauthorization**: If a resident submits a new OTP while an older delegation is `PENDING` or in an open recovery window, a single ACID transaction atomically:
    1. Sets the older delegation's `status = 'REVOKED'`, `recovery_expires_at = CURRENT_TIMESTAMP` (immediately invalidating any open recovery operation), and `active_parcel_id = NULL`.
    2. Inserts the new delegation with `active_parcel_id = parcel_id` and `status = 'PENDING'`.

### 2.4 Controlled Idempotent Recovery Protocol
- **Operation Idempotency Key**:
  1. The staff client sends a unique UUID header: `Idempotency-Key: <UUID>`.
  2. The server hashes the key before persistence: `idempotency_key_hash = SHA256(key)`.
- **First Access**:
  - If delegation is `PENDING`, server sets `status = 'ACCESSED'`, records `first_accessed_by_staff_id`, `first_accessed_at`, and `recovery_expires_at`.
  - Decrypts the OTP, logs `INITIAL_SUCCESS` in `otp_access_logs` (storing `idempotency_key_hash`), and **dispatches an instant push alert to the resident**.
- **Idempotent Recovery Retry**:
  - If a network drop occurs, the staff client retries with the same `Idempotency-Key` header and authenticated staff credentials.
  - Server verifies:
    - Delegation `status == 'ACCESSED'` and `recovery_expires_at > NOW()`.
    - Authenticated `staff_id == first_accessed_by_staff_id`.
    - `idempotency_key_hash` matches the initial operation in `otp_access_logs`.
  - If verified, the server decrypts and returns the OTP, logging `IDEMPOTENT_RETRY`.
  - **Resident Notification Rule**: The resident is notified **only on initial access**; notifications are suppressed on idempotent retries.
- **Unauthorized Retries**:
  - Requests from any other staff member, with mismatched keys, or after the recovery window expires return `HTTP 409 Conflict`.

### 2.5 Strict Invariant: Never Proof of Delivery
- Accessing or viewing a courier OTP does **not** transition parcel status to received or delivered. Physical receipt confirmation by reception staff in `parcel_intakes` is mandatory.

---

## 3. Booking Idempotency & Transaction Boundary Protection

To prevent concurrent double-booking and invalid slot consumption:
1. Every booking request must provide an `Idempotency-Key: <UUID>` header.
2. The server computes:
   - `idempotency_key_hash = SHA256(header)`
   - `request_payload_hash = SHA256(canonicalJson(payload))`
3. `delivery_bookings` enforces:
   ```sql
   UNIQUE KEY uk_booking_resident_idempotency (society_id, resident_id, idempotency_key_hash)
   ```
4. **Spring Transaction Boundary Separation**:
   - The booking insertion attempt executes within an isolated transaction boundary (`REQUIRES_NEW`).
   - If a duplicate key race occurs, the failed transaction rolls back completely (including any speculative slot capacity decrement).
   - An outer service catches the exception and executes a read-only query in a fresh transaction boundary to evaluate payload hashes.
   - Matching payload hash returns the existing booking with `HTTP 200 OK`; mismatched payload hash returns `HTTP 409 Conflict`.

---

## 4. Handover OTP Security, Lifecycle History & Anti-Bypass Rules

- **Unified Credential**: The same NexDrop Handover OTP is used for both doorstep delivery and reception self-pickup.
- **History & Single-Active Guarantee**:
  - `handover_otps` maintains full historical records of past OTPs, attempt counters, and verification logs.
  - Enforces at most one active OTP per booking and ensures active reference matches primary parent:
    ```sql
    UNIQUE KEY uk_active_handover_otp (active_booking_id),
    CONSTRAINT chk_handover_active_booking CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)
    ```
- **Anti-Bypass Lockout Rule**:
  - If an active OTP is locked due to 3 failed attempts (`status = 'LOCKED'`), resident self-service regeneration is prohibited. Resetting a locked OTP requires supervisor authorization recorded in audit logs.
- **Terminal States & Expiration Policy**:
  - Once an OTP transitions to `VERIFIED`, `EXPIRED`, `LOCKED`, or `SUPERSEDED`, it permanently loses its active status (`active_booking_id = NULL`) and cannot revert to `ACTIVE`.
  - **Expiration Resolution Policy**:
    - **Rule A (Future Slot)**: `expires_at = slot.slotDate + slot.endTime` when the slot window is in the future.
    - **Rule B (Past Slot / Grace Period)**: `expires_at = NOW() + 2 hours` when the slot has elapsed (approved grace period for delayed runs).
    - **Rule C (Slotless Booking)**: `expires_at = NOW() + 24 hours` for self-pickup bookings with no slot.
    - **Rule D (Explicit Expiry)**: Preserves explicitly requested expiry if passed by authorized internal callers.
  - Rejection with HTTP 410 Gone occurs if `expires_at < NOW()`. Terminal bookings (`CANCELLED`, `COMPLETED`, `FAILED`) reject OTP generation.
- **Generation & Hashing**:
  - 6-digit numeric passcode generated via cryptographically secure `SecureRandom`.
  - Stored strictly as a salted cryptographic hash (BCrypt) in `handover_otps(otp_hash)`.
- **Scope & Invariant**:
  - **The OTP verifies the recipient's identity for that handover stop; it does NOT automatically mark all parcels as delivered.**
  - Individual parcel outcomes are recorded in `booking_parcels` and `delivery_attempts`.

---

## 5. Role-Based Access Control (RBAC) Matrix

| Operation | `ROLE_RESIDENT` | `ROLE_RECEPTION` | `ROLE_RUNNER` | `ROLE_ADMIN` |
| :--- | :---: | :---: | :---: | :---: |
| Register Expected Parcel | Yes (Own Unit) | No | No | Yes |
| Delegate Courier OTP | Yes (Own Parcel) | No | No | No |
| View Decrypted Courier OTP | No | Yes (Idempotent Recovery) | No | Yes (Audit Only) |
| Physical Parcel Intake & Photos | No | Yes | No | Yes |
| Create Delivery Booking | Yes (Own Unit) | No | No | Yes |
| Confirm Direct Delivery | Yes (Own Parcel) | No | No | No |
| Assign Runner to Delivery Run | No | Yes | No | Yes |
| View Assigned Run Manifest | No | No | Yes (Assigned) | Yes |
| Verify Handover OTP (Door / Desk) | No | Yes (Self-Pickup) | Yes (Doorstep) | Yes |
| Log Delivery Attempt / Outcomes | No | No | Yes | Yes |
| Reset Locked Handover OTP | No | Yes (Supervisor) | No | Yes |
| Return Parcel to Reception Storage | No | Yes | Yes | Yes |
| Manage Slots & Capacities | No | No | No | Yes |
| View Security Audit Logs | No | No | No | Yes |

---

## 6. Audit Logging & Privacy Hygiene

- **Sensitive Data Redaction**: Plaintext courier OTPs, handover passcodes, and resident passwords must **never** be written to application logs (`info`, `debug`, or `error`) or error responses.
- **Privacy-Conscious Logging**: System avoids collecting terminal IP addresses unless strictly justified by a documented security requirement and retention policy. Audit logs rely on authenticated `staff_id`, `terminal_device_id`, timestamp, and `idempotency_key_hash`.
- **Append-Only Audit Trails**:
  - `parcel_history`: Immutable log of every status transition, reason, and acting user.
  - `otp_access_logs`: Immutable log of every OTP viewing attempt and idempotent retry, tied to exact parcel and delegation.
  - `delivery_attempts`: Immutable log of every doorstep delivery visit and partial delivery outcome, explicitly referencing `assignment_id`.
