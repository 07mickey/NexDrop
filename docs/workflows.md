# Workflows

This document details the step-by-step lifecycle and operational workflows in **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Parcel Pre-Registration & Delivery Restrictions Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Resident->>API: POST /api/v1/parcels/expected (trackingNo, courier, vendor, deliveryRestriction)
    API->>API: Validate restriction (STANDARD, OPEN_BOX, CUSTOMER_ONLY)
    API->>DB: Save parcel record (status = EXPECTED)
    API-->>Resident: 201 Created (Expected Parcel Registered)
```

### Steps & Restriction Handling:
1. **Registration**: When an order is placed online, the resident logs the expected shipment with tracking number, courier partner, vendor, and estimated arrival date.
2. **Delivery Restrictions**:
   - `STANDARD`: Safe for reception to accept and hold in storage racks.
   - `OPEN_BOX`: Carrier mandates that the recipient inspect/test the package contents in person (e.g. consumer electronics). Reception staff **must not** accept through the standard process.
   - `CUSTOMER_ONLY`: Carrier policy requires delivery strictly to the named recipient (e.g. high-value goods, confidential documents, personal signatures). Reception staff **must not** accept through the standard process.
3. **Direct Courier-to-Resident Delivery (Bypassing Reception)**:
   - For `OPEN_BOX` or `CUSTOMER_ONLY` shipments, reception alerts the resident upon courier arrival.
   - The resident meets the courier in person at the gate or building entrance to receive the parcel.
   - **Resident-Reported Confirmation**: NexDrop records direct receipt **only after explicit resident confirmation** in the app.
   - Status transitions to **`DELIVERED_DIRECT_RESIDENT_CONFIRMED`**.
   - NexDrop does not claim courier delivery confirmation without an official third-party courier integration.

---

## 2. Courier Arrival & Delegated Courier OTP Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Courier
    actor Reception as Reception Staff
    participant API as NexDrop API
    participant DB as MySQL Database
    participant Push as Notification Service
    actor Resident

    Courier->>Reception: Arrives at gate; requests delivery OTP
    Reception->>API: POST /api/v1/parcels/{id}/courier-otp/view (Header: Idempotency-Key: <UUID>)
    API->>API: Compute idempotency_key_hash = SHA256(key)
    API->>DB: Verify active delegation (PENDING) & staff permissions
    API->>DB: Atomically set status = ACCESSED, first_accessed_by_staff_id, recovery_expires_at = NOW + 60s
    API->>DB: Log to otp_access_logs (INITIAL_SUCCESS, idempotency_key_hash)
    API->>Push: Trigger high-priority alert to Resident (Initial access only)
    Push-->>Resident: Notification: "Staff [Name] viewed courier OTP for [Courier]"
    API-->>Reception: 200 OK (Decrypted Courier OTP)
    Reception->>Courier: Provides OTP to release courier
    Note over Reception,Courier: CRITICAL: OTP viewing is NOT physical delivery or custody!
    Reception->>API: Proceed to physical parcel intake
```

### Operational Rules:
1. **Distinction of Expiry Boundaries**:
   - *External Courier OTP Validity*: Governed solely by the merchant/courier; NexDrop has no external visibility and does not invent courier expiry periods.
   - *Resident Authorisation Validity*: Remains valid while `status = 'PENDING'` or during an active recovery window.
   - *One-Time Access Recovery Window `[PROPOSED]`*: Bounded internal window (`first_accessed_at + 60s` `[PROPOSED]`), strictly bound to the authenticated staff ID and hashed idempotency key.
2. **Idempotent Recovery for Network Drops**:
   - Client sends an `Idempotency-Key` header with staff credentials. The server computes `idempotency_key_hash = SHA256(key)` before persisting in `otp_access_logs`.
   - Viewing marks status `ACCESSED`, records `first_accessed_by_staff_id`, `first_accessed_at`, sets `recovery_expires_at = NOW + 60s`, and **dispatches an instant notification to the resident**.
   - If cellular connection drops before the OTP renders, the same staff member retries within **60 seconds** with the identical `Idempotency-Key`. The server returns the decrypted OTP and logs `IDEMPOTENT_RETRY`. **No notification is sent to the resident on retries.**
   - Retries by any other staff member, with mismatched keys, or after the window expires return `HTTP 409 Conflict`.
