# Database Design & Architecture

This document specifies the complete relational database architecture for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Phase 2 Status: `[PROPOSED ARCHITECTURAL DESIGN]`**  
> Target Database: **MySQL 8.0+** using the **InnoDB** storage engine.  
> This specification defines the relational schema, constraints, data dictionary, indexing rationale, concurrency models, and migration recommendations. No physical tables or migrations are applied until this design is reviewed and approved.

---

## 1. Entity Evaluation & Design Rationale

We evaluated the 15 candidate entities to balance normalization, domain clarity, and student maintainability:

| Candidate Entity | Architectural Evaluation & Decision | Final Design Placement |
| :--- | :--- | :--- |
| **Society** | **Retained as Separate Table**: Represents the gated community / housing cooperative. Provides the primary multi-tenancy partition key (`society_id`) for data isolation. | `societies` |
| **Building** | **Retained as Separate Table**: Represents wings, blocks, or towers within a society (e.g. "Tower B"). Enables localized delivery run manifests. | `buildings` |
| **ApartmentUnit** | **Retained as Separate Table**: Represents the specific flat/residence. Belongs to a Building. Critical for resident occupancy and parcel delivery destinations. | `apartment_units` |
| **User** | **Retained as Separate Table**: Unifies Residents, Reception Staff, Delivery Runners, and Admins under a single RBAC authentication model. | `users` |
| **Parcel** | **Retained as Central Table**: Represents the tracked package lifecycle from pre-registration to final doorstep delivery. | `parcels` |
| **CourierOtpDelegation** | **Retained as Separate Table**: Isolates sensitive, encrypted courier OTP credentials from general parcel metadata. One-to-one with active parcel delegation. | `courier_otp_delegations` |
| **OtpAccessLog** | **Retained as Separate Table**: Dedicated audit log tracking every viewing attempt, staff identity, timestamp, IP, and outcome. Prevents tampering with OTP access records. | `otp_access_logs` |
| **ParcelIntake** | **Retained as Separate Table**: Captures the physical reception check-in event, condition evaluation (`INTACT`, `TORN`, etc.), receiving staff member, and holding rack. | `parcel_intakes` |
| **ParcelPhoto** | **Separated from ParcelIntake**: A single parcel intake may capture multiple photos (e.g., shipping label barcode + package exterior + damage details). A dedicated 1-to-N table supports multiple photos cleanly. | `parcel_photos` |
| **DeliverySlot** | **Retained as Separate Table**: Master schedule defining capacity-limited doorstep delivery windows (e.g. 18:30–19:30). | `delivery_slots` |
| **DeliveryBooking** | **Retained as Separate Table**: Represents a resident's reservation of a slot for their apartment unit. Allows bundling **multiple parcels** into a single doorstep run. | `delivery_bookings` |
| **ParcelDelivery** | **Combined / Foreign Key**: Modeled as a link from `parcels` to `delivery_bookings` (`booking_id`). Eliminates redundant junction tables while maintaining clear status tracking per parcel. | Merged into `parcels` & `delivery_runs` |
| **HandoverOtp** | **Embedded in DeliveryBooking**: Dedicated NexDrop verification code for the doorstep run. Stored as a salted hash with attempt counters directly on `delivery_bookings` to avoid unnecessary 1:1 table proliferation. | Embedded in `delivery_bookings` |
| **Notification** | **Retained as Separate Table**: Tracks in-app alerts dispatched to residents (intake confirmation, OTP accessed, out for delivery, completed). | `notifications` |
| **ParcelHistory** | **Retained as Immutable Audit Log**: Append-only log recording every status transition, actor ID, role, and operational notes for dispute resolution. | `parcel_history` |

---

## 2. Entity-Relationship Diagram (ERD)

