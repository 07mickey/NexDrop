# Database Design & Architecture

This document specifies the finalized relational database architecture for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Phase 2 Status: `[FINAL ARCHITECTURAL INTEGRITY AUDITED SPECIFICATION]`**  
> Target Database: **MySQL 8.0+** using the **InnoDB** storage engine.  
> **Database Migration Framework: Flyway (`ACCEPTED` in ADR-010).**  
> This specification incorporates all final database integrity corrections: intake-to-parcel composite foreign keys for photos, CHECK constraints binding active parcels and active bookings to their parent records (including `chk_booking_parcel_active`), runner consistency composite foreign keys binding doorstep delivery attempts to assignments, delegation-parcel-society foreign keys for access logs, Spring transaction boundary separation for booking idempotency rollback recovery, and single-transaction conditional cancellation semantics.

---

## 1. Entity Architecture & Consolidation Decisions

The 17 normalized relational entities supporting the end-to-end apartment parcel lifecycle:

| Table Name | Status | Architectural Rationale & Responsibility |
| :--- | :---: | :--- |
| `societies` | **Retained** | Root tenant entity representing the residential apartment complex (`society_id`). |
| `buildings` | **Retained** | Towers, blocks, or wings within a society (e.g. "Tower A"). Candidate key `(id, society_id)`. |
| `apartment_units` | **Retained** | Specific flat/residence. Destination for doorstep runs. Candidate key `(id, society_id)`. |
| `users` | **Finalized** | **MVP Identity**: One user account belongs to strictly one society. Multiple resident accounts may link to the same flat. Phone is unique within society: `UNIQUE(society_id, phone_number)`. Global multi-society accounts are deferred. |
| `parcels` | **Finalized** | Master tracked package entity. Bound to apartment flat via candidate key `(id, society_id, unit_id)`. **Restrictions (`delivery_restriction`) are strictly separated from custody lifecycle (`status`).** |
| `courier_otp_delegations` | **Finalized** | Stores AES-256-GCM encrypted courier OTPs. **CHECK constraint ensures `active_parcel_id` can only equal `parcel_id` or NULL.** Candidate key `(id, parcel_id, society_id)`. |
| `otp_access_logs` | **Finalized** | Immutable audit log capturing staff ID, timestamp, and SHA-256 hashed idempotency key. **Composite FK ensures delegation and parcel references match the exact same parcel.** |
| `parcel_intakes` | **Finalized** | Reception custody check-in. **Candidate key `(id, parcel_id, society_id)` ensures photos strictly reference the intake of the same parcel.** |
| `parcel_photos` | **Finalized** | Image metadata (relative paths, checksums). **Composite FK `(intake_id, parcel_id, society_id)` guarantees the intake belongs to the referenced parcel.** Preserves nullable `intake_id`. |
| `delivery_slots` | **Finalized** | Delivery windows. Capacity is strictly **apartment visits / bookings** (consumed only by doorstep runs). Candidate key `(id, society_id)`. |
| `delivery_bookings` | **Finalized** | Supports both `booking_type = 'DOORSTEP_DELIVERY'` (requires slot) and `'SELF_PICKUP'` (`slot_id = NULL`, zero slot capacity consumed) via database `CHECK` constraint. Enforces **booking idempotency**. Candidate key `(id, society_id, unit_id)`. |
| `booking_parcels` | **Finalized** | Association table linking parcels to bookings. **Enforces that booking and parcel belong to the exact same society and flat** via composite FK `(booking_id, society_id, unit_id)` and `(parcel_id, society_id, unit_id)`. **CHECK constraint `chk_booking_parcel_active` ensures `active_parcel_id` matches `parcel_id`.** |
| `delivery_assignments`| **Finalized** | Discrete runner assignment history per booking. Enforces candidate key `(id, booking_id, runner_id, society_id)`. |
| `handover_otps` | **Finalized** | **CHECK constraint ensures `active_booking_id` can only equal `booking_id` or NULL.** Single active OTP enforced via `UNIQUE(active_booking_id)`. Unified for doorstep and self-pickup. Rate limited; locked OTPs require supervisor reset to prevent brute-force bypass. |
| `delivery_attempts` | **Finalized** | Detailed visit audit log. **Enforces composite FK `(assignment_id, booking_id, runner_id, society_id)`**, physically guaranteeing that an attempt cannot be recorded by a runner different from the assigned runner. |
| `notifications` | **Finalized** | In-app alerts bound to user and society via composite foreign keys. |
| `parcel_history` | **Finalized** | Append-only audit trail recording every state change, reason, and actor within the society. |

---

## 2. Entity-Relationship Diagram (ERD)