3. **Active Parcel ID Invariant Boundary**:
   - `active_parcel_id` remains equal to `parcel_id` while `PENDING` AND while `ACCESSED` with an open recovery window.
   - If a resident reauthorizes a new OTP, a single transaction atomically revokes the old delegation (`status = 'REVOKED'`, `recovery_expires_at = CURRENT_TIMESTAMP`, `active_parcel_id = NULL`) and creates the new delegation (`active_parcel_id = parcel_id`).
4. **Never Proof of Delivery**: Viewing an OTP does **not** transition parcel status to received or delivered. Internal building custody begins only upon physical check-in in `parcel_intakes`.

---

## 3. Physical Reception Intake & Holding Rack Assignment

```mermaid
sequenceDiagram
    autonumber
    actor Courier
    actor Reception as Reception Staff
    participant API as NexDrop API
    participant DB as MySQL Database
    participant Push as Notification Service
    actor Resident

    Courier->>Reception: Hands over physical package
    Reception->>API: POST /api/v1/parcels/{id}/intake (trackingNo, condition, photo, rackLocation)
    API->>API: Validate condition (INTACT, TORN, CRUSHED, TAMPERED, LEAKING)
    API->>DB: Insert parcel_intakes & parcel_photos
    API->>DB: Update parcel status = RECEIVED_AT_RECEPTION, holding_location = rackLocation
    API->>Push: Notify Resident with condition report and photo
    Push-->>Resident: "Parcel Arrived! Photo & condition available. Choose delivery slot."
    Reception->>Reception: Places package in assigned physical rack/bin
```

### Steps:
1. **Barcode Scan & Match**: Staff scans tracking barcode, matching it to the expected parcel record.
2. **Condition Inspection & Photograph**: Staff evaluates packaging integrity and uploads at least one photo showing the shipping label and condition.
3. **Holding Rack Assignment**: Staff tags the package with an exact physical rack ID (e.g. `RACK-3-B4`).
4. **Resident Notification**: Resident receives an instant notification with package condition, rack location, and intake photograph.
5. **Intake Event Types**: Supports both `INITIAL_RECEIPT` and `RETURN_TO_STORAGE` (used when undelivered parcels return from doorstep runs).

---

## 4. Multi-Parcel Delivery Slot Scheduling & Capacity Protection

```mermaid
sequenceDiagram
    autonumber
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Resident->>API: GET /api/v1/delivery-slots/available?date=YYYY-MM-DD
    API->>DB: Query active slots with booked_count < capacity_limit
    API-->>Resident: 200 OK (List of available slots and remaining capacity)
    Resident->>API: POST /api/v1/delivery-bookings (slotId, parcelIds: [101, 102])
    API->>DB: Begin Transaction
    API->>DB: UPDATE delivery_slots SET booked_count = booked_count + 1 WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE
    alt Slot Capacity Full (Race Condition)
        API-->>Resident: 409 Conflict ("Slot capacity reached. Choose another slot.")
    else Slot Reserved Successfully
        API->>DB: INSERT into delivery_bookings (status = CONFIRMED)
        API->>DB: Batch INSERT into booking_parcels (parcelIds, active_parcel_id = parcelId)
        API->>DB: INSERT into handover_otps (generated OTP hash, attempts = 0)
        API->>DB: UPDATE parcels SET status = SCHEDULED_FOR_DELIVERY
        API->>DB: Commit Transaction
        API-->>Resident: 201 Created (Booking Confirmed, Handover OTP issued)
    end
```

### Operational Rules:
1. **Capacity Unit**: Capacity is strictly measured in **apartment visits / bookings**. One booking bundling several parcels for the same apartment counts as **one apartment visit**.
2. **Configurable Capacity**: Slot capacity limits are configurable per slot and society (no assumed 15–20 visits).
3. **Atomic Concurrency Protection**: The capacity increment, booking creation, parcel bundling (`booking_parcels`), and handover OTP generation are executed within a single ACID transaction.
4. **Single Active Booking per Parcel**: Enforced via `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)` in `booking_parcels`.
5. **Idempotent Capacity Release**: When a booking is cancelled, `booked_count` is decremented only if booking status changes from `CONFIRMED` to `CANCELLED`, preventing double-decrement.