```mermaid
erDiagram
    SOCIETIES ||--o{ BUILDINGS : contains
    SOCIETIES ||--o{ USERS : employs_or_houses
    SOCIETIES ||--o{ DELIVERY_SLOTS : configures
    BUILDINGS ||--o{ APARTMENT_UNITS : contains
    APARTMENT_UNITS ||--o{ USERS : houses
    APARTMENT_UNITS ||--o{ PARCELS : receives
    APARTMENT_UNITS ||--o{ DELIVERY_BOOKINGS : books

    USERS ||--o{ PARCELS : registers
    USERS ||--o{ PARCEL_INTAKES : inspects
    USERS ||--o{ OTP_ACCESS_LOGS : views_otp
    USERS ||--o{ DELIVERY_BOOKINGS : schedules
    USERS ||--o{ NOTIFICATIONS : receives

    PARCELS ||--o| COURIER_OTP_DELEGATIONS : secures
    PARCELS ||--o| PARCEL_INTAKES : documented_in
    PARCELS }o--o| DELIVERY_BOOKINGS : grouped_in
    PARCELS ||--o{ PARCEL_HISTORY : audits

    PARCEL_INTAKES ||--o{ PARCEL_PHOTOS : includes
    COURIER_OTP_DELEGATIONS ||--o{ OTP_ACCESS_LOGS : audits_access

    DELIVERY_SLOTS ||--o{ DELIVERY_BOOKINGS : allocates
```

---

## 3. Data Dictionary

### 3.1 `societies`
Stores gated residential communities. Enforces multi-tenancy and data isolation.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `name` | `VARCHAR(120)` | No | - | Official name of the residential complex. |
| `code` | `VARCHAR(30)` | No | - | Unique system code (e.g. `GRN-HGTS`). Unique Index. |
| `address` | `VARCHAR(255)` | No | - | Physical street address. |
| `city` | `VARCHAR(60)` | No | - | City name. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Whether the society is currently operational. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Record creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Last modification timestamp. |

### 3.2 `buildings`
Building blocks, wings, or towers within a society.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Indexed. |
| `name` | `VARCHAR(60)` | No | - | Tower/Block name (e.g. `Tower A`, `Wing 1`). |
| `total_floors` | `INT` | No | `1` | Number of floors in the structure. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Unique Constraint**: `uk_building_society_name` on `(society_id, name)`.

### 3.3 `apartment_units`
Individual flats/apartments within a building.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `building_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `buildings(id)`. Indexed. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Indexed for tenant queries. |
| `unit_number` | `VARCHAR(20)` | No | - | Unit identifier (e.g. `402`, `12B`). |
| `floor_number` | `INT` | No | - | Floor number where unit is located. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |

- **Unique Constraint**: `uk_unit_building_number` on `(building_id, unit_number)`.

### 3.4 `users`
Accounts for residents, reception staff, runners, and society administrators.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Indexed. |
| `unit_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `apartment_units(id)`. Required for residents. |
| `email` | `VARCHAR(100)` | No | - | Unique login email address. Unique Index. |
| `password_hash` | `VARCHAR(255)` | No | - | Salted BCrypt password hash. |
| `full_name` | `VARCHAR(100)` | No | - | User's legal/display name. |
| `phone_number` | `VARCHAR(20)` | No | - | Contact phone for delivery notifications. Indexed. |
| `role` | `VARCHAR(30)` | No | - | Role enum: `RESIDENT`, `RECEPTION`, `RUNNER`, `ADMIN`. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Account status flag. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Unique Constraint**: `uk_users_email` on `(email)`.

