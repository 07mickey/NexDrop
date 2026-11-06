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

- **Database Engine**: Requires a running MySQL 8.0+ database instance with InnoDB support for transactional locking, composite foreign key integrity, and row-level locking.
- **Database Migrations**: Managed via Flyway (`ACCEPTED` in ADR-010).
- **Notification Gateway `[TBD]`**: Depends on an external Push / SMS provider (e.g., Firebase Cloud Messaging, Twilio) for real-time resident alerts.
- **Java Runtime**: Requires JDK 21+ on the server host or deployment environment.

---

## 3. Approved Architectural Baselines vs Unresolved Decisions

### 3.1 Approved Architectural Baselines
- **MVP User Identity**: One user account belongs strictly to one society. Multiple resident accounts can belong to the same apartment flat. Phone numbers are unique within a society (`UNIQUE(society_id, phone_number)`). Global multi-society identity is deferred.
- **Distinct Booking Types**:
  - `DOORSTEP_DELIVERY`: Requires a delivery slot and consumes 1 apartment-visit unit from slot capacity.
  - `SELF_PICKUP`: Leaves `slot_id = NULL` and does **not** consume delivery slot capacity.
- **Booking Creation Idempotency**: Scoped to resident and society (`uk_booking_resident_idempotency`). Replaying identical payloads returns the original booking with zero capacity impact; modified payloads return `HTTP 409 Conflict`.
- **Composite Integrity Constraints**: Database physically guarantees that:
  - Bundled parcels match the booking's exact society AND apartment flat (`booking_parcels` FK to `(id, society_id, unit_id)` on both tables).
  - Delivery assignment belongs to the referenced booking (`(booking_id, society_id)`) with runner candidate key `(id, booking_id, runner_id, society_id)`.
  - Delivery attempt references an assignment of that exact booking and runner (`(assignment_id, booking_id, runner_id, society_id)`).
  - Booking parcels enforces that active pointers match parcel ID via `chk_booking_parcel_active`.
- **Handover OTP History**: Multiple historical records per booking preserved; at most one active OTP enforced via `UNIQUE KEY uk_active_handover_otp (active_booking_id)`.
- **Direct Courier Delivery**: For `OPEN_BOX` and `CUSTOMER_ONLY` shipments, reception must not accept. Resident confirms direct receipt (`DELIVERED_DIRECT_RESIDENT_CONFIRMED`). Removed unsupported assumption of mandatory government ID.
- **Migration Framework**: Flyway accepted for versioned SQL migrations (`src/main/resources/db/migration/V1__initial_schema.sql`).

### 3.2 Unresolved Decisions (Marked TBD)
1. **Self-Pickup Scheduling Requirements `[TBD]`**:
   - *Open Decision*: Whether self-pickup requires scheduling a specific reception desk time window or operates as walk-in during reception desk hours.
2. **One-Time Access Recovery Window Duration `[PROPOSED]`**:
   - *Proposed Value*: 60 seconds from initial access (`first_accessed_at + 60s`).
   - *Scope*: Bounded strictly to the authenticated staff ID and SHA-256 hashed idempotency key.
3. **Parcel Condition Photo Retention Window `[TBD]`**:
   - *Proposed Value*: 30 days post-delivery before purging binary images.
   - *Open Decision*: Society legal liability vs server storage cost policy.

---

## 4. MVP Exclusions

The following capabilities are deliberately excluded from the initial MVP scope:
- Automated integration with smart electronic physical parcel locker hardware.
- Third-party courier webhook integrations (automated tracking sync via Amazon or FedEx APIs).
- Digital claim pass QR scanning for self-pickup (reception uses standard Handover OTP).
- Global cross-society user identity federation (deferred until multi-society requirements arise).
- Automated barcode OCR parsing from photos (staff manually enters tracking number if barcode scanner fails).
- Handling Cash on Delivery (COD) cash collection or card swipe at reception.
- Dynamic route optimization for apartment runners across multiple towers.

---

## 5. Known Risks

- **Courier Refusal of Delegated OTP**: Certain couriers have strict policies requiring physical customer presence. In such cases, reception cannot accept the delivery, and the resident must be summoned for direct acceptance.
- **Incorrect Tracking Registration**: If a resident enters an incorrect tracking number, automatic matching during reception barcode scan will fail, requiring staff to perform manual unit lookups.
- **Misplaced Packages in Holding Area**: Incorrect physical shelf tagging by reception staff could delay internal runners during doorstep dispatch.