---

## 5. Staff Assignment, Dispatch & Doorstep Handover Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Supervisor as Reception / Supervisor
    actor Runner as Apartment Delivery Staff
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Supervisor->>API: POST /api/v1/delivery-assignments (bookingId, runnerId)
    API->>DB: Record in delivery_assignments (status = ASSIGNED)
    Runner->>API: GET /api/v1/delivery-runs/assigned-manifest
    API-->>Runner: Manifest of booking stops and parcels for assigned wing
    Runner->>API: POST /api/v1/delivery-runs/{runId}/dispatch
    API->>DB: Update parcels status = OUT_FOR_DELIVERY
    Runner->>Resident: Arrives at apartment doorstep
    Resident->>Runner: Provides NexDrop Handover OTP
    Runner->>API: POST /api/v1/delivery-bookings/{id}/verify-handover (handoverOtp, itemOutcomes)
    API->>DB: Validate OTP hash & attempt counter in handover_otps
    alt Invalid OTP (3rd failed attempt)
        API->>DB: Lock handover_otps (status = LOCKED)
        API-->>Runner: 403 Forbidden ("Handover OTP locked due to 3 failed attempts")
    else Valid OTP & Handover Verified
        API->>DB: Record in delivery_attempts (SUCCESSFUL_HANDOVER or PARTIAL_HANDOVER, assignment_id)
        API->>DB: Update booking_parcels item_delivery_status
        API->>DB: Update accepted parcels status = DELIVERED_TO_DOORSTEP
        API-->>Runner: 200 OK (Handover Complete)
        API-->>Resident: Push Notification ("Delivery completed at your doorstep")
    end
```

### Handover Verification & Partial Delivery Rules:
1. **Unified Handover OTP**: One NexDrop Handover OTP per doorstep booking stop.
2. **Identity Verification vs Parcel Status**: **The OTP verifies the recipient's identity for that handover stop; it does NOT automatically mark all bundled parcels as delivered.**
3. **Item-Level Outcomes in `booking_parcels`**:
   - Accepted parcels $\rightarrow$ `DELIVERED`, parcel status $\rightarrow$ `DELIVERED_TO_DOORSTEP`.
   - Damaged/refused parcels $\rightarrow$ `REJECTED_BY_RESIDENT` or `FAILED_DAMAGED`, parcel status $\rightarrow$ `DELIVERY_FAILED`.
4. **Attempt Audit**: The visit is logged in `delivery_attempts` with `attempt_status = 'PARTIAL_HANDOVER'`, explicitly referencing `assignment_id` to identify the responsible runner.
5. **Return to Reception Storage**: Undelivered parcels are brought back to reception. Staff logs a check-in event in `parcel_intakes` with `intake_type = 'RETURN_TO_STORAGE'`. Parcel status becomes `RETURNED_TO_STORAGE`, available for rescheduling.

---

## 6. Reception Self-Pickup Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Resident
    actor Reception as Reception Staff
    participant API as NexDrop API
    participant DB as MySQL Database

    Resident->>Reception: Arrives at reception desk; presents NexDrop Handover OTP
    Reception->>API: POST /api/v1/delivery-bookings/{id}/verify-self-pickup (handoverOtp)
    API->>DB: Validate OTP hash & attempts in handover_otps
    alt Valid OTP Verified
        API->>DB: Update parcel status = COLLECTED_AT_RECEPTION
        API->>DB: Log delivery_attempts (SUCCESSFUL_HANDOVER, self-pickup)
        API-->>Reception: 200 OK (Release Parcel)
        Reception->>Resident: Hands over physical package
    end
```

### Self-Pickup Rules:
1. **Unified Credential**: Self-pickup uses the **same NexDrop Handover OTP** as doorstep delivery. No separate digital claim pass is implemented in the MVP.
2. **Desk Verification**: Reception staff enters the resident's Handover OTP into the staff terminal to verify recipient identity before releasing packages from holding racks.
3. **Slot Scheduling Requirement `[TBD]`**: Whether self-pickup requires scheduling a specific reception desk window or operates as walk-in during reception hours remains marked `[TBD]`.