### 3.5 `parcels`
Central tracking entity for all incoming packages.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Indexed. |
| `unit_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `apartment_units(id)`. Destination flat. Indexed. |
| `resident_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Resident owner. Indexed. |
| `booking_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `delivery_bookings(id)`. Set when scheduled. |
| `tracking_number` | `VARCHAR(64)` | No | - | AWB or tracking code. Indexed for barcode lookup. |
| `courier_partner` | `VARCHAR(60)` | No | - | Carrier name (Amazon, Flipkart, FedEx, DHL, BlueDart). |
| `vendor_name` | `VARCHAR(100)` | Yes | `NULL` | Seller or merchant name. |
| `item_description` | `VARCHAR(200)` | Yes | `NULL` | Brief item description or notes. |
| `delivery_restriction` | `VARCHAR(30)` | No | `'STANDARD'` | Enum: `STANDARD`, `OPEN_BOX`, `CUSTOMER_ONLY`. |
| `status` | `VARCHAR(40)` | No | `'EXPECTED'` | Enum: `EXPECTED`, `RECEIVED_AT_RECEPTION`, `SCHEDULED_FOR_DELIVERY`, `OUT_FOR_DELIVERY`, `DELIVERED_TO_DOORSTEP`, `COLLECTED_AT_RECEPTION`, `DELIVERY_FAILED`, `RETURNED_TO_STORAGE`, `CANCELLED`. Indexed. |
| `holding_location` | `VARCHAR(50)` | Yes | `NULL` | Reception bin/shelf ID (e.g. `RACK-3-B4`). |
| `expected_date` | `DATE` | Yes | `NULL` | Expected delivery arrival date. |
| `received_at` | `DATETIME` | Yes | `NULL` | Exact physical intake confirmation timestamp. |
| `delivered_at` | `DATETIME` | Yes | `NULL` | Final resident handover timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Registration timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Indexes**:
  - `idx_parcels_society_status` on `(society_id, status)` — for reception dashboard queries.
  - `idx_parcels_tracking` on `(tracking_number)` — for fast barcode scanner matching.
  - `idx_parcels_unit_status` on `(unit_id, status)` — for resident view.

### 3.6 `courier_otp_delegations`
Stores customer-delegated third-party courier delivery OTPs under AES-256-GCM encryption.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. Unique (1 active OTP per parcel). |
| `encrypted_otp` | `VARCHAR(255)` | No | - | Base64-encoded AES-256-GCM ciphertext. |
| `initialization_vector`| `VARCHAR(64)` | No | - | Base64-encoded 12-byte GCM Nonce/IV. |
| `auth_tag` | `VARCHAR(64)` | No | - | Base64-encoded 16-byte GCM Authentication Tag. |
| `key_version` | `INT` | No | `1` | Identifies which master key version encrypted this record. |
| `status` | `VARCHAR(20)` | No | `'PENDING'` | Enum: `PENDING`, `ACCESSED`, `EXPIRED`, `REVOKED`. Indexed. |
| `access_count` | `INT` | No | `0` | Number of times decrypted. Strictly enforced $\le 1$. |
| `recovery_token_hash`| `VARCHAR(255)` | Yes | `NULL` | Temporary hash enabling 60s recovery if network drops mid-view. |
| `recovery_expires_at`| `DATETIME` | Yes | `NULL` | Expiration for the 60-second connection drop recovery window. |
| `expires_at` | `DATETIME` | Yes | `NULL` | Optional delegation expiry configured by resident. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Delegation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Unique Constraint**: `uk_otp_parcel_id` on `(parcel_id)`.

### 3.7 `otp_access_logs`
Dedicated, append-only security log auditing every view of a decrypted courier OTP.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `delegation_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `courier_otp_delegations(id)`. Indexed. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. Indexed. |
| `staff_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Staff member who decrypted OTP. |
| `client_ip` | `VARCHAR(45)` | No | - | IP address of staff terminal. |
| `user_agent` | `VARCHAR(255)` | Yes | `NULL` | Browser/device user agent string. |
| `access_outcome` | `VARCHAR(30)` | No | - | Enum: `SUCCESS_FIRST_VIEW`, `RECOVERY_VIEW`, `REJECTED_ALREADY_ACCESSED`. |
| `accessed_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Precise access timestamp. Indexed. |

