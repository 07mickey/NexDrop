# Security Policy & Guidelines

This document details the security principles, risk mitigations, encryption standards, and role-based access rules governing **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Threat Model & Mitigations

| Threat | Impact | Mitigation Strategy |
| :--- | :--- | :--- |
| **Unauthorized Courier OTP Reading** | Staff or intruder intercepts delivery OTP without resident knowledge | AES-256-GCM authenticated encryption at rest; strict one-time access operation bound to staff identity; instant notification dispatched to resident upon initial access; full audit logging. |
| **Lost OTP from Network Disconnection** | Courier stuck at gate if staff device loses connection during view | Client-supplied `Idempotency-Key` (persisted as SHA-256 hash) allows a short recovery window (`[PROPOSED]`) strictly for the same authenticated staff member. |
| **Recovery Abuse by Third Parties** | Another staff member intercepts an open recovery window | Recovery endpoint strictly verifies `staff_id == first_accessed_by_staff_id` and matches `idempotency_key_hash`; requests from other users return HTTP 409 Conflict. |
| **False Delivery Claims by Couriers** | Courier leaves without physically delivering parcel after obtaining OTP | **Core Invariant**: Courier OTP viewing is never proof of delivery. Custody only transfers upon physical reception intake. |
| **Internal Package Theft or Tampering** | Package stolen or opened while in reception holding | Intake photo requirement; condition evaluation (`INTACT`, `TORN`, `CRUSHED`, `TAMPERED`, `LEAKING`); recorded holding rack locations; immutable append-only audit trail (`parcel_history`). |
| **Doorstep / Self-Pickup Impersonation** | Package handed to wrong neighbor or unauthorized person | Unified NexDrop Handover OTP (independent of courier OTP) generated at booking, salted/hashed in `handover_otps`, and verified from resident at doorstep or reception desk. |
| **Handover OTP Brute Force** | Attacker attempts to guess resident's handover OTP | Handover OTP verification locked after 3 consecutive failed attempts (`max_attempts = 3`), complemented by rate limiting on verification endpoints. |
| **Slot Overbooking / Race Conditions** | Excessive delivery demand overwhelming runners | Atomic database updates on apartment-visit slots (`UPDATE delivery_slots ... WHERE booked_count < capacity_limit`) ensuring strict capacity enforcement. |
| **Cross-Society Data Leakage** | Staff or resident in Society A accesses records of Society B | Multi-tenant isolation enforced via Spring Security filters and database composite foreign keys (`(building_id, society_id)`, `(unit_id, society_id)`, `(assignment_id, society_id)`). |

---

## 2. Courier OTP Encryption, Expiry & Controlled Recovery Protocol

### 2.1 The Three Expiry Boundaries
To prevent confusion across systems and stakeholders, NexDrop distinguishes three distinct validity concepts:
1. **External Courier OTP Validity**: Governed solely by the external e-commerce merchant or carrier (Amazon, Flipkart, etc.). NexDrop has no external API integration to detect third-party expiration. NexDrop **never** invents arbitrary courier expiry timeouts.
2. **NexDrop Resident Authorisation Validity**: Controlled directly by the resident. Remains valid while `status = 'PENDING'` or during an open recovery window; terminates when consumed, explicitly revoked, or atomically superseded by reauthorization.
3. **One-Time Access Recovery Window `[PROPOSED]`**: A short, bounded internal window (`first_accessed_at + 60s` `[PROPOSED]`), strictly bound to the authenticated staff ID and hashed idempotency key, protecting against mobile network packet drops.

### 2.2 Authenticated Encryption at Rest (AES-256-GCM)
- Plain courier OTP values are encrypted using **AES-256-GCM** (Galois/Counter Mode).
- **Nonce/IV**: A fresh, cryptographically secure 12-byte random IV (`SecureRandom`) is generated for every encryption event and stored in `initialization_vector`. Nonces are never reused.
- **Authentication Tag**: A 16-byte (128-bit) GCM authentication tag is generated and stored in `auth_tag` to verify ciphertext integrity.
- **Key Versioning**: Stored with `key_version` to support zero-downtime key rotation. Master keys reside strictly in environment variables (`NEXDROP_SECURITY_OTP_KEY`), never in the database or Git repository.

### 2.3 Single-Active Invariant & Active Parcel ID Resolution
- Table `courier_otp_delegations` enforces:
  ```sql
  UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)
  ```