```mermaid
erDiagram
    SOCIETIES ||--o{ BUILDINGS : contains
    SOCIETIES ||--o{ USERS : employs_or_houses
    SOCIETIES ||--o{ DELIVERY_SLOTS : schedules
    BUILDINGS ||--o{ APARTMENT_UNITS : contains
    APARTMENT_UNITS ||--o{ USERS : houses_multiple_residents
    APARTMENT_UNITS ||--o{ PARCELS : receives
    APARTMENT_UNITS ||--o{ DELIVERY_BOOKINGS : reserves

    USERS ||--o{ PARCELS : registers
    USERS ||--o{ PARCEL_INTAKES : inspects
    USERS ||--o{ OTP_ACCESS_LOGS : views_otp
    USERS ||--o{ DELIVERY_ASSIGNMENTS : assigned_runner
    USERS ||--o{ NOTIFICATIONS : receives

    PARCELS ||--o{ COURIER_OTP_DELEGATIONS : has_history
    PARCELS ||--o{ PARCEL_INTAKES : checked_in
    PARCELS ||--o{ PARCEL_PHOTOS : pictured_in
    PARCELS ||--o{ BOOKING_PARCELS : bundled_in
    PARCELS ||--o{ PARCEL_HISTORY : audits

    PARCEL_INTAKES ||--o{ PARCEL_PHOTOS : documents_same_parcel
    COURIER_OTP_DELEGATIONS ||--o{ OTP_ACCESS_LOGS : logs_view_same_parcel

    DELIVERY_SLOTS ||--o{ DELIVERY_BOOKINGS : allocates_doorstep
    DELIVERY_BOOKINGS ||--o{ BOOKING_PARCELS : contains_same_unit_parcels
    DELIVERY_BOOKINGS ||--o{ DELIVERY_ASSIGNMENTS : assigned_to
    DELIVERY_BOOKINGS ||--o{ HANDOVER_OTPS : secures_with_history

    DELIVERY_ASSIGNMENTS ||--o{ DELIVERY_ATTEMPTS : executes_attempt
    DELIVERY_BOOKINGS ||--o{ DELIVERY_ATTEMPTS : logs_attempt
```

---

## 3. Final 17-Table Data Dictionary & Constraints

### 3.1 `societies`
Multi-tenancy isolation root representing an apartment complex.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `name` | `VARCHAR(120)` | No | - | Complex name (e.g., "Greenfield Heights"). |
| `code` | `VARCHAR(30)` | No | - | Unique system code (e.g., `GRN-HGTS`). Unique Index. |
| `address` | `VARCHAR(255)` | No | - | Street address. |
| `city` | `VARCHAR(60)` | No | - | City name. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Operational flag. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Record creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

### 3.2 `buildings`
Towers, wings, or blocks within a society.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `name` | `VARCHAR(60)` | No | - | Tower/Block name (e.g. `Tower A`). |
| `total_floors` | `INT` | No | `1` | Number of floors. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints**:
  - `uk_building_society_name`: `UNIQUE(society_id, name)`
  - Candidate key for multi-tenancy reference: `UNIQUE KEY uk_building_society_id (id, society_id)`

### 3.3 `apartment_units`
Individual residential flats within a building.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `building_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `buildings(id)`. |
| `unit_number` | `VARCHAR(20)` | No | - | Unit number (e.g. `402`, `12-B`). |
| `floor_number` | `INT` | No | - | Floor number. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |

- **Constraints**:
  - `uk_unit_building_number`: `UNIQUE(building_id, unit_number)`
  - Composite foreign key: `FOREIGN KEY (building_id, society_id) REFERENCES buildings(id, society_id)`
  - Candidate key for unit reference: `UNIQUE KEY uk_unit_society_id (id, society_id)`

### 3.4 `users`
Accounts for residents, reception staff, runners, and administrators.
**MVP Scope**: One user account belongs to strictly one society. Multiple resident accounts may link to the same apartment unit.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. Identifies the user's single society. |
| `unit_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `apartment_units(id)`. Null for staff/admins. |
| `phone_number` | `VARCHAR(20)` | No | - | Primary login identifier. Unique within the society. |
| `email` | `VARCHAR(100)` | Yes | `NULL` | Optional secondary contact/login. Unique within society if provided. |
| `password_hash` | `VARCHAR(255)` | No | - | Salted BCrypt password hash. |
| `full_name` | `VARCHAR(100)` | No | - | User display name. |
| `role` | `VARCHAR(30)` | No | - | Enum: `RESIDENT`, `RECEPTION`, `RUNNER`, `ADMIN`. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Account active status. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Account creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints**:
  - `uk_users_society_phone`: `UNIQUE(society_id, phone_number)`
  - `uk_users_society_email`: `UNIQUE(society_id, email)`
  - Composite foreign key: `FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units(id, society_id)`
  - Candidate key for user reference: `UNIQUE KEY uk_user_society_id (id, society_id)`
  - Multiple user rows may share the same `(unit_id, society_id)` to allow family members or flatmates separate accounts.