### 3.8 `parcel_intakes`
Documentation of physical package intake by reception staff.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. Unique (1 intake per parcel). |
| `staff_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Staff logging the intake. |
| `condition_status` | `VARCHAR(30)` | No | - | Enum: `INTACT`, `TORN`, `CRUSHED`, `TAMPERED`, `LEAKING`. |
| `holding_rack` | `VARCHAR(50)` | No | - | Assigned physical storage shelf/bin. |
| `staff_notes` | `TEXT` | Yes | `NULL` | Observations on physical package state. |
| `intake_timestamp` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Physical intake confirmation time. |

- **Unique Constraint**: `uk_intake_parcel_id` on `(parcel_id)`.

### 3.9 `parcel_photos`
Stores metadata for photos taken during reception intake or delivery verification.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. Indexed. |
| `intake_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcel_intakes(id)`. |
| `photo_type` | `VARCHAR(30)` | No | `'INTAKE_CONDITION'` | Enum: `INTAKE_CONDITION`, `SHIPPING_LABEL`, `DAMAGE_PROOF`, `HANDOVER_PROOF`. |
| `storage_path` | `VARCHAR(255)` | No | - | Relative path on local filesystem (e.g. `2026/11/06/uuid.jpg`). |
| `original_filename`| `VARCHAR(150)` | No | - | Sanitized original file name. |
| `file_size_bytes` | `BIGINT` | No | - | Image file size in bytes (max 5 MB). |
| `content_type` | `VARCHAR(50)` | No | - | Detected MIME type (`image/jpeg`, `image/png`, `image/webp`). |
| `checksum_sha256` | `VARCHAR(64)` | No | - | SHA-256 hash for image integrity verification. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Upload timestamp. |

### 3.10 `delivery_slots`
Pre-configured recurring or ad-hoc time windows for doorstep delivery runs.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Indexed. |
| `slot_date` | `DATE` | No | - | Scheduled calendar date. |
| `start_time` | `TIME` | No | - | Window start (e.g. `18:30:00`). |
| `end_time` | `TIME` | No | - | Window end (e.g. `19:30:00`). |
| `capacity_limit` | `INT` | No | - | Maximum parcel delivery capacity (e.g. `20`). |
| `booked_count` | `INT` | No | `0` | Current confirmed bookings count. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Whether slot is open for reservations. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Slot creation timestamp. |

- **Unique Constraint**: `uk_slot_society_date_time` on `(society_id, slot_date, start_time, end_time)`.
- **Index**: `idx_slots_lookup` on `(society_id, slot_date, is_active)`.

### 3.11 `delivery_bookings`
A resident's reservation of a delivery slot for their apartment unit, with dedicated NexDrop Handover OTP.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `slot_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_slots(id)`. Indexed. |
| `unit_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `apartment_units(id)`. Target apartment. |
| `resident_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Booking resident. |
| `assigned_runner_id`| `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `users(id)`. Assigned apartment runner. |
| `handover_otp_hash`| `VARCHAR(255)` | No | - | Salted BCrypt hash of internal NexDrop handover OTP. |
| `otp_attempts_count`| `INT` | No | `0` | Counter tracking failed verification attempts (max 3). |
| `status` | `VARCHAR(30)` | No | `'CONFIRMED'` | Enum: `CONFIRMED`, `DISPATCHED`, `COMPLETED`, `CANCELLED`, `FAILED`. Indexed. |
| `delivery_notes` | `TEXT` | Yes | `NULL` | Special doorstep instructions from resident. |
| `dispatched_at` | `DATETIME` | Yes | `NULL` | When runner left reception with packages. |
| `completed_at` | `DATETIME` | Yes | `NULL` | Handover completion timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Booking timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

### 3.12 `notifications`
In-app notification records for resident events.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `user_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Recipient user. Indexed. |
| `parcel_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcels(id)`. Optional associated parcel. |
| `notification_type`| `VARCHAR(40)` | No | - | Enum: `PARCEL_RECEIVED`, `COURIER_OTP_ACCESSED`, `SLOT_BOOKED`, `OUT_FOR_DELIVERY`, `DELIVERED`, `DELIVERY_FAILED`. |
| `title` | `VARCHAR(120)` | No | - | Short notification title. |
| `message` | `TEXT` | No | - | Sanitized user-facing message body (no OTPs!). |
| `is_read` | `BOOLEAN` | No | `FALSE` | Read status flag. Indexed. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Notification dispatch timestamp. |

### 3.13 `parcel_history`
Append-only immutable audit trail recording every state change in parcel custody.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. Indexed. |
| `from_status` | `VARCHAR(40)` | Yes | `NULL` | Status prior to transition. |
| `to_status` | `VARCHAR(40)` | No | - | Status after transition. |
| `actor_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Actor executing change. |
| `actor_role` | `VARCHAR(30)` | No | - | Role at time of action (`RESIDENT`, `RECEPTION`, `RUNNER`). |
| `action_description`| `VARCHAR(255)`| No | - | Human-readable action description. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Timestamp of state transition. Indexed. |

