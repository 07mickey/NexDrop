# Workflows

This document details the step-by-step lifecycle and operational workflows in NexDrop.

---

## 1. Parcel Pre-Registration & Restrictions Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Resident->>API: POST /api/v1/parcels/expected (trackingNo, courier, vendor, deliveryRestriction)
    API->>API: Validate restriction type (STANDARD, OPEN_BOX, CUSTOMER_ONLY)
    API->>DB: Save parcel record with status = EXPECTED
    API-->>Resident: 201 Created (Expected Parcel Registered)
```

### Steps:
1. **Registration**: When an order is placed online, the resident logs an expected parcel in NexDrop with tracking number, vendor name, courier partner, and expected arrival date.
2. **Restriction Setting**:
   - `STANDARD`: Safe for reception to accept.
   - `OPEN_BOX` or `CUSTOMER_ONLY`: System warns resident that reception cannot accept this delivery; resident must receive it personally.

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
    Reception->>API: GET /api/v1/parcels/{id}/courier-otp
    API->>DB: Verify delegation allowed & OTP not yet accessed
    API->>DB: Decrypt OTP (AES-256); log staffId, timestamp, mark accessed
    API->>Push: Trigger high-priority alert to Resident ("Courier OTP Accessed")
    Push-->>Resident: Notification: "Staff [Name] accessed courier OTP for [Courier]"
    API-->>Reception: Return one-time Courier OTP
    Reception->>Courier: Provides OTP to release courier
    Note over Reception,Courier: IMPORTANT: OTP viewing is NOT delivery confirmation!
    Reception->>API: Proceed to physical parcel intake confirmation
```

### Critical Rules:
1. **Delegation Pre-condition**: Residents delegate OTP only when the courier policy permits reception drop-off.
2. **One-Time Access with 60-Second Recovery**: The decrypted OTP can only be retrieved **once** per authorization. To handle transient staff network drops, a 60-second recovery token allows immediate retry on the same terminal without a second read. After 60 seconds, access is permanently consumed.
3. **Resident Reauthorization**: If an OTP expired or was not consumed by the courier, the resident can submit a new delegation replacing the old one.
4. **Audit & Alert**: Access records the staff member's ID, terminal IP, and timestamp in `otp_access_logs`, and immediately notifies the resident.
5. **Never Proof of Delivery**: Accessing or viewing the courier OTP **never** counts as delivery confirmation. Delivery confirmation requires physical intake.

---

## 3. Physical Reception Intake & Condition Inspection Workflow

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
    API->>API: Validate condition (INTACT, TORN, CRUSHED, etc.)
    API->>DB: Update status = RECEIVED_AT_RECEPTION; persist photo ref & holding shelf
    API->>Push: Notify Resident with condition report and photo
    Push-->>Resident: "Parcel Arrived! Photo & condition available. Choose delivery slot."
    Reception->>Reception: Places parcel in designated physical rack/bin
```

### Steps:
1. **Physical Handover**: Courier hands over package to reception.
2. **Barcode Scan & Match**: Staff scans tracking barcode to match with expected parcel record (or creates an unscheduled intake record).
3. **Inspection & Photo**: Staff inspects exterior condition and uploads at least one photo showing shipping label and package condition.
4. **Location Tagging**: Staff assigns a physical storage bin/shelf ID.
5. **Resident Notification**: Resident receives an instant notification containing intake timestamp, condition rating, and parcel photo.

---

## 4. Delivery Slot Scheduling & Capacity Protection Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Resident->>API: GET /api/v1/delivery-slots/available?date=YYYY-MM-DD
    API->>DB: Query active slots with bookedCount < capacityLimit
    API-->>Resident: 200 OK (List of available slots and remaining capacity)
    Resident->>API: POST /api/v1/parcels/{id}/schedule-delivery (slotId)
    API->>DB: Acquire transactional lock on slot; verify bookedCount < capacity
    alt Slot Capacity Full (Race condition)
        API-->>Resident: 409 Conflict ("Slot reached maximum capacity. Choose another slot.")
    else Slot Reserved Successfully
        API->>DB: Increment slot bookedCount; update parcel status = SCHEDULED_FOR_DELIVERY
        API-->>Resident: 200 OK (Slot Confirmed)
    end
```

### Steps:
1. **Slot Browsing**: Resident reviews available delivery windows (e.g., 6:30 PM - 7:30 PM, 8:00 PM - 9:00 PM).
2. **Capacity Check**: Slots show real-time available capacity.
3. **Multi-Parcel Bundling**: Residents can select multiple received parcels for their apartment unit to be delivered together in a single booking.
4. **Atomic Booking**: Database transaction atomically increments the slot booked counter. If two residents book the final slot simultaneously, database concurrency control prevents overbooking.
5. **Confirmation**: A single `delivery_bookings` record is created, associating all chosen parcels and generating the resident's NexDrop Handover OTP.

---

## 5. Doorstep Delivery & Handover OTP Verification Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Runner as Apartment Delivery Staff
    actor Resident
    participant API as NexDrop API
    participant DB as MySQL Database

    Runner->>API: GET /api/v1/delivery-runs/manifest?slotId={id}
    API-->>Runner: Manifest of parcels for assigned wing/floor
    Runner->>API: POST /api/v1/delivery-runs/{runId}/dispatch
    API->>DB: Update parcel status = OUT_FOR_DOORSTEP_DELIVERY
    API->>API: Generate unique NexDrop Handover OTP (stored hashed)
    API-->>Resident: Handover OTP displayed in resident app / SMS
    Runner->>Resident: Arrives at apartment doorstep
    Resident->>Runner: Provides NexDrop Handover OTP
    Runner->>API: POST /api/v1/parcels/{id}/complete-handover (handoverOtp)
    API->>DB: Verify OTP hash; record runnerId & timestamp
    API->>DB: Update parcel status = DELIVERED_TO_DOORSTEP
    API-->>Runner: 200 OK (Delivery Complete)
    API-->>Resident: Notification: "Parcel successfully handed over at your door"
```

### Steps:
1. **Manifest Generation**: Internal apartment runner retrieves the list of parcels scheduled for the active delivery window.
2. **Dispatch & Handover OTP**: Dispatching the run generates a dedicated, secure **NexDrop Handover OTP** sent exclusively to the resident. This is completely separate from any courier OTP.
3. **Doorstep Arrival**: Runner delivers the parcel to the resident's door.
4. **Verification**: Resident provides the NexDrop Handover OTP to the runner.
5. **Completion**: Runner enters the OTP in the staff interface. The system verifies it, logs runner identity and timestamp, and marks the parcel `DELIVERED_TO_DOORSTEP`.

---

## 6. Self-Pickup Option

Residents who prefer to collect their package directly from reception may choose the "Self-Pickup" option in the application. Staff verifies the resident's identity or digital claim barcode at the desk and marks the parcel as `COLLECTED_AT_RECEPTION`.
