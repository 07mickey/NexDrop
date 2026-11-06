# Security Policy & Guidelines

This document details the security principles, risk mitigations, encryption standards, and role-based access rules governing **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Threat Model & Mitigations

| Threat | Impact | Mitigation Strategy |
| :--- | :--- | :--- |
| **Unauthorized Courier OTP Reading** | Staff or intruder intercepts delivery OTP without resident knowledge | AES-256-GCM encryption at rest; strict one-time read enforcement; instant notification dispatched to resident upon access; full audit logging. |
| **False Delivery Claims by Couriers** | Courier leaves without physically delivering parcel after obtaining OTP | **Core Invariant**: Courier OTP viewing is never proof of delivery. Custody only transfers upon physical reception intake and condition assessment. |
| **Internal Package Theft or Tampering** | Package stolen or opened while in reception holding | Intake photo requirement; condition evaluation (`INTACT`, `TORN`, `LEAKING`); recorded holding rack locations; immutable audit logs of all staff interactions. |
| **Doorstep Delivery Impersonation** | Package handed to wrong neighbor or unauthorized person | Dedicated NexDrop Handover OTP (independent of courier OTP) generated at dispatch and required from resident at the doorstep. |
| **Slot Overbooking / Race Conditions** | Excessive delivery demand overwhelming runners | Atomic database updates (`UPDATE delivery_slots ... WHERE booked_count < capacity_limit`) ensuring strict capacity enforcement. |
| **Credential & Privilege Escalation** | Reception staff acting as resident or vice versa | Spring Security Role-Based Access Control (RBAC) enforced on every endpoint (`@PreAuthorize`). |

---

## 2. Courier OTP Encryption & One-Time Access Protocol

1. **Authenticated Encryption at Rest (AES-256-GCM)**:
   - When a resident delegates a courier OTP, the plain value is encrypted using **AES-256-GCM** (Galois/Counter Mode).
   - **Nonce/IV**: A fresh, cryptographically secure 12-byte random IV (`SecureRandom`) is generated for every encryption event and stored in `initialization_vector`. Nonces are never reused.
   - **Authentication Tag**: A 16-byte (128-bit) GCM authentication tag is generated and stored in `auth_tag` to verify ciphertext integrity and protect against bit-flipping attacks.
   - **Key Versioning**: Stored with `key_version` to support zero-downtime key rotation. Master keys reside strictly in environment variables (`NEXDROP_SECURITY_OTP_KEY`), never in the database or Git repository.
2. **Strict One-Time Retrieval & Atomic State Mutation**:
   - The database maintains an `access_count` and `status` (`PENDING` $\rightarrow$ `ACCESSED`).
   - Atomic conditional SQL (`UPDATE courier_otp_delegations SET status = 'ACCESSED', access_count = access_count + 1 WHERE id = :id AND status = 'PENDING' AND access_count = 0`) guarantees that concurrent requests cannot double-read the decrypted OTP.
   - Subsequent view attempts are rejected with `HTTP 409 Conflict`.
3. **Disconnection Recovery Window (60-Second Recovery Session)**:
   - *Operational Scenario*: If a staff member's device loses cellular/Wi-Fi connection immediately after the server consumes the one-time read but before rendering the OTP, the courier would be stuck.
   - *Mitigation*: Upon first successful decryption, the server issues a temporary **60-second recovery token**, storing its hash in `recovery_token_hash` with `recovery_expires_at = NOW() + INTERVAL 60 SECOND`.
   - The staff app can retry within this 60-second window using the recovery token without consuming a second view.
   - After 60 seconds, the recovery window permanently expires.
4. **Resident Reauthorization**:
   - If an OTP expires, is rejected by the courier, or fails to be delivered, the resident can submit a new **Reauthorization Courier OTP**. This revokes the previous delegation and creates a fresh `PENDING` record.
5. **Mandatory Access Audit & Resident Notification**:
   - When decrypted, the system synchronously logs staff user ID, terminal IP, user-agent, and timestamp in `otp_access_logs`.
   - An instant push notification is triggered to the resident: *"Your Amazon courier OTP was viewed by Reception Staff [Name] at [Timestamp]"*.
6. **Strict Invariant: Never Proof of Delivery**:
   - Accessing or viewing a courier OTP does **not** transition parcel status to received or delivered. Physical receipt confirmation by reception staff is mandatory.

---

## 3. Doorstep Handover OTP Security

- Completely separate and isolated from any third-party courier OTP.
- Generated automatically when a parcel batch is dispatched on a runner delivery run.
- Stored as a salted cryptographic hash (BCrypt) in `delivery_bookings(handover_otp_hash)`.
- Enforces an attempt counter (`otp_attempts_count`): locked after 3 consecutive failed attempts to prevent brute-force attacks at the door.
- Presented by the resident to the apartment runner at the door. The runner enters the code to complete delivery.

---

## 4. Role-Based Access Control (RBAC) Matrix

| Operation | `ROLE_RESIDENT` | `ROLE_RECEPTION` | `ROLE_RUNNER` | `ROLE_ADMIN` |
| :--- | :---: | :---: | :---: | :---: |
| Register Expected Parcel | Yes (Own Unit) | No | No | Yes |
| Delegate Courier OTP | Yes (Own Parcel) | No | No | No |
| View Decrypted Courier OTP | No | Yes (One-Time) | No | Yes (Audit Only) |
| Physical Parcel Intake & Photos | No | Yes | No | Yes |
| Book Delivery Slot | Yes (Own Parcel) | No | No | Yes |
| View Delivery Run Manifest | No | No | Yes (Assigned) | Yes |
| Submit Handover OTP | No | No | Yes | Yes |
| Manage Slots & Capacities | No | No | No | Yes |
| View Security Audit Logs | No | No | No | Yes |

---

## 5. Intake Photograph & File Validation

- Only valid image formats (`image/jpeg`, `image/png`, `image/webp`) are accepted for parcel condition photos.
- Maximum upload size per photo: 5 MB.
- Magic byte validation prevents executable or script file uploads disguised as images.
- Photo files are stored in a dedicated local asset directory with non-executable file permissions.

---

## 6. Audit Logging & Privacy

- All sensitive lifecycle actions emit structured events into `parcel_audit_events`.
- **Log Hygiene Rule**: Plaintext courier OTPs, handover passcodes, and resident passwords must **never** be written to application logs (`info`, `debug`, or `error`).
