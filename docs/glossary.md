# Glossary

This document defines core domain terms and concepts used across the **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**. Every term includes its definition, a concrete example, and an explanation of why the distinction matters for system architecture and development.

---

### Expected Parcel
- **Definition**: A delivery record pre-registered by a resident prior to arrival, containing tracking number, courier partner, vendor, and delivery constraints.
- **Example**: Resident in Flat 402 registers an incoming Amazon package with tracking number `AWB98231023`.
- **Why it matters**: Allows reception staff to match incoming parcels immediately upon arrival, enabling fast intake and pre-authorized handling.

### Reception Intake
- **Definition**: The physical check-in and documentation process conducted by apartment reception staff when a courier delivers a parcel to the building.
- **Example**: Security staff scans the parcel barcode, checks that the box is intact, captures a photograph of the label, and assigns it to `Shelf-B4`.
- **Why it matters**: Establishes the formal start of internal apartment custody and creates the baseline condition record before the package is held. Supports `INITIAL_RECEIPT` and `RETURN_TO_STORAGE`.

### Courier OTP
- **Definition**: A delivery verification code issued by a third-party e-commerce merchant or courier company to the resident to confirm receipt.
- **Example**: A 6-digit numeric code `849201` sent by Amazon to the resident's phone.
- **Why it matters**: Required by certain courier drivers to release parcels; requires strict security and delegation controls when reception accepts the parcel.

### Courier OTP Delegation
- **Definition**: The secure process where a resident temporarily delegates their courier delivery OTP to reception staff via NexDrop, restricted to one authorized access operation with controlled idempotent recovery.
- **Example**: Resident working in a meeting delegates their Flipkart OTP so reception can receive the delivery at the gate.
- **Why it matters**: Enables uninterrupted work for residents while maintaining strict cryptographic safeguards and immediate notifications against unauthorized OTP viewing.

### Single-Active Delegation Invariant
- **Definition**: The architectural rule guaranteeing that a parcel can have at most one active courier OTP authorization or open recovery window at any given moment, while permitting complete historical records of previous delegations.
- **Example**: A resident reauthorizes an OTP after the first expired; the old delegation's recovery window is atomically invalidated (`status = 'REVOKED'`, `recovery_expires_at = CURRENT_TIMESTAMP`, `active_parcel_id = NULL`) while the new record becomes the sole `PENDING` delegation (`active_parcel_id = parcel_id`).
- **Why it matters**: Enforced in MySQL InnoDB via `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`.

### Idempotent OTP Access Recovery
- **Definition**: The controlled mechanism allowing the same authenticated staff member to retry viewing an OTP within a short recovery window (`[PROPOSED]`, e.g. 60 seconds) in case of mobile network disconnection, using a client-supplied `Idempotency-Key` header whose SHA-256 hash is recorded in `otp_access_logs`.
- **Example**: Staff terminal disconnects after the server processed the view; staff retries with the same operation key, retrieving the code without alerting the resident a second time.
- **Why it matters**: Solves mobile connection drops at apartment gates without granting repeated decryption rights to other users.

### Physical Parcel Receipt Confirmation
- **Definition**: The affirmative verification by reception staff that a package has physically arrived and is safely in the building's possession.
- **Example**: Staff clicks "Confirm Physical Receipt" after holding the package and scanning its barcode.
- **Why it matters**: **Viewing a courier OTP is NEVER proof of delivery.** Physical receipt confirmation in `parcel_intakes` is the only event that transitions a parcel into building custody.

### Open-Box Delivery
- **Definition**: A courier delivery policy where the external delivery agent is mandated to open and power on or inspect the contents in front of the customer before completing delivery.
- **Example**: Delivery of a new smartphone or television purchased online with mandatory unboxing.
- **Why it matters**: Reception staff cannot accept open-box deliveries on behalf of residents; the system flags these so residents meet the courier directly.

### Customer-Only Delivery
- **Definition**: A courier restriction specifying that the package can only be handed directly to the named recipient (due to item value, personal signature, or confidential contents).
- **Example**: Confidential financial documents, banking cards, or high-value items.
- **Why it matters**: Reception staff is explicitly prohibited from receiving customer-only items; NexDrop routes these to Direct Courier-to-Resident Delivery.

