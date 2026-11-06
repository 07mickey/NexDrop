# Limitations & Assumptions

This document maintains a transparent record of known technical limitations, external dependencies, unverified assumptions, MVP exclusions, and known risks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Known Technical Limitations

- **Manual Tracking Entry**: In the MVP, residents manually input tracking numbers and courier details. Automated scraping or email inbox parsing is not supported.
- **Local Photo Storage Constraints**: Parcel intake photographs are initially stored on a local filesystem directory. A distributed asset storage solution will be required as photo volume grows.
- **Single-Zone Slot Scheduling**: The MVP assigns delivery runners to building-wide slots without dynamic floor-by-floor route optimization.
- **No Official Courier Webhook Integration**: NexDrop has no direct electronic integration with external couriers (Amazon, Flipkart, etc.). Courier arrival, OTP usage, and direct deliveries rely on human interaction and resident/staff confirmations.

---

## 2. External Dependencies

- **Database Engine**: Requires a running MySQL 8.0+ database instance with InnoDB support for transactional locking and foreign key integrity.
- **Notification Gateway `[TBD]`**: Depends on an external Push / SMS provider (e.g., Firebase Cloud Messaging, Twilio) for real-time resident alerts.
- **Java Runtime**: Requires JDK 21+ on the server host or deployment environment.

---

## 3. Unresolved Decisions & Working Assumptions (Marked TBD)

> [!WARNING]
> The following items are working assumptions and open business questions that must **not** be treated as confirmed facts until validated through field testing and explicit stakeholder approval.

### 3.1 Unresolved Business Decisions (Marked TBD)
1. **Self-Pickup Slot Scheduling Requirements `[TBD]`**:
   - *Status*: The unified NexDrop Handover OTP has been approved for self-pickup verification (eliminating the digital claim pass).
   - *Open Decision*: Whether self-pickup requires scheduling a specific desk pickup time window or operates as walk-in during reception desk hours.
2. **One-Time Access Recovery Window Duration `[PROPOSED]`**:
   - *Proposed Value*: 60 seconds from initial access (`first_accessed_at + 60s`).
   - *Scope*: Bounded strictly to the authenticated staff ID and SHA-256 hashed idempotency key.
3. **Parcel Condition Photo Retention Window `[TBD]`**:
   - *Proposed Value*: 30 days post-delivery before purging binary images.
   - *Open Decision*: Society legal liability vs server storage cost policy.

### 3.2 Approved Architectural Baselines (Resolved in Review)
- **Unified Handover OTP**: One NexDrop Handover OTP per doorstep booking stop (and self-pickup). Verifies recipient identity without automatically marking all parcels delivered. Item-level outcomes recorded individually in `booking_parcels`.
- **Apartment-Visit Slot Capacity**: Capacity is strictly measured in **apartment visits / bookings**. Configurable per slot and society (no assumed 15–20 visits).
- **Direct Courier Delivery**: For `OPEN_BOX` and `CUSTOMER_ONLY` shipments, reception must not accept. Resident confirms direct receipt (`DELIVERED_DIRECT_RESIDENT_CONFIRMED`). Removed unsupported assumption of mandatory government ID.
- **Resident Login Identifier**: Mobile phone number is the primary login identifier; email is optional. Scoped per society `(society_id, phone_number)` to support multi-society residency without constraint conflicts. Supports multiple occupants per flat.
- **Courier OTP Expiry**: NexDrop does not invent courier expiry periods. Authorisation remains active while pending or in an open recovery window, terminating upon intake, revocation, or reauthorization.

---

## 4. MVP Exclusions

The following capabilities are deliberately excluded from the initial MVP scope:
- Automated integration with smart electronic physical parcel locker hardware.
- Third-party courier webhook integrations (automated tracking sync via Amazon or FedEx APIs).
- Digital claim pass QR scanning for self-pickup (reception uses standard Handover OTP).
- Automated barcode OCR parsing from photos (staff manually enters tracking number if barcode scanner fails).
- Handling Cash on Delivery (COD) cash collection or card swipe at reception.
- Dynamic route optimization for apartment runners across multiple towers.

---

## 5. Known Risks

- **Courier Refusal of Delegated OTP**: Certain couriers have strict policies requiring physical customer presence. In such cases, reception cannot accept the delivery, and the resident must be summoned for direct acceptance.
- **Incorrect Tracking Registration**: If a resident enters an incorrect tracking number, automatic matching during reception barcode scan will fail, requiring staff to perform manual unit lookups.
- **Misplaced Packages in Holding Area**: Incorrect physical shelf tagging by reception staff could delay internal runners during doorstep dispatch.