- **The Core Rule**: An old delegation must **not** become inactive for database uniqueness purposes while its recovery window is still open, unless the old recovery operation is atomically invalidated!
- **State Transitions & Invariant Boundaries**:
  - While a delegation is `PENDING`, `active_parcel_id = parcel_id`.
  - When accessed at the gate, `status` becomes `ACCESSED`, `first_accessed_by_staff_id = :staffId`, and `recovery_expires_at = NOW() + INTERVAL 60 SECOND`. **`active_parcel_id` remains equal to `parcel_id` throughout the open recovery window.**
  - When physical reception intake is confirmed (or when the recovery window expires naturally), `active_parcel_id` is updated to `NULL`.
  - **Resident Reauthorization**: If a resident submits a new OTP while an older delegation is `PENDING` or in an open recovery window, a single ACID transaction atomically:
    1. Sets the older delegation's `status = 'REVOKED'`, `recovery_expires_at = CURRENT_TIMESTAMP` (immediately invalidating any open recovery operation), and `active_parcel_id = NULL`.
    2. Inserts the new delegation with `active_parcel_id = parcel_id` and `status = 'PENDING'`.
  - This eliminates any concurrency race conditions while preserving full historical records.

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
  - Requests from any other staff member, with mismatched keys, or after the recovery window expires return `HTTP 409 Conflict` and log `REJECTED_ALREADY_ACCESSED` or `REJECTED_UNAUTHORIZED_STAFF`.

### 2.5 Strict Invariant: Never Proof of Delivery
- Accessing or viewing a courier OTP does **not** transition parcel status to received or delivered. Physical receipt confirmation by reception staff in `parcel_intakes` is mandatory.

---

## 3. Handover OTP Security (Doorstep & Self-Pickup)

- **Unified Credential**: The same NexDrop Handover OTP is used for both doorstep delivery and reception self-pickup (eliminating separate digital claim passes in the MVP).
- **Generation & Storage**:
  - 6-digit numeric passcode generated via cryptographically secure `SecureRandom`.
  - Stored strictly as a salted cryptographic hash (BCrypt) in `handover_otps(otp_hash)`.
- **Scope & Invariant**:
  - **The OTP verifies the recipient's identity for that handover stop; it does NOT automatically mark all parcels as delivered.**
  - Individual parcel outcomes are recorded in `booking_parcels` and `delivery_attempts`.
- **Lockout & Rate Limiting**:
  - Attempt counter (`attempts_count`) tracks failed entries.
  - Permanently locked (`status = 'LOCKED'`) upon reaching 3 failed attempts (`max_attempts = 3`).
  - Verification endpoints enforce rate limiting to protect against automated timing and brute-force attacks.

---

## 4. Role-Based Access Control (RBAC) Matrix

| Operation | `ROLE_RESIDENT` | `ROLE_RECEPTION` | `ROLE_RUNNER` | `ROLE_ADMIN` |
| :--- | :---: | :---: | :---: | :---: |
| Register Expected Parcel | Yes (Own Unit) | No | No | Yes |
| Delegate Courier OTP | Yes (Own Parcel) | No | No | No |
| View Decrypted Courier OTP | No | Yes (Idempotent Recovery) | No | Yes (Audit Only) |
| Physical Parcel Intake & Photos | No | Yes | No | Yes |
| Schedule Multi-Parcel Booking | Yes (Own Unit) | No | No | Yes |
| Confirm Direct Delivery | Yes (Own Parcel) | No | No | No |
| Assign Runner to Delivery Run | No | Yes | No | Yes |
| View Assigned Run Manifest | No | No | Yes (Assigned) | Yes |
| Verify Handover OTP (Door / Desk) | No | Yes (Self-Pickup) | Yes (Doorstep) | Yes |
| Log Delivery Attempt / Outcomes | No | No | Yes | Yes |
| Return Parcel to Reception Storage | No | Yes | Yes | Yes |
| Manage Slots & Capacities | No | No | No | Yes |
| View Security Audit Logs | No | No | No | Yes |

---

## 5. Intake Photograph & File Validation

- Only valid image MIME types (`image/jpeg`, `image/png`, `image/webp`) are accepted for parcel condition photos.
- Maximum upload size per photo: 5 MB.
- Magic byte validation prevents executable or script file uploads disguised as images.
- Photo files are stored in a dedicated local asset directory with non-executable permissions (`chmod 644`).
- Relative paths and SHA-256 integrity checksums are persisted in `parcel_photos`.

---

## 6. Audit Logging & Privacy Hygiene

- **Sensitive Data Redaction**: Plaintext courier OTPs, handover passcodes, and resident passwords must **never** be written to application logs (`info`, `debug`, or `error`) or error responses.
- **Privacy-Conscious Logging**: System avoids collecting terminal IP addresses unless strictly justified by a documented security requirement and retention policy. Audit logs rely on authenticated `staff_id`, `terminal_device_id`, timestamp, and `idempotency_key_hash`.
- **Append-Only Audit Trails**:
  - `parcel_history`: Immutable log of every status transition, reason, and acting user.
  - `otp_access_logs`: Immutable log of every OTP viewing attempt and idempotent retry.
  - `delivery_attempts`: Immutable log of every doorstep delivery visit and partial delivery outcome, explicitly referencing `assignment_id`.