### 3.5 `parcels`
Central package tracking entity across its entire lifecycle.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `unit_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `apartment_units(id)`. Destination flat. |
| `resident_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Registering resident. |
| `tracking_number` | `VARCHAR(64)` | No | - | AWB / barcode tracking number. |
| `courier_partner` | `VARCHAR(60)` | No | - | Carrier name (Amazon, Flipkart, Bluedart, etc.). |
| `vendor_name` | `VARCHAR(100)` | Yes | `NULL` | E-commerce merchant or sender. |
| `item_description` | `VARCHAR(200)` | Yes | `NULL` | Item details. |
| `delivery_restriction` | `VARCHAR(30)` | No | `'STANDARD'` | **Restriction Attribute**: `STANDARD`, `OPEN_BOX`, `CUSTOMER_ONLY`. |
| `status` | `VARCHAR(45)` | No | `'EXPECTED'` | **Custody Lifecycle Status**: `EXPECTED`, `RECEIVED_AT_RECEPTION`, `SCHEDULED_FOR_DELIVERY`, `READY_FOR_PICKUP`, `OUT_FOR_DELIVERY`, `DELIVERED_TO_DOORSTEP`, `COLLECTED_AT_RECEPTION`, `DELIVERY_FAILED`, `RETURNED_TO_STORAGE`, `DELIVERED_DIRECT_RESIDENT_CONFIRMED`. |
| `holding_location` | `VARCHAR(50)` | Yes | `NULL` | Assigned shelf/bin (e.g. `RACK-3-B4`). |
| `expected_date` | `DATE` | Yes | `NULL` | Expected delivery date. |
| `received_at` | `DATETIME` | Yes | `NULL` | Physical reception check-in timestamp. |
| `delivered_at` | `DATETIME` | Yes | `NULL` | Final handover timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Record creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints & Indexes**:
  - `idx_parcels_society_courier_tracking`: `INDEX(society_id, courier_partner, tracking_number)`
  - `idx_parcels_unit_status`: `INDEX(society_id, unit_id, status)`
  - Composite foreign key: `FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (resident_id, society_id) REFERENCES users(id, society_id)`
  - Candidate key for multi-tenant parcel reference: `UNIQUE KEY uk_parcel_society_id (id, society_id)`
  - Candidate key for unit-matched bundling: `UNIQUE KEY uk_parcel_society_unit (id, society_id, unit_id)`

### 3.6 `courier_otp_delegations`
Stores resident-delegated courier OTPs with full historical reauthorizations and concurrency-safe single-active enforcement.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `active_parcel_id` | `BIGINT` | Yes | `NULL` | **Enforces single-active invariant**: Equal to `parcel_id` while active; `NULL` upon intake, expiry, or revocation. |
| `encrypted_otp` | `VARCHAR(255)` | No | - | Base64 AES-256-GCM ciphertext. |
| `initialization_vector`| `VARCHAR(64)` | No | - | Base64 12-byte GCM Nonce/IV. |
| `auth_tag` | `VARCHAR(64)` | No | - | Base64 16-byte GCM Authentication Tag. |
| `key_version` | `INT` | No | `1` | Master encryption key version. |
| `status` | `VARCHAR(20)` | No | `'PENDING'` | Enum: `PENDING`, `ACCESSED`, `EXPIRED`, `REVOKED`. |
| `first_accessed_at` | `DATETIME` | Yes | `NULL` | Timestamp of initial decryption. |
| `first_accessed_by_staff_id`| `BIGINT`| Yes | `NULL` | Foreign Key $\rightarrow$ `users(id)`. Staff who unlocked OTP. |
| `recovery_expires_at`| `DATETIME`| Yes | `NULL` | End of short recovery window (`first_accessed_at + 60s` `[PROPOSED]`). |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Delegation creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Status update timestamp. |

- **Constraints**:
  - `uk_active_otp_per_parcel`: `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (first_accessed_by_staff_id, society_id) REFERENCES users(id, society_id)`
  - Candidate key for access log reference: `UNIQUE KEY uk_delegation_parcel_society (id, parcel_id, society_id)`
  - Candidate key for tenant reference: `UNIQUE KEY uk_delegation_society_id (id, society_id)`
  - **CHECK Constraint (Active Parcel Consistency)**:
    ```sql
    CONSTRAINT chk_delegation_active_parcel CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
    ```