### Direct Courier-to-Resident Delivery
- **Definition**: The delivery path where an expected parcel requiring customer presence (`OPEN_BOX`, `CUSTOMER_ONLY`) is received directly by the resident from the external courier at the building entrance, bypassing reception holding racks entirely.
- **Example**: Resident meets the Flipkart courier at the gate to inspect a new laptop, accepting it directly.
- **Why it matters**: Accurately records parcel arrival and closure without creating false liability for reception. Recorded in NexDrop only after explicit resident confirmation and labeled as **resident-reported**: `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.

### Delivery Slot
- **Definition**: A designated recurring time window during which internal apartment delivery staff conducts doorstep delivery runs to apartment units.
- **Example**: "Today 7:00 PM – 8:00 PM (Evening Batch 1)".
- **Why it matters**: Allows residents to schedule deliveries when they are comfortably home and free from work calls. Consumed strictly by `DOORSTEP_DELIVERY` bookings.

### Apartment-Visit Slot Capacity
- **Definition**: The capacity metric representing the maximum number of **apartment visits / bookings** assigned to a delivery slot window.
- **Example**: A slot configured with a limit of 15 apartment visits; one booking bundling 3 parcels for the same apartment counts as **one apartment visit**.
- **Why it matters**: Accurately reflects runner transit and elevator time. Configurable per slot and society (no fixed assumption of 15–20 visits).

### Delivery Booking
- **Definition**: A confirmed reservation made by a resident for an apartment unit, bundling one or more parcels.
- **Example**: Resident in Flat 402 reserves a slot for their Amazon box and Flipkart flyer together.
- **Why it matters**: Can be either `DOORSTEP_DELIVERY` (consumes slot capacity) or `SELF_PICKUP` (slot is `NULL`, zero capacity consumed).

### Booking Idempotency
- **Definition**: The safeguard protocol scoping booking creation to the resident, society, and request payload hash, ensuring network retries return the original booking without re-decrementing slot capacity.
- **Example**: A mobile retry with the same `Idempotency-Key` and identical parcel payload returns the existing booking with `HTTP 200 OK`.
- **Why it matters**: Prevents overbooking race conditions and double-decrementing capacity on poor cellular networks.

### Booking Parcels
- **Definition**: The association entity linking individual parcels to a delivery booking, maintaining parcel-level delivery outcomes (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`).
- **Example**: Linking parcel IDs 101, 102, and 103 to Booking ID 50.
- **Why it matters**: Relational composite foreign keys physically guarantee that bundled parcels match the booking's apartment flat.

### Delivery Assignment
- **Definition**: A discrete record associating a scheduled delivery booking or batch to an internal staff runner, capturing assignment lifecycle, reassignments, and runner custody transfers.
- **Example**: Supervisor assigns Booking 50 to Runner Rajesh Kumar at 18:45.
- **Why it matters**: Establishes individual runner custody and enables manifest generation for specific towers and wings. Enforces `UNIQUE(id, booking_id, society_id)`.

### Handover OTP History & Single-Active Guarantee
- **Definition**: The lifecycle pattern allowing a booking to hold multiple historical OTP records across its lifetime (initial generation, regeneration upon expiry/lockout) while guaranteeing at most one active OTP via a unique constraint on `active_booking_id`.
- **Example**: If an OTP expires, the system marks it `SUPERSEDED` and issues a fresh active OTP for the same booking.
- **Why it matters**: Preserves verification audit trails while preventing stale OTP replay.

### Unified NexDrop Handover OTP
- **Definition**: A dedicated, dynamic one-time passcode generated by NexDrop, used for **both doorstep delivery and reception self-pickup**.
- **Example**: A 6-digit numeric code `592814` stored as a salted BCrypt hash in `handover_otps`.
- **Why it matters**: Completely independent of any courier OTP. Verifies the recipient's identity for that handover stop; **does not automatically mark every parcel in the booking as delivered**. Locked after 3 consecutive failed attempts.

### Partial Handover
- **Definition**: A delivery outcome where a resident accepts some parcels in a bundled delivery stop while rejecting others (e.g., due to exterior damage or wrong recipient).
- **Example**: In a 3-parcel booking, the resident accepts 2 undamaged boxes but rejects a leaking detergent bottle.
- **Why it matters**: Requires item-level status updates in `booking_parcels` and logs rejected items for return to reception storage.

### Return to Storage
- **Definition**: The formal re-check-in of an undelivered or resident-rejected parcel back into reception storage racks following an incomplete doorstep run.
- **Example**: A package undelivered because the resident was not home is scanned back into `Shelf-B4` with `intake_type = 'RETURN_TO_STORAGE'`.
- **Why it matters**: Prevents lost items and restores parcels to a re-bookable or self-pickup state.

### MVP User Identity Model
- **Definition**: The baseline identity architecture where one user account belongs strictly to one society, multiple residents can belong to the same apartment flat, and phone numbers are unique per society.
- **Example**: User account is scoped to "Greenfield Heights"; flatmates in Flat 402 hold separate logins referencing Flat 402.
- **Why it matters**: Simplifies authorization and eliminates premature cross-society identity federation.
