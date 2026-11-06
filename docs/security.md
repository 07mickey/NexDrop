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

1. **Encryption at Rest**:
   - When a resident delegates a courier OTP, the plain value is encrypted using **AES-256-GCM** (Galois/Counter Mode) with an authenticated Initialization Vector (IV).
   - Encryption keys are managed via secure environment variables or vault configuration, never committed to source control.
2. **Strict One-Time Retrieval**:
   - The database maintains an `is_accessed` boolean flag and an `accessed_at` timestamp.
   - Decryption is permitted exactly once. Subsequent attempts return an HTTP 409 Conflict.
3. **Mandatory Access Audit & Notification**:
   - When decrypted, the system synchronously records the staff user ID, terminal IP, and timestamp in `courier_otp_delegations` and `parcel_audit_events`.
   - The notification service immediately pushes an alert to the resident: *"Your Amazon courier OTP was accessed by Reception Staff [Name] at [Time]"*.
4. **Never Proof of Delivery**:
   - Accessing or viewing a courier OTP does **not** mark a package as delivered. Physical receipt confirmation by reception staff is mandatory.

---

## 3. Doorstep Handover OTP Security

- Completely separate and isolated from any third-party courier OTP.
- Generated automatically when a parcel is dispatched on a runner delivery run.
- Stored as a cryptographic hash (BCrypt) in `parcel_deliveries`.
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