### 3.7 `otp_access_logs`
Immutable audit log recording initial access and every idempotent recovery attempt.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `delegation_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `courier_otp_delegations(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `staff_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Requesting staff member. |
| `idempotency_key_hash`| `VARCHAR(64)` | No | - | SHA-256 hash of the client-supplied `Idempotency-Key` header. |
| `access_outcome` | `VARCHAR(35)` | No | - | Enum: `INITIAL_SUCCESS`, `IDEMPOTENT_RETRY`, `REJECTED_ALREADY_ACCESSED`, `REJECTED_UNAUTHORIZED_STAFF`, `REJECTED_WINDOW_EXPIRED`. |
| `terminal_device_id`| `VARCHAR(64)` | Yes | `NULL` | Reception terminal identifier. |
| `accessed_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Access timestamp. |

- **Constraints & Indexes**:
  - Composite foreign key: `FOREIGN KEY (delegation_id, parcel_id, society_id) REFERENCES courier_otp_delegations(id, parcel_id, society_id)`
  - Composite foreign key: `FOREIGN KEY (staff_id, society_id) REFERENCES users(id, society_id)`
  - `idx_otp_logs_delegation`: `INDEX(delegation_id)`
  - `idx_otp_logs_hash_staff`: `INDEX(idempotency_key_hash, staff_id)`

### 3.8 `parcel_intakes`
Physical package reception check-in events.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `staff_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Receiving staff member. |
| `intake_type` | `VARCHAR(30)` | No | `'INITIAL_RECEIPT'`| Enum: `INITIAL_RECEIPT`, `RETURN_TO_STORAGE`. |
| `condition_status` | `VARCHAR(30)` | No | - | Enum: `INTACT`, `TORN`, `CRUSHED`, `TAMPERED`, `LEAKING`. |
| `holding_rack` | `VARCHAR(50)` | No | - | Assigned physical shelf/bin. |
| `staff_notes` | `TEXT` | Yes | `NULL` | Condition observations. |
| `intake_timestamp` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Intake confirmation time. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (staff_id, society_id) REFERENCES users(id, society_id)`
  - Candidate key for photo reference: `UNIQUE KEY uk_intake_parcel_society (id, parcel_id, society_id)`
  - Candidate key for tenant reference: `UNIQUE KEY uk_intake_society_id (id, society_id)`

### 3.9 `parcel_photos`
Metadata for photographs taken during intake, damage inspection, or delivery.
**Consistency Invariant**: `intake_id` is nullable (e.g. for direct delivery photos). When non-null, composite foreign key physically guarantees that the intake belongs to the referenced parcel.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `intake_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcel_intakes(id)`. Nullable. |
| `photo_type` | `VARCHAR(30)` | No | `'INTAKE_CONDITION'`| Enum: `INTAKE_CONDITION`, `SHIPPING_LABEL`, `DAMAGE_PROOF`, `HANDOVER_PROOF`. |
| `storage_path` | `VARCHAR(255)` | No | - | Relative path (`uploads/parcel-photos/...`). |
| `original_filename`| `VARCHAR(150)` | No | - | Sanitized original filename. |
| `file_size_bytes` | `BIGINT` | No | - | Image file size (max 5 MB). |
| `content_type` | `VARCHAR(50)` | No | - | MIME type (`image/jpeg`, `image/png`, `image/webp`). |
| `checksum_sha256` | `VARCHAR(64)` | No | - | Integrity checksum. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Upload timestamp. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes(id, parcel_id, society_id)`

### 3.10 `delivery_slots`
Configured delivery windows. Capacity is strictly measured in **apartment visits / bookings**.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `slot_date` | `DATE` | No | - | Delivery date. |
| `start_time` | `TIME` | No | - | Start time (e.g. `18:30:00`). |
| `end_time` | `TIME` | No | - | End time (e.g. `19:30:00`). |
| `capacity_limit` | `INT` | No | - | Configurable capacity in **apartment visits** (no hardcoded assumption). |
| `booked_count` | `INT` | No | `0` | Active count of confirmed apartment bookings. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Whether slot is bookable. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |

- **Constraints**:
  - `uk_slot_society_time`: `UNIQUE(society_id, slot_date, start_time, end_time)`
  - Candidate key for slot reference: `UNIQUE KEY uk_slot_society_id (id, society_id)`

### 3.11 `delivery_bookings`
A resident's reservation bundling $N$ parcels for an apartment unit. Supports both doorstep runs and self-pickup.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `slot_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `delivery_slots(id)`. **Required for `DOORSTEP_DELIVERY`; must be NULL for `SELF_PICKUP`**. |
| `unit_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `apartment_units(id)`. Flat receiving packages. |
| `resident_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Booking resident. |
| `booking_type` | `VARCHAR(25)` | No | `'DOORSTEP_DELIVERY'`| Enum: `DOORSTEP_DELIVERY`, `SELF_PICKUP`. |
| `idempotency_key_hash`| `VARCHAR(64)`| No | - | SHA-256 hash of resident client `Idempotency-Key` header. |
| `request_payload_hash`| `VARCHAR(64)`| No | - | SHA-256 hash of canonical booking request JSON payload. |
| `status` | `VARCHAR(30)` | No | `'CONFIRMED'` | Enum: `CONFIRMED`, `DISPATCHED`, `COMPLETED`, `CANCELLED`, `FAILED`. |
| `delivery_notes` | `TEXT` | Yes | `NULL` | Resident instructions. |
| `dispatched_at` | `DATETIME` | Yes | `NULL` | Dispatch timestamp (doorstep only). |
| `completed_at` | `DATETIME` | Yes | `NULL` | Handover completion timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Booking creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints & Idempotency**:
  - `uk_booking_resident_idempotency`: `UNIQUE KEY uk_booking_resident_idempotency (society_id, resident_id, idempotency_key_hash)`
  - Candidate key for unit-matched bundling: `UNIQUE KEY uk_booking_society_unit (id, society_id, unit_id)`
  - Candidate key for general booking reference: `UNIQUE KEY uk_booking_society_id (id, society_id)`
  - Composite foreign key: `FOREIGN KEY (slot_id, society_id) REFERENCES delivery_slots(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (resident_id, society_id) REFERENCES users(id, society_id)`
  - **Database CHECK Constraint (Slot Independence)**:
    ```sql
    CONSTRAINT chk_booking_type_slot CHECK (
      (booking_type = 'DOORSTEP_DELIVERY' AND slot_id IS NOT NULL) OR
      (booking_type = 'SELF_PICKUP' AND slot_id IS NULL)
    )
    ```

### 3.12 `booking_parcels`
Association table linking parcels to a delivery booking.
**Relational Invariant**: Physical database constraints ensure that the booking and all bundled parcels belong to the **exact same society AND exact same apartment flat**.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)` ON DELETE CASCADE. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `society_id` | `BIGINT` | No | - | Multi-tenancy tenant key. |
| `unit_id` | `BIGINT` | No | - | Apartment flat key matching the booking and parcel. |
| `active_parcel_id`| `BIGINT` | Yes | `NULL` | **Enforces single active booking per parcel**: set to `parcel_id` when booking is active (`CONFIRMED`, `DISPATCHED`); set to `NULL` upon completion or cancellation. |
| `item_delivery_status`| `VARCHAR(30)` | No | `'PENDING'` | Enum: `PENDING`, `DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`. |
| `outcome_notes` | `VARCHAR(255)`| Yes | `NULL` | Item-level notes. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Association timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints & Invariants**:
  - `FOREIGN KEY (booking_id, society_id, unit_id) REFERENCES delivery_bookings(id, society_id, unit_id) ON DELETE CASCADE`
  - `FOREIGN KEY (parcel_id, society_id, unit_id) REFERENCES parcels(id, society_id, unit_id)`
  - `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)`
  - **CHECK Constraint (Active Parcel Consistency)**:
    ```sql
    CONSTRAINT chk_booking_parcel_active CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
    ```

### 3.13 `delivery_assignments`
Tracks staff runner assignments and reassignment history for delivery bookings.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)`. |
| `runner_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Assigned runner. |
| `assigned_by_user_id`| `BIGINT`| No | - | Foreign Key $\rightarrow$ `users(id)`. Supervisor who assigned. |
| `status` | `VARCHAR(30)` | No | `'ASSIGNED'` | Enum: `ASSIGNED`, `ACCEPTED`, `COMPLETED`, `REASSIGNED`. |
| `assigned_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Assignment time. |
| `completed_at` | `DATETIME` | Yes | `NULL` | Completion / reassignment time. |