---

## 4. Courier OTP Data Model & Security Specification

The courier OTP model addresses real-world operational challenges:

```
+-----------------------------------------------------------------------------------+
|                            COURIER OTP LIFECYCLE                                  |
|                                                                                   |
|  [ Resident Submits OTP ]                                                         |
|         │                                                                         |
|         ▼                                                                         |
|  Encrypt with AES-256-GCM (Nonce, Tag, KeyVersion)                               |
|  Persist in `courier_otp_delegations` (status = 'PENDING', access_count = 0)      |
|         │                                                                         |
|         ├───► [ Resident Revokes / Reauthorizes ] ──► Update status = 'REVOKED'   |
|         │                                                                         |
|         ▼ [ Staff Requests Decryption at Gate ]                                   |
|  Atomic Conditional SQL:                                                          |
|    UPDATE courier_otp_delegations                                                 |
|    SET status = 'ACCESSED', access_count = access_count + 1,                      |
|        recovery_token_hash = :hash, recovery_expires_at = NOW() + INTERVAL 60 SEC  |
|    WHERE id = :id AND status = 'PENDING' AND access_count = 0;                    |
|         │                                                                         |
|         ├─── [ 0 Rows Affected ] ──► Reject with HTTP 409 Conflict (Already used) |
|         │                                                                         |
|         └─── [ 1 Row Affected ] ──► Decrypt & Return OTP to Staff Terminal        |
|                                     Insert record in `otp_access_logs`            |
|                                     Trigger high-priority alert to Resident       |
+-----------------------------------------------------------------------------------+
```

### 4.1 Encryption Standards
- **Algorithm**: `AES/GCM/NoPadding` (256-bit key).
- **Nonce/IV**: Cryptographically secure 12-byte random IV (`java.security.SecureRandom`) unique per encryption event. Stored in `initialization_vector`.
- **Authentication Tag**: 16-byte (128-bit) GCM tag verifying ciphertext authenticity and preventing tampering.
- **Key Versioning**: `key_version` column records which master key was used, enabling seamless zero-downtime key rotation. Master keys reside strictly in environment variables (`NEXDROP_SECURITY_OTP_KEY`), never in the database or Git repository.

### 4.2 Single-Use Enforcement & The Disconnection Recovery Problem
- **The Problem**: If reception staff clicks "View OTP" and the server consumes the one-time access, but staff's mobile device momentarily loses cellular connection before the response renders, the courier would be stuck and the OTP rendered inaccessible.
- **The Solution**: 
  1. When decrypted on the first attempt, the system generates a cryptographically random **60-second recovery token**, storing its hash in `recovery_token_hash` with `recovery_expires_at = NOW() + 60 SECONDS`.
  2. If the staff app immediately retries within 60 seconds providing the matching recovery token, the system returns the OTP without incrementing access or permitting a third party to read it.
  3. After 60 seconds, the recovery window closes permanently.
  4. If a courier fails to accept the code, the resident can easily submit a fresh **Reauthorization OTP** via their app, which archives the old record and creates a new `PENDING` delegation.

### 4.3 Invariant: OTP Access vs. Delivery Proof
- Viewing a courier OTP transfers **zero delivery liability** to the resident.
- An OTP access log entry does **not** change parcel status to `RECEIVED_AT_RECEPTION`.
- Parcel custody strictly begins when reception staff clicks **"Confirm Physical Receipt"** in `parcel_intakes`.

---

## 5. Slot Booking Concurrency & Overbooking Prevention

To guarantee that delivery slots never exceed their `capacity_limit` during peak reservation traffic without requiring Redis:

