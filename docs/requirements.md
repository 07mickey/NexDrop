# Requirements

This document outlines the functional and non-functional requirements for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!NOTE]
> **Status Legend:**
> - `[VERIFIED]` Implemented, tested, and confirmed operational.
> - `[PLANNED]` Agreed target capability for upcoming development.
> - `[PROPOSED / TBD]` Under review; values or rules not yet finalized.

---

## 1. Feature Status Summary

Currently, **0 features are implemented or verified**. All items listed below represent planned capabilities or proposed targets.

| Capability Area | Target Phase | Implementation Status |
| :--- | :--- | :--- |
| Expected Parcel Pre-Registration | MVP | `[PLANNED]` |
| Delivery Restriction Tagging (Standard / Open-Box / Customer-Only) | MVP | `[PLANNED]` |
| Courier OTP Delegation (Encrypted, One-Time Access) | MVP | `[PLANNED]` |
| Reception Physical Intake & Condition Logging | MVP | `[PLANNED]` |
| Parcel Photograph & Label Attachment | MVP | `[PLANNED]` |
| Real-time Resident Notifications (Intake, OTP Access, Delivery) | MVP | `[PLANNED]` |
| Delivery Slot Scheduling & Capacity Protection | MVP | `[PLANNED]` |
| Apartment Delivery Staff Assignment & Manifest | MVP | `[PLANNED]` |
| Separate NexDrop Handover OTP Verification | MVP | `[PLANNED]` |
| Self-Pickup from Reception Option | MVP | `[PLANNED]` |
| Full Custody Audit History & Logging | MVP | `[PLANNED]` |
| Smart Physical Locker Integration | Post-MVP | `[PROPOSED / TBD]` |
| Third-Party Courier Webhook Auto-Sync | Post-MVP | `[PROPOSED / TBD]` |

---

## 2. Functional Requirements (FR)

### FR-01: Expected Parcel Registration
- `[PLANNED]` Residents can register an expected delivery prior to arrival by providing courier name (e.g. Amazon, Flipkart, FedEx), tracking/AWB number, vendor, parcel description, and expected date.
- `[PLANNED]` Residents must specify delivery restrictions:
  - `STANDARD`: Reception staff is authorized to receive, inspect, and store.
  - `OPEN_BOX`: Courier requires package inspection on delivery. Reception is **not** authorized to accept; resident must attend in person.
  - `CUSTOMER_ONLY`: High-value or restricted shipment requiring resident personal presence. Reception cannot accept.

### FR-02: Courier OTP Delegation & Security
- `[PLANNED]` Residents can delegate an incoming courier delivery OTP **only if** the courier service permits third-party or gate reception drop.
- `[PLANNED]` Courier OTPs must be stored encrypted at rest using strong encryption (AES-256).
- `[PLANNED]` Reception staff can view the decrypted courier OTP at most **one time** per authorization.
- `[PLANNED]` When staff accesses a courier OTP, the system must immediately log:
  - The unique staff member ID who accessed it.
  - The precise timestamp of access.
  - The IP / terminal identifier.
- `[PLANNED]` The system must immediately dispatch a high-priority alert to the resident notifying them that their courier OTP has been accessed by reception staff.
- `[PLANNED]` **Crucial Invariant**: Accessing or viewing a courier OTP is **strictly forbidden** from being recorded as proof of delivery. Proof of delivery requires physical parcel arrival and reception confirmation.

### FR-03: Reception Physical Parcel Intake
- `[PLANNED]` Reception staff logs the physical arrival of packages by scanning or entering the tracking/barcode number.
- `[PLANNED]` If an expected parcel record exists, the intake automatically matches and updates its status to `RECEIVED_AT_RECEPTION`.
- `[PLANNED]` If an unscheduled parcel arrives for a registered apartment unit, staff can perform an on-the-spot intake, linking it to the resident unit.
- `[PLANNED]` Staff must record package physical condition: `INTACT`, `TORN`, `CRUSHED`, `TAMPERED`, or `LEAKING`.
- `[PLANNED]` Staff must capture and attach at least one photograph of the physical parcel showing label and exterior condition.
- `[PLANNED]` Staff assigns a physical holding location (e.g., Rack B, Bin 14).
- `[PLANNED]` System automatically triggers a "Parcel Arrived" notification to the resident with photo and condition report.