- **Constraints**:
  - Candidate key for runner assignment reference: `UNIQUE KEY uk_assignment_booking_runner (id, booking_id, runner_id, society_id)`
  - Candidate key for assignment reference: `UNIQUE KEY uk_assignment_id_booking (id, booking_id, society_id)`
  - Candidate key for tenant reference: `UNIQUE KEY uk_assignment_society_id (id, society_id)`
  - Composite foreign key: `FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (runner_id, society_id) REFERENCES users(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (assigned_by_user_id, society_id) REFERENCES users(id, society_id)`

### 3.14 `handover_otps`
Unified NexDrop verification credential used for **both doorstep delivery and reception self-pickup**.
**History & Invariant**: Supports multiple historical OTP records per booking while guaranteeing **at most one active OTP per booking**.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)`. |
| `active_booking_id`| `BIGINT` | Yes | `NULL` | **Enforces single active OTP per booking**: equal to `booking_id` while active; set to `NULL` upon verification, expiry, lockout, or regeneration. |
| `otp_hash` | `VARCHAR(255)` | No | - | Salted BCrypt hash of the 6-digit numeric OTP. |
| `attempts_count` | `INT` | No | `0` | Number of failed verification attempts. |
| `max_attempts` | `INT` | No | `3` | Lockout threshold. |
| `status` | `VARCHAR(20)` | No | `'ACTIVE'` | Enum: `ACTIVE`, `VERIFIED`, `EXPIRED`, `LOCKED`, `SUPERSEDED`. |
| `verified_by_user_id`| `BIGINT`| Yes | `NULL` | Staff runner (doorstep) or reception staff (self-pickup). |
| `verified_at` | `DATETIME` | Yes | `NULL` | Successful verification timestamp. |
| `expires_at` | `DATETIME` | No | - | Expiration timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Issuance timestamp. |

- **Constraints**:
  - `uk_active_handover_otp`: `UNIQUE KEY uk_active_handover_otp (active_booking_id)`
  - Composite foreign key: `FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (verified_by_user_id, society_id) REFERENCES users(id, society_id)`
  - **CHECK Constraint (Active Booking Consistency)**:
    ```sql
    CONSTRAINT chk_handover_active_booking CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)
    ```

### 3.15 `delivery_attempts`
Detailed audit log of physical doorstep visits.
**Constraint Invariant**: Explicitly links to `(assignment_id, booking_id, runner_id, society_id)`, physically guaranteeing that the attempt references an assignment belonging to that exact booking and that the attempt cannot be recorded by a runner different from the assigned runner.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)`. |
| `assignment_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_assignments(id)`. Links to the exact runner assignment. |
| `runner_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Runner conducting attempt. |
| `attempt_number` | `INT` | No | `1` | Sequential attempt counter. |
| `attempt_status` | `VARCHAR(35)` | No | - | Enum: `SUCCESSFUL_HANDOVER`, `PARTIAL_HANDOVER`, `RESIDENT_UNAVAILABLE`, `INCORRECT_OTP_LIMIT`, `RESIDENT_REFUSED`. |
| `runner_notes` | `TEXT` | Yes | `NULL` | Observations at door. |
| `attempt_timestamp`| `DATETIME` | No | `CURRENT_TIMESTAMP` | Doorstep visit time. |

- **Composite Constraints**:
  - `FOREIGN KEY (assignment_id, booking_id, runner_id, society_id) REFERENCES delivery_assignments(id, booking_id, runner_id, society_id)`
  - `FOREIGN KEY (runner_id, society_id) REFERENCES users(id, society_id)`

### 3.16 `notifications`
In-app resident notification records.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `user_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Target resident. |
| `parcel_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcels(id)`. Optional associated parcel. |
| `notification_type`| `VARCHAR(40)` | No | - | Enum: `PARCEL_RECEIVED`, `COURIER_OTP_ACCESSED`, `SLOT_BOOKED`, `OUT_FOR_DELIVERY`, `DELIVERED`, `DELIVERY_FAILED`. |
| `title` | `VARCHAR(120)` | No | - | Notification title. |
| `message` | `TEXT` | No | - | Sanitized message body (no OTPs or secrets). |
| `is_read` | `BOOLEAN` | No | `FALSE` | Read status. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Dispatch timestamp. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (user_id, society_id) REFERENCES users(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`

### 3.17 `parcel_history`
Append-only immutable audit trail recording every state change in parcel custody.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `from_status` | `VARCHAR(45)` | Yes | `NULL` | Previous status. |
| `to_status` | `VARCHAR(45)` | No | - | New status. |
| `actor_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Acting user. |
| `actor_role` | `VARCHAR(30)` | No | - | Role at time of action. |
| `action_description`| `VARCHAR(255)`| No | - | Description of operational action. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Transition timestamp. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (actor_id, society_id) REFERENCES users(id, society_id)`

---

## 4. Booking Idempotency & Transaction Boundary Architecture

### 4.1 Spring Transaction Boundary Separation
In Spring Framework and JPA, when a database transaction encounters a `DuplicateKeyException`, the underlying transaction is immediately marked as **rollback-only**. Attempting to query the database within that same failed transaction will trigger an `UnexpectedRollbackException`.

To cleanly handle concurrent duplicate booking requests:
```
+-------------------------------------------------------------------------------------------------------------------------+
|                                    BOOKING IDEMPOTENCY TRANSACTION BOUNDARIES                                           |
|                                                                                                                         |
| Client Request (Idempotency-Key: <UUID>, Payload)                                                                       |
|   │                                                                                                                     |
|   ▼                                                                                                                     |
| Outer Orchestrator Service (No Active Transaction)                                                                      |
|   │                                                                                                                     |
|   ├─► STEP 1: Attempt Execution in Isolated Transaction Boundary (REQUIRES_NEW)                                         |
|   │     ├── Pre-check capacity                                                                                          |
|   │     ├── UPDATE delivery_slots SET booked_count = booked_count + 1 (if DOORSTEP_DELIVERY)                            |
|   │     ├── INSERT INTO delivery_bookings (storing idempotency_key_hash, request_payload_hash)                          |
|   │     ├── Batch INSERT INTO booking_parcels                                                                           |
|   │     └── INSERT INTO handover_otps                                                                                   |
|   │                                                                                                                     |
|   │     * IF SUCCESS: Commits transaction. Returns 201 Created.                                                         |
|   │     * IF DuplicateKeyException (on uk_booking_resident_idempotency):                                                |
|   │           Transaction 1 rolls back completely! Speculative slot capacity increment is automatically reverted!       |
|   │                                                                                                                     |
|   └─► STEP 2: On DuplicateKeyException, Outer Service initiates a Fresh Read-Only Transaction Boundary                   |
|         ├── SELECT * FROM delivery_bookings WHERE society_id = :sId AND resident_id = :rId AND idempotency_key_hash = :h |
|         ├── IF request_payload_hash == incomingPayloadHash:                                                             |
|         │     Return existing booking with HTTP 200 OK (idempotent replay, zero capacity impact).                       |
|         └── ELSE:                                                                                                       |
|               Throw MismatchedIdempotencyPayloadException -> Return HTTP 409 Conflict.                                  |
+-------------------------------------------------------------------------------------------------------------------------+
```

---

## 5. Handover OTP Lifecycle, History & Lockout Rules

To support regeneration while preserving full historical attempt counters and verification logs:

```
+-----------------------------------------------------------------------------------------------------------------------------------------+
|                                                  HANDOVER OTP LIFECYCLE & HISTORY                                                       |
|                                                                                                                                         |
| 1. Initial Issuance (Upon Booking Confirmation):                                                                                        |
|    - Server generates 6-digit code via SecureRandom.                                                                                    |
|    - Computes BCrypt hash.                                                                                                              |
|    - Computes `expires_at` via 4-part rule:                                                                                             |
|        * Future slot: `expires_at = slot.date + slot.endTime`                                                                           |
|        * Past/elapsed slot: `expires_at = NOW() + 2 hours` (approved grace period for delayed runs)                                     |
|        * Slotless booking: `expires_at = NOW() + 24 hours`                                                                              |
|        * Explicit expiry: honors caller-requested timestamp                                                                             |
|    - INSERT INTO handover_otps: `active_booking_id = booking_id`, `status = 'ACTIVE'`, `attempts_count = 0`.                         |
|                                                                                                                                         |
| 2. Verification Attempt (At Doorstep or Reception Desk):                                                                                |
|    - Rate Limiting: Max 5 verification attempts per minute per runner/terminal.                                                         |
|    - Expiry Check: If `expires_at < NOW()`, rejects with HTTP 410 Gone; marks `status = 'EXPIRED'`, `active_booking_id = NULL`.          |
|    - Failed entry: `attempts_count = attempts_count + 1`.                                                                               |
|    - If `attempts_count >= 3`:                                                                                                          |
|        UPDATE handover_otps SET status = 'LOCKED', active_booking_id = NULL WHERE id = :otpId;                                         |
|    - Successful entry:                                                                                                                  |
|        UPDATE handover_otps SET status = 'VERIFIED', active_booking_id = NULL, verified_at = NOW(), verified_by_user_id = :userId;       |
|                                                                                                                                         |
| 3. Regeneration & Anti-Bypass Rules:                                                                                                    |
|    - Terminal State Invariant: Once an OTP is `VERIFIED`, `EXPIRED`, `LOCKED`, or `SUPERSEDED`, it can never revert to `ACTIVE`.        |
|    - Anti-Bypass Rule: If an active OTP is `LOCKED`, resident self-service regeneration is prohibited. Regeneration requires             |
|      staff/supervisor override to prevent an attacker from bypassing the 3-attempt lockout.                                             |
|    - Transaction Boundary:                                                                                                              |
|        a. UPDATE handover_otps SET status = 'SUPERSEDED', active_booking_id = NULL                                                      |
|           WHERE booking_id = :bookingId AND active_booking_id IS NOT NULL;                                                              |
|        b. INSERT new handover_otps: `active_booking_id = booking_id`, `status = 'ACTIVE'`, `attempts_count = 0`.                         |
|                                                                                                                                         |
| * Invariant: `UNIQUE KEY uk_active_handover_otp (active_booking_id)` and `CHECK (active_booking_id IS NULL OR                            |
|   active_booking_id = booking_id)` physically prevent multiple active OTPs and cross-booking linkage.                                   |
+-----------------------------------------------------------------------------------------------------------------------------------------+
```

---

## 6. Atomic Cancellation & Slot Capacity Boundary

```sql
-- Inside a single Spring @Transactional service method:

-- 1. Conditionally transition booking status to CANCELLED:
UPDATE delivery_bookings 
SET status = 'CANCELLED' 
WHERE id = :bookingId AND status = 'CONFIRMED';
-- If rows affected == 0: Throw IllegalBookingStateException (triggers rollback).
-- This ensures a repeated cancellation request cannot succeed twice.

-- 2. If booking_type == 'DOORSTEP_DELIVERY': Decrement slot capacity conditionally:
UPDATE delivery_slots 
SET booked_count = booked_count - 1 
WHERE id = :slotId AND booked_count > 0;

-- 3. If booking_type == 'SELF_PICKUP': Slot capacity query is completely skipped.

-- 4. Invalidate active handover OTP and unbind bundled parcels:
UPDATE handover_otps SET active_booking_id = NULL, status = 'SUPERSEDED' WHERE booking_id = :bookingId AND active_booking_id IS NOT NULL;
UPDATE booking_parcels SET active_parcel_id = NULL WHERE booking_id = :bookingId;
UPDATE parcels SET status = 'RECEIVED_AT_RECEPTION' WHERE id IN (:parcelIds);
-- If any statement fails, the entire transaction rolls back cleanly.
```

---

## 7. Migration Strategy — Flyway (`ACCEPTED`)

- **Tool**: **Flyway** (`ACCEPTED` in ADR-010).
- **Minimum Requirements & Compatibility**:
  - Target Database: **MySQL 8.0.28+** or **MySQL 8.4 LTS** (InnoDB engine, supporting atomic DDL, functional indexes, and `CHECK` constraints).
  - Maven Dependencies: `org.flywaydb:flyway-core` and `org.flywaydb:flyway-mysql` (Flyway 10.x/11.x).
  - Executed on Spring Boot startup via standard datasource connection.
- **SQL Migration Naming Convention**:
  - Format: `V<Version>__<Description>.sql` (strictly double underscore).
  - Baseline Schema: `src/main/resources/db/migration/V1__initial_schema.sql`.
  - Future Incremental Migrations: `V2__add_feature_x.sql`.
- **Execution Rule**: No migration files will be created until execution begins in Phase 2 implementation.

---

## 8. Parcel Lifecycle State Machine & Restriction Separation

```
+--------------------------------------------------------------------------------------------------+
|                                    PARCEL LIFECYCLE STATE MACHINE                                |
|                                                                                                  |
|                              [ EXPECTED ]                                                        |
|                                   │                                                              |
|        ┌──────────────────────────┼──────────────────────────────┐                               |
|        ▼                          ▼                              ▼                               |
|  (Standard delivery)        (Open-Box required)         (Customer-Only delivery)                 |
|  Reception intake ok        Resident summoned           Resident summoned                        |
|        │                          │                              │                               |
|        ▼                          ▼                              ▼                               |
| [ RECEIVED_AT_RECEPTION ]   [ DELIVERED_DIRECT_RESIDENT_CONFIRMED ]◄─┘                           |
|        │                                                                                         |
|        ├──► (Resident books Self-Pickup) ──► [ READY_FOR_PICKUP ]                                |
|        │                                             │                                           |
|        │                                             ▼                                           |
|        │                                [ COLLECTED_AT_RECEPTION ]                               |
|        ▼ (Resident books Doorstep Run)                                                           |
| [ SCHEDULED_FOR_DELIVERY ]                                                                       |
|        │                                                                                         |
|        ▼ (Runner dispatched)                                                                     |
| [ OUT_FOR_DELIVERY ]                                                                             |
|        │                                                                                         |
|        ├──► [ DELIVERED_TO_DOORSTEP ] (Handover OTP verified at door)                            |
|        │                                                                                         |
|        └──► [ DELIVERY_FAILED ] (Resident unavailable / item rejected)                           |
|                     │                                                                            |
|                     ▼ (Returned to reception desk)                                               |
|             [ RETURNED_TO_STORAGE ] ──► Reschedule new slot / Self-pickup                        |
+--------------------------------------------------------------------------------------------------+
```

### Complete Separation of Restrictions vs Lifecycle Status:
- **`delivery_restriction` Column** (Immutable Carrier/Merchant Requirement):
  - `STANDARD`: Standard packaging; reception intake and holding permitted.
  - `OPEN_BOX`: Mandatory customer inspection/unboxing; reception intake prohibited.
  - `CUSTOMER_ONLY`: Named recipient presence required; reception intake prohibited.
- **`status` Column** (Dynamic Physical Custody State):
  - `EXPECTED`: Pre-registered prior to arrival.
  - `RECEIVED_AT_RECEPTION`: Physically checked in to holding rack (`RACK-X-YY`).
  - `SCHEDULED_FOR_DELIVERY`: Resident reserved a doorstep delivery slot.
  - `READY_FOR_PICKUP`: Resident booked self-pickup at reception desk.
  - `OUT_FOR_DELIVERY`: Runner checked out parcel on active doorstep run.
  - `DELIVERED_TO_DOORSTEP`: Handover OTP verified at resident doorstep.
  - `COLLECTED_AT_RECEPTION`: Handover OTP verified at reception desk.
  - `DELIVERY_FAILED`: Resident unavailable or item refused at doorstep.
  - `RETURNED_TO_STORAGE`: Re-intake logged after failed delivery run.
  - `DELIVERED_DIRECT_RESIDENT_CONFIRMED`: Direct customer receipt confirmed by resident.

---

## 9. Approved versus Unresolved Decisions

### 9.1 Approved Architectural Baselines
- **User Identity Model**: One user account belongs to strictly one society (MVP). Multiple resident accounts per apartment supported. Phone number unique per society `UNIQUE(society_id, phone_number)`.
- **Booking Types**: `DOORSTEP_DELIVERY` (requires slot) and `SELF_PICKUP` (slot is `NULL`, does not consume slot capacity). Database `CHECK` constraint enforced.
- **Composite Constraints**: Database physically guarantees:
  - Booking and parcel share the same society and apartment unit.
  - Photo intake belongs to the referenced parcel and society.
  - OTP access log delegation and parcel reference the same parcel.
  - Delivery attempt references an assignment of that exact booking.
  - Active parcel ID and active booking ID can never point to a different record than their primary parent.
- **Booking Idempotency**: Handled across two distinct Spring transaction boundaries to prevent rollback-only failure on duplicate-key replays.
- **Atomic Cancellation**: Conditional single-transaction status transition and slot release; self-pickup bookings skip slot decrements.
- **Handover OTP History**: Multiple historical records per booking; single active OTP guaranteed via `UNIQUE(active_booking_id)`. Anti-bypass rule prevents resident regeneration of locked OTPs.
- **Migration Framework**: Flyway accepted for versioned SQL migrations.

### 9.2 Unresolved Decisions (Marked TBD)
1. **Self-Pickup Scheduling Requirements `[TBD]`**: Whether self-pickup requires scheduling a specific desk pickup window or operates as walk-in during reception desk hours.
2. **One-Time Access Recovery Window Duration `[PROPOSED]`**: 60 seconds proposed for staff mobile network recovery.
3. **Parcel Condition Photo Retention Window `[TBD]`**: Proposed 30-day retention prior to asset archiving.