### 5.1 Atomic Conditional Update Strategy
```sql
-- Executed inside a @Transactional service method:
UPDATE delivery_slots
SET booked_count = booked_count + 1
WHERE id = :slotId 
  AND booked_count < capacity_limit 
  AND is_active = TRUE;
```

- **Mechanism**: Under MySQL InnoDB row-level locking, the `UPDATE` statement acquires an exclusive row lock on the target slot. If two residents attempt to reserve the 20th available slot simultaneously:
  1. Transaction A acquires the row lock, checks `booked_count (19) < 20`, increments to `20`, returns **1 row affected**, and commits.
  2. Transaction B waits for the lock, reads the updated `booked_count (20)`, evaluates `20 < 20` as FALSE, updates 0 rows, and returns **0 rows affected**.
  3. The service layer inspects the return count: if `0`, it rolls back the transaction and throws a typed `SlotCapacityExceededException` (HTTP 409 Conflict).

### 5.2 Capacity Release on Cancellation
```sql
UPDATE delivery_slots
SET booked_count = booked_count - 1
WHERE id = :slotId 
  AND booked_count > 0;
```

### 5.3 Duplicate Request Prevention
- An apartment unit cannot hold multiple active bookings for the same delivery slot.
- Enforced by application validation and transaction boundaries across `delivery_bookings`.

---

## 6. Parcel Lifecycle State Machine

```mermaid
stateDiagram-v2
    [*] --> EXPECTED: Resident registers upcoming order
    
    EXPECTED --> RECEIVED_AT_RECEPTION: Physical package arrival & condition logged
    EXPECTED --> CANCELLED: Resident cancels before arrival
    
    RECEIVED_AT_RECEPTION --> SCHEDULED_FOR_DELIVERY: Resident books evening delivery slot
    RECEIVED_AT_RECEPTION --> COLLECTED_AT_RECEPTION: Resident picks up directly at reception desk
    
    SCHEDULED_FOR_DELIVERY --> OUT_FOR_DELIVERY: Staff dispatches doorstep run & issues Handover OTP
    SCHEDULED_FOR_DELIVERY --> RECEIVED_AT_RECEPTION: Booking cancelled / rescheduled
    
    OUT_FOR_DELIVERY --> DELIVERED_TO_DOORSTEP: Handover OTP verified at door
    OUT_FOR_DELIVERY --> DELIVERY_FAILED: Resident not home / OTP failed
    
    DELIVERY_FAILED --> RETURNED_TO_STORAGE: Package returned to reception holding rack
    RETURNED_TO_STORAGE --> SCHEDULED_FOR_DELIVERY: Resident reschedules new slot
    RETURNED_TO_STORAGE --> COLLECTED_AT_RECEPTION: Resident picks up at reception
    
    DELIVERED_TO_DOORSTEP --> [*]
    COLLECTED_AT_RECEPTION --> [*]
    CANCELLED --> [*]
```

### Valid Transition Matrix

| Current Status | Allowed Target Statuses | Triggering Actor | Mandatory Business Rule |
| :--- | :--- | :--- | :--- |
| `EXPECTED` | `RECEIVED_AT_RECEPTION`, `CANCELLED` | Reception / Resident | Physical barcode match, condition check, and photo required. |
| `RECEIVED_AT_RECEPTION` | `SCHEDULED_FOR_DELIVERY`, `COLLECTED_AT_RECEPTION` | Resident / Reception | Slot must have remaining capacity; or verified claim at desk. |
| `SCHEDULED_FOR_DELIVERY` | `OUT_FOR_DELIVERY`, `RECEIVED_AT_RECEPTION` | Runner / Resident | Run must be dispatched; NexDrop Handover OTP issued. |
| `OUT_FOR_DELIVERY` | `DELIVERED_TO_DOORSTEP`, `DELIVERY_FAILED` | Runner | Handover OTP verified at door; or 3 failed OTP attempts. |
| `DELIVERY_FAILED` | `RETURNED_TO_STORAGE` | Runner / Reception | Package checked back into reception holding shelf. |
| `RETURNED_TO_STORAGE` | `SCHEDULED_FOR_DELIVERY`, `COLLECTED_AT_RECEPTION` | Resident / Reception | Ready for reschedule or walk-in pickup. |