### FR-04: Delivery Slot Scheduling & Capacity Protection
- `[PLANNED]` Once a parcel is logged at reception, the resident can choose:
  - **Scheduled Doorstep Delivery**: Select an available evening or weekend delivery slot.
  - **Self-Pickup**: Collect directly from the reception desk during operating hours.
- `[PLANNED]` Delivery slots have defined capacity limits (e.g., maximum 15 parcel deliveries per 30-minute runner slot).
- `[PLANNED]` The system must prevent overbooking through strict concurrency control (database row-level locks or transactional optimistic locking).

### FR-05: Doorstep Delivery & Handover OTP
- `[PLANNED]` Scheduled parcels are bundled into a run manifest assigned to authorized internal apartment delivery staff (runners).
- `[PLANNED]` When a parcel is dispatched on a doorstep run, the system generates a distinct, secure **NexDrop Handover OTP** accessible only to the resident.
- `[PLANNED]` This handover OTP is completely separate and independent from any third-party courier OTP.
- `[PLANNED]` The runner must enter the resident's NexDrop handover OTP (or scan resident's dynamic QR code) at the doorstep.
- `[PLANNED]` Successful verification transitions parcel status to `DELIVERED_TO_DOORSTEP`.
- `[APPROVED MVP]` **Handover OTP Expiration Lifecycle Policy**:
  - **Rule A (Future Slot)**: If the scheduled delivery slot end time is in the future, OTP expiration equals the scheduled slot end time (`slot.date + slot.endTime`).
  - **Rule B (Past Slot / Grace Period)**: If the scheduled delivery slot end time has already elapsed (e.g. late delivery run), OTP expiration equals `current generation time + 2 hours` as the approved grace period.
  - **Rule C (Slotless Booking / Self-Pickup)**: If no booking slot exists, OTP expiration equals `current generation time + 24 hours`.
  - **Rule D (Explicit Expiry)**: If an authorized operation explicitly supplies a requested expiry, that requested timestamp is preserved.
  - **Security Lockout & Terminal Restrictions**: OTP verification is locked after 3 consecutive failed attempts (HTTP 423). Locked OTPs cannot be regenerated by residents (supervisor override by `RECEPTION` or `ADMIN` required). OTPs cannot be generated or regenerated for bookings in terminal statuses (`CANCELLED`, `COMPLETED`, `FAILED`). Expired OTPs are rejected with HTTP 410 Gone.

### FR-06: Custody History & Audit Trail
- `[PLANNED]` The system maintains an immutable audit log of every lifecycle state transition:
  `EXPECTED` $\rightarrow$ `RECEIVED_AT_RECEPTION` $\rightarrow$ `SCHEDULED_FOR_DELIVERY` $\rightarrow$ `OUT_FOR_DOORSTEP_DELIVERY` $\rightarrow$ `DELIVERED_TO_DOORSTEP` (or `COLLECTED_AT_RECEPTION`).
- `[PLANNED]` Every state change records the actor ID, timestamp, and notes.

---

## 3. Non-Functional Requirements (NFR)

### NFR-01: Security & Confidentiality
- `[PLANNED]` All resident courier OTPs must be encrypted at rest using AES-256 with securely managed keys.
- `[PLANNED]` Role-Based Access Control (RBAC) enforced with Spring Security (`ROLE_RESIDENT`, `ROLE_RECEPTION`, `ROLE_RUNNER`, `ROLE_ADMIN`).
- `[PLANNED]` Courier OTPs must never appear in server application logs, unauthenticated API responses, or error traces.

### NFR-02: Concurrency & Booking Integrity
- `[PLANNED]` Delivery slot reservation must be strictly atomic to guarantee slot capacity limits are never breached during peak reservation hours.

### NFR-03: Performance & Responsiveness
- `[PROPOSED / TBD]` API response time for barcode lookup and intake processing under 300 ms at the 95th percentile.
- `[PROPOSED / TBD]` Notification dispatch latency under 3 seconds from intake event trigger.

### NFR-04: Reliability & Data Integrity
- `[PLANNED]` MySQL database transactions must maintain ACID properties across parcel intake, photo metadata recording, and slot booking.
- `[PLANNED]` Soft deletes and immutable event logging ensure zero data loss during disputes.
