# Database Design & Architecture

This document specifies the finalized relational database architecture for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Phase 2 Status: `[PRE-IMPLEMENTATION AUDITED ARCHITECTURAL DESIGN]`**  
> Target Database: **MySQL 8.0+** using the **InnoDB** storage engine.  
> **Database Migration Framework: Flyway (`ACCEPTED` in ADR-010).**  
> This specification reflects the pre-implementation audit findings: complete separation of parcel delivery restrictions from lifecycle status, verified candidate keys for all composite foreign keys, booking idempotency duplicate-key race rollback recovery, database-level CHECK constraints ensuring `SELF_PICKUP` never consumes delivery slot capacity, and handover OTP history with rate limiting.

---

## 1. Entity Architecture & Consolidation Decisions

The 17 normalized relational entities supporting the end-to-end apartment parcel lifecycle:

| Table Name | Status | Architectural Rationale & Responsibility |
| :--- | :---: | :--- |
| `societies` | **Retained** | Root tenant entity representing the residential apartment complex (`society_id`). |
| `buildings` | **Retained** | Towers, blocks, or wings within a society (e.g. "Tower A"). Candidate key `(id, society_id)`. |
| `apartment_units` | **Retained** | Specific flat/residence. Destination for doorstep runs. Candidate key `(id, society_id)`. |
| `users` | **Finalized** | **MVP Identity**: One user account belongs to strictly one society. Multiple resident accounts may link to the same apartment flat. Phone number is unique within society: `UNIQUE(society_id, phone_number)`. Global multi-society accounts are deferred. |
| `parcels` | **Finalized** | Master tracked package entity. Bound to apartment unit via candidate key `(id, society_id, unit_id)`. **Restrictions (`delivery_restriction`) are strictly separated from custody lifecycle (`status`).** |
| `courier_otp_delegations` | **Finalized** | **Delegation history with single-active invariant**: Stores AES-256-GCM encrypted courier OTPs. Enforces at most one active delegation or open recovery window per parcel via `UNIQUE(active_parcel_id)`. Candidate key `(id, society_id)`. |
| `otp_access_logs` | **Finalized** | Immutable audit log capturing staff ID, timestamp, and **SHA-256 hashed idempotency key** allowing bounded recovery. Resident notified strictly on initial access. |
| `parcel_intakes` | **Finalized** | Reception physical custody check-in. Supports both `INITIAL_RECEIPT` and `RETURN_TO_STORAGE`. Candidate key `(id, society_id)`. |
| `parcel_photos` | **Finalized** | Image metadata (relative storage paths, MIME types, SHA-256 checksums). References `(parcel_id, society_id)` and optional `(intake_id, society_id)`. |
| `delivery_slots` | **Finalized** | Delivery windows. **Capacity metric is strictly apartment visits / bookings** (configurable limit). Consumed strictly by `DOORSTEP_DELIVERY`. Candidate key `(id, society_id)`. |
| `delivery_bookings` | **Finalized** | Supports both `booking_type = 'DOORSTEP_DELIVERY'` (requires slot) and `'SELF_PICKUP'` (`slot_id = NULL`, zero slot capacity consumed) via database `CHECK` constraint. Enforces **booking idempotency** via resident-scoped payload hash. Candidate key `(id, society_id, unit_id)`. |
| `booking_parcels` | **Finalized** | Association table linking parcels to bookings. **Enforces that booking and parcel belong to the exact same society and apartment flat** via composite FK `(booking_id, society_id, unit_id)` and `(parcel_id, society_id, unit_id)`. |
| `delivery_assignments`| **Finalized** | Discrete runner assignment history per booking. Enforces candidate key `(id, booking_id, society_id)`. |
| `handover_otps` | **Finalized** | **Handover OTP History**: Supports multiple OTP generations per booking over time (preserves expired/consumed records) while guaranteeing **at most one active OTP per booking** via `UNIQUE(active_booking_id)`. Rate limited and unified for doorstep and self-pickup. |
| `delivery_attempts` | **Finalized** | Detailed doorstep visit audit log. **Enforces composite FK `(assignment_id, booking_id, society_id)`**, physically guaranteeing that an attempt references an assignment belonging to that exact booking. |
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

    PARCEL_INTAKES ||--o{ PARCEL_PHOTOS : documents
    COURIER_OTP_DELEGATIONS ||--o{ OTP_ACCESS_LOGS : logs_view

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
| `active_parcel_id` | `BIGINT` | Yes | `NULL` | **Enforces single-active invariant**: Equal to `parcel_id` while delegation or recovery window is active; set to `NULL` upon intake, expiry, or revocation. |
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
  - Candidate key for audit reference: `UNIQUE KEY uk_delegation_society_id (id, society_id)`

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
  - Composite foreign key: `FOREIGN KEY (delegation_id, society_id) REFERENCES courier_otp_delegations(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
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
  - Candidate key for photo reference: `UNIQUE KEY uk_intake_society_id (id, society_id)`

### 3.9 `parcel_photos`
Metadata for photographs taken during intake, damage inspection, or delivery.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `intake_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcel_intakes(id)`. |
| `photo_type` | `VARCHAR(30)` | No | `'INTAKE_CONDITION'`| Enum: `INTAKE_CONDITION`, `SHIPPING_LABEL`, `DAMAGE_PROOF`, `HANDOVER_PROOF`. |
| `storage_path` | `VARCHAR(255)` | No | - | Relative path (`uploads/parcel-photos/...`). |
| `original_filename`| `VARCHAR(150)` | No | - | Sanitized original filename. |
| `file_size_bytes` | `BIGINT` | No | - | Image file size (max 5 MB). |
| `content_type` | `VARCHAR(50)` | No | - | MIME type (`image/jpeg`, `image/png`, `image/webp`). |
| `checksum_sha256` | `VARCHAR(64)` | No | - | Integrity checksum. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Upload timestamp. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (parcel_id, society_id) REFERENCES parcels(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (intake_id, society_id) REFERENCES parcel_intakes(id, society_id)`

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

- **Unit-Matching Composite Foreign Keys**:
  - `FOREIGN KEY (booking_id, society_id, unit_id) REFERENCES delivery_bookings(id, society_id, unit_id) ON DELETE CASCADE`
  - `FOREIGN KEY (parcel_id, society_id, unit_id) REFERENCES parcels(id, society_id, unit_id)`
  - `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)`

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

### 3.15 `delivery_attempts`
Detailed audit log of physical doorstep visits.
**Constraint Invariant**: Explicitly links to `(assignment_id, booking_id, society_id)`, physically guaranteeing that the attempt references an assignment belonging to that exact booking.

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
  - `FOREIGN KEY (assignment_id, booking_id, society_id) REFERENCES delivery_assignments(id, booking_id, society_id)`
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

## 4. Booking Idempotency, Concurrency & Duplicate-Key Race Resolution

To prevent duplicate bookings and double-consumption of slot capacity under high concurrency (e.g. mobile retries or double-taps):

### 4.1 Idempotency Key & Payload Hash Verification
1. The resident mobile client sends:
   - Header: `Idempotency-Key: <UUID>`
   - JSON Request Payload containing `bookingType`, `slotId` (if doorstep), and `parcelIds: [...]`.
2. The server computes:
   - `idempotency_key_hash = SHA256(header)`
   - `request_payload_hash = SHA256(canonicalJson(payload))`
3. The server queries `delivery_bookings` for an existing record with `(society_id, resident_id, idempotency_key_hash)`:
   - **Case A: Matching Record with Identical Payload Hash**:
     - Returns the existing booking record (`HTTP 200 OK`) and associated bundled parcel statuses.
     - **Capacity is NOT touched.**
   - **Case B: Matching Record with Different Payload Hash**:
     - The client reused an idempotency key with altered parameters.
     - Rejects with `HTTP 409 Conflict` (`MismatchedIdempotencyPayloadException`).
   - **Case C: No Record Exists (New Booking)**:
     - Proceeds to atomic transaction boundary.

### 4.2 Concurrent Duplicate-Key Race Resolution
If two identical requests arrive simultaneously on parallel threads (Thread 1 and Thread 2):
1. Both threads find no existing booking and attempt to insert into `delivery_bookings`.
2. If `DOORSTEP_DELIVERY`, both threads execute the speculative slot capacity reservation:
   ```sql
   UPDATE delivery_slots
   SET booked_count = booked_count + 1
   WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE;
   ```
3. Thread 1 commits the insert into `delivery_bookings`.
4. Thread 2 attempts to insert and triggers a database `DuplicateKeyException` on `UNIQUE KEY uk_booking_resident_idempotency (society_id, resident_id, idempotency_key_hash)`.
5. **Automatic Rollback**:
   - The database exception immediately triggers a **full transaction rollback** for Thread 2.
   - Thread 2's speculative slot capacity increment is **automatically rolled back** by MySQL InnoDB.
   - Slot capacity is therefore incremented **exactly once**.
6. **Graceful Replay Recovery**:
   - Thread 2 catches the `DuplicateKeyException`, queries for the booking committed by Thread 1, verifies that the payload hashes match, and returns Thread 1's booking with `HTTP 200 OK`.

---

## 5. Handover OTP Lifecycle, History & Rate Limiting

To support regeneration while preserving full historical attempt counters and verification logs:

```
+-----------------------------------------------------------------------------------------------------------------------------------------+
|                                                  HANDOVER OTP LIFECYCLE & HISTORY                                                       |
|                                                                                                                                         |
| 1. Initial Issuance (Upon Booking Confirmation):                                                                                        |
|    - Server generates 6-digit code via SecureRandom.                                                                                    |
|    - Computes BCrypt hash.                                                                                                              |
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
| 3. Regeneration Protocol (Upon Resident Reset or Lockout Recovery):                                                                    |
|    - Single ACID Transaction:                                                                                                           |
|        a. If an existing active OTP exists:                                                                                             |
|           UPDATE handover_otps SET status = 'SUPERSEDED', active_booking_id = NULL                                                      |
|           WHERE booking_id = :bookingId AND active_booking_id IS NOT NULL;                                                              |
|        b. INSERT new handover_otps: `active_booking_id = booking_id`, `status = 'ACTIVE'`, `attempts_count = 0`.                         |
|                                                                                                                                         |
| * Invariant: `UNIQUE KEY uk_active_handover_otp (active_booking_id)` physically prevents more than 1 active OTP at any time.            |
+-----------------------------------------------------------------------------------------------------------------------------------------+
```

---

## 6. Migration Strategy — Flyway (`ACCEPTED`)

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

## 7. Parcel Lifecycle State Machine & Restriction Separation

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

## 8. Approved versus Unresolved Decisions

### 8.1 Approved Architectural Baselines
- **User Identity Model**: One user account belongs to strictly one society (MVP). Multiple resident accounts per apartment supported. Phone number unique per society `UNIQUE(society_id, phone_number)`.
- **Booking Types**: `DOORSTEP_DELIVERY` (requires slot) and `SELF_PICKUP` (slot is `NULL`, does not consume slot capacity). Database `CHECK` constraint enforced.
- **Composite Constraints**: Database physically guarantees booking and parcel share the same society and apartment unit, assignment belongs to booking, and attempt belongs to assignment.
- **Booking Idempotency**: Scoped to resident and society; SHA-256 idempotency key hash and payload hash; duplicate-key race rollback recovery.
- **Handover OTP History**: Multiple historical records per booking; single active OTP guaranteed via `UNIQUE(active_booking_id)`.
- **Migration Framework**: Flyway accepted for versioned SQL migrations.

### 8.2 Unresolved Decisions (Marked TBD)
1. **Self-Pickup Scheduling Requirements `[TBD]`**: Whether self-pickup requires scheduling a specific desk pickup window or operates as walk-in during reception desk hours.
2. **One-Time Access Recovery Window Duration `[PROPOSED]`**: 60 seconds proposed for staff mobile network recovery.
3. **Parcel Condition Photo Retention Window `[TBD]`**: Proposed 30-day retention prior to asset archiving.