---

## 7. Safe File Storage Architecture (Parcel Photographs)

For the MVP, parcel photos are stored in a managed local filesystem directory with metadata tracked in `parcel_photos`:

1. **Storage Directory Structure**:
   ```
   uploads/parcel-photos/
   ├── {society_code}/
   │   ├── 2026/
   │   │   ├── 11/
   │   │   │   └── {uuidv4}.jpg
   ```
2. **Filename Generation**:
   - Original client filenames are **never** used for on-disk file storage (prevents shell injection, path traversal, and file collisions).
   - Server generates a random UUID (`UUID.randomUUID().toString() + ".jpg"`).
   - Original filename is sanitized and stored only in the database `original_filename` column for display.
3. **Security & Validation Gates**:
   - **Extension Whitelist**: `.jpg`, `.jpeg`, `.png`, `.webp`.
   - **MIME Magic Byte Check**: Uses Apache Tika or Java NIO probe to verify genuine image headers, rejecting disguised scripts or executables.
   - **Size Ceiling**: Hard cap of 5 MB per image.
   - **Path Traversal Defense**:
     ```java
     Path destination = storageRoot.resolve(relativePath).normalize();
     if (!destination.startsWith(storageRoot)) {
         throw new SecurityException("Path traversal attempt detected");
     }
     ```
4. **Cloud Migration Readiness**:
   - The database stores `storage_path` as an opaque relative path (`2026/11/06/uuid.jpg`).
   - When migrating to S3 or MinIO post-MVP, the storage path acts directly as the S3 object key with zero database schema changes.

---

## 8. Database Migration Strategy Recommendation

We evaluated **Flyway** vs. **Liquibase**:

| Evaluation Criterion | Flyway (Recommended) | Liquibase |
| :--- | :--- | :--- |
| **Script Format** | Plain SQL scripts (`V1__initial_schema.sql`) | XML, YAML, JSON, or SQL changesets |
| **Learning Curve** | Extremely low; any developer who knows SQL can read and write migrations instantly. | Moderate to steep; requires learning DSL abstractions and XML tag rules. |
| **MySQL Native Support** | Direct execution of native MySQL DDL (`BIGINT AUTO_INCREMENT`, `InnoDB`, check constraints). | Relies on generic abstraction layer which can obscure MySQL-specific syntax. |
| **Spring Boot 4 Integration**| Native first-class starter auto-configuration. | Supported, but requires larger dependency set. |
| **Suitability for Project** | **Recommended `[PROPOSED]`**: Ideal for clean, transparent SQL schema management suitable for beginner developers. | Viable, but over-engineered for our initial requirements. |

**Recommendation**: Adopt **Flyway** with versioned migration files in `src/main/resources/db/migration/V1__initial_schema.sql`.

---

## 9. Open Business Decisions & Clarifications Needed

Before finalizing migrations in Phase 2, the following business questions require stakeholder clarification:

1. **Single vs. Multi-Society MVP**:
   - *Proposal*: The schema includes `society_id` on all major tables to establish strict tenant boundaries from Day 1, even if only one society is active during initial testing.
2. **Multiple Occupants per Unit**:
   - *Proposal*: The schema allows multiple users to hold the same `unit_id` (e.g. spouses, roommates), each with independent login accounts.
3. **Multi-Parcel Slot Booking**:
   - *Proposal*: When a resident has 3 parcels at reception, they can book a single delivery slot that includes all 3 parcels, generating **one** combined doorstep run and **one** NexDrop handover OTP.
4. **Self-Pickup Scheduling**:
   - *Proposal*: Self-pickup from reception does not consume a delivery runner slot; residents can collect directly by presenting their digital claim barcode during reception desk hours.
5. **Photograph Retention Period**:
   - *Proposal*: Parcel condition photographs are retained for 30 days following successful delivery, after which automated cleanup purges binary files to reclaim storage.
