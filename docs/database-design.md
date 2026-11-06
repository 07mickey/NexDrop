# Database Design & Architecture

This document specifies the finalized relational database architecture for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Phase 2 Status: `[PROPOSED ARCHITECTURAL SPECIFICATION - PENDING STAKEHOLDER SIGN-OFF]`**  
> Target Database: **MySQL 8.0+** using the **InnoDB** storage engine.  
> This specification incorporates all review feedback regarding idempotent access recovery with SHA-256 hashed keys, active delegation uniqueness boundaries, apartment-visit capacity metrics, unified handover OTP for doorstep and self-pickup, resident-reported direct deliveries, multi-society user identity scoping, and strict composite foreign-key tenant isolation. No physical tables or migrations are executed until this architecture receives final approval.

---

## 1. Entity Architecture & Consolidation Decisions

The 17 normalized relational entities supporting the end-to-end apartment parcel lifecycle:

| Table Name | Status | Architectural Rationale & Responsibility |
| :--- | :---: | :--- |
| `societies` | **Retained** | Root tenant entity representing the residential apartment complex (`society_id`). |
| `buildings` | **Retained** | Towers, blocks, or wings within a society (e.g. "Tower A"). Composite key `(id, society_id)`. |
| `apartment_units` | **Retained** | Specific flat/residence. Destination for doorstep runs. Composite key `(id, society_id)`. |
| `users` | **Revised** | Unified user accounts (`RESIDENT`, `RECEPTION`, `RUNNER`, `ADMIN`). Scoped by `(society_id, phone_number)` to support multi-society residency and shared household accounts. |
| `parcels` | **Revised** | Master tracked package entity. Supports `STANDARD`, `OPEN_BOX`, and `CUSTOMER_ONLY` restrictions, and resident-reported direct delivery confirmation. |
| `courier_otp_delegations` | **Revised** | **Delegation history with single-active invariant**: Stores AES-256-GCM encrypted courier OTPs. Enforces at most one active delegation or open recovery window per parcel via `UNIQUE(active_parcel_id)`. |
| `otp_access_logs` | **Revised** | Immutable audit log capturing staff ID, timestamp, and **SHA-256 hashed idempotency key** allowing bounded recovery. Resident notified only on initial access. |
| `parcel_intakes` | **Revised** | Reception physical custody check-in. Supports both `INITIAL_RECEIPT` and `RETURN_TO_STORAGE`. Bound to society staff via composite foreign keys. |
| `parcel_photos` | **Retained** | Image metadata (relative storage paths, MIME types, SHA-256 checksums). |
| `delivery_slots` | **Revised** | Delivery time windows. **Capacity metric is strictly apartment visits/bookings** (configurable per slot; no assumed 15–20 limit). |
| `delivery_bookings` | **Revised** | Apartment unit slot reservation bundling $N$ parcels into one apartment visit stop. Composite key `(id, society_id)`. |
| `booking_parcels` | **Retained** | Association entity linking parcels to bookings. Tracks **item-level delivery outcomes** (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`). |
| `delivery_assignments`| **Revised** | Discrete runner assignment history per booking (`ASSIGNED`, `ACCEPTED`, `COMPLETED`, `REASSIGNED`). Composite key `(id, society_id)`. |
| `handover_otps` | **Revised** | Unified NexDrop verification credential used for **both doorstep delivery and self-pickup**. Salted BCrypt hash; lockout after 3 failed tries. |
| `delivery_attempts` | **Revised** | Detailed doorstep visit audit log. **Explicitly links to `assignment_id`** to identify the assigned runner responsible for the attempt. |
| `notifications` | **Revised** | In-app alerts bound to user and society via composite foreign keys. |
| `parcel_history` | **Revised** | Append-only audit trail recording every state change, reason, and actor within the society. |

---

## 2. Entity-Relationship Diagram (ERD)

```mermaid
erDiagram
    SOCIETIES ||--o{ BUILDINGS : contains
    SOCIETIES ||--o{ USERS : houses_or_employs
    SOCIETIES ||--o{ DELIVERY_SLOTS : schedules
    BUILDINGS ||--o{ APARTMENT_UNITS : contains
    APARTMENT_UNITS ||--o{ USERS : houses
    APARTMENT_UNITS ||--o{ PARCELS : receives
    APARTMENT_UNITS ||--o{ DELIVERY_BOOKINGS : reserves

    USERS ||--o{ PARCELS : registers
    USERS ||--o{ PARCEL_INTAKES : inspects
    USERS ||--o{ OTP_ACCESS_LOGS : views_otp
    USERS ||--o{ DELIVERY_ASSIGNMENTS : assigned_runner
    USERS ||--o{ NOTIFICATIONS : receives

    PARCELS ||--o{ COURIER_OTP_DELEGATIONS : has_history
    PARCELS ||--o{ PARCEL_INTAKES : checked_in
    PARCELS ||--o{ BOOKING_PARCELS : bundled_in
    PARCELS ||--o{ PARCEL_HISTORY : audits

    PARCEL_INTAKES ||--o{ PARCEL_PHOTOS : documents
    COURIER_OTP_DELEGATIONS ||--o{ OTP_ACCESS_LOGS : logs_view

    DELIVERY_SLOTS ||--o{ DELIVERY_BOOKINGS : allocates
    DELIVERY_BOOKINGS ||--o{ BOOKING_PARCELS : contains
    DELIVERY_BOOKINGS ||--o{ DELIVERY_ASSIGNMENTS : assigned_to
    DELIVERY_BOOKINGS ||--o| HANDOVER_OTPS : secured_by

    DELIVERY_ASSIGNMENTS ||--o{ DELIVERY_ATTEMPTS : executes_attempt
    DELIVERY_BOOKINGS ||--o{ DELIVERY_ATTEMPTS : logs_attempt
```

---

## 3. Final 17-Table Data Dictionary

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
  - Composite key for multi-tenancy reference: `UNIQUE KEY uk_building_society_id (id, society_id)`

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
  - Composite key for unit reference: `UNIQUE KEY uk_unit_society_id (id, society_id)`

### 3.4 `users`
Accounts for residents, reception staff, runners, and administrators. Supports multi-society membership and shared household accounts.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `unit_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `apartment_units(id)`. Null for staff/admins. |
| `phone_number` | `VARCHAR(20)` | No | - | Primary login identifier. |
| `email` | `VARCHAR(100)` | Yes | `NULL` | Optional secondary contact/identifier. |
| `password_hash` | `VARCHAR(255)` | No | - | Salted BCrypt password hash. |
| `full_name` | `VARCHAR(100)` | No | - | User display name. |
| `role` | `VARCHAR(30)` | No | - | Enum: `RESIDENT`, `RECEPTION`, `RUNNER`, `ADMIN`. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Account active status. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Account creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints**:
  - `uk_users_society_phone`: `UNIQUE(society_id, phone_number)` — Scoped per society so a user can reside or own flats across multiple societies without key collision.
  - `uk_users_society_email`: `UNIQUE(society_id, email)` — Scoped per society for optional email addresses.
  - Composite foreign key: `FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units(id, society_id)`
  - Composite key for user reference: `UNIQUE KEY uk_user_society_id (id, society_id)`
  - **Shared Households**: Multiple users can reference the same `(unit_id, society_id)`, allowing family members or flatmates to have distinct logins.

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
| `delivery_restriction` | `VARCHAR(30)` | No | `'STANDARD'` | Enum: `STANDARD`, `OPEN_BOX`, `CUSTOMER_ONLY`. |
| `status` | `VARCHAR(45)` | No | `'EXPECTED'` | Lifecycle enum (see Section 8). |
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
  - Composite key for parcel reference: `UNIQUE KEY uk_parcel_society_id (id, society_id)`

### 3.6 `courier_otp_delegations`
Stores resident-delegated courier OTPs with full historical reauthorizations and concurrency-safe single-active enforcement.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `active_parcel_id` | `BIGINT` | Yes | `NULL` | **Enforces single-active invariant**: Equal to `parcel_id` while delegation or recovery window is active; set to `NULL` upon full completion, expiry, or revocation. |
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

- **Single-Active Invariant Constraint**:
  - `uk_active_otp_per_parcel`: `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`
  - *Mechanism*: `active_parcel_id` holds `parcel_id` while status is `PENDING` AND while status is `ACCESSED` with an open recovery window (`recovery_expires_at > NOW()`). An older recovery window is atomically invalidated (`recovery_expires_at = CURRENT_TIMESTAMP`, `status = 'REVOKED'`, `active_parcel_id = NULL`) if the resident issues a new delegation.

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
  - Composite foreign key: `FOREIGN KEY (staff_id, society_id) REFERENCES users(id, society_id)`

### 3.9 `parcel_photos`
Metadata for photographs taken during intake, damage inspection, or delivery.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `intake_id` | `BIGINT` | Yes | `NULL` | Foreign Key $\rightarrow$ `parcel_intakes(id)`. |
| `photo_type` | `VARCHAR(30)` | No | `'INTAKE_CONDITION'`| Enum: `INTAKE_CONDITION`, `SHIPPING_LABEL`, `DAMAGE_PROOF`, `HANDOVER_PROOF`. |
| `storage_path` | `VARCHAR(255)` | No | - | Relative path (`uploads/parcel-photos/...`). |
| `original_filename`| `VARCHAR(150)` | No | - | Sanitized original filename. |
| `file_size_bytes` | `BIGINT` | No | - | Image file size (max 5 MB). |
| `content_type` | `VARCHAR(50)` | No | - | MIME type (`image/jpeg`, `image/png`, `image/webp`). |
| `checksum_sha256` | `VARCHAR(64)` | No | - | Integrity checksum. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Upload timestamp. |

### 3.10 `delivery_slots`
Configured delivery windows. Capacity is strictly measured in **apartment visits/bookings**.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `slot_date` | `DATE` | No | - | Delivery date. |
| `start_time` | `TIME` | No | - | Start time (e.g. `18:30:00`). |
| `end_time` | `TIME` | No | - | End time (e.g. `19:30:00`). |
| `capacity_limit` | `INT` | No | - | Configurable capacity in **apartment visits** (no fixed assumption). |
| `booked_count` | `INT` | No | `0` | Active count of confirmed apartment bookings. |
| `is_active` | `BOOLEAN` | No | `TRUE` | Whether slot is bookable. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Creation timestamp. |

- **Constraints**:
  - `uk_slot_society_time`: `UNIQUE(society_id, slot_date, start_time, end_time)`
  - Composite key for slot reference: `UNIQUE KEY uk_slot_society_id (id, society_id)`

### 3.11 `delivery_bookings`
A resident's reservation of a slot for an apartment unit, bundling $N$ parcels into one doorstep visit stop.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `slot_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_slots(id)`. |
| `unit_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `apartment_units(id)`. |
| `resident_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. |
| `status` | `VARCHAR(30)` | No | `'CONFIRMED'` | Enum: `CONFIRMED`, `DISPATCHED`, `COMPLETED`, `CANCELLED`, `FAILED`. |
| `delivery_notes` | `TEXT` | Yes | `NULL` | Resident instructions. |
| `dispatched_at` | `DATETIME` | Yes | `NULL` | Dispatch timestamp. |
| `completed_at` | `DATETIME` | Yes | `NULL` | Completion timestamp. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Booking creation timestamp. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints**:
  - Composite key for booking reference: `UNIQUE KEY uk_booking_society_id (id, society_id)`
  - Composite foreign key: `FOREIGN KEY (slot_id, society_id) REFERENCES delivery_slots(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (resident_id, society_id) REFERENCES users(id, society_id)`

### 3.12 `booking_parcels`
Association table linking parcels to a delivery booking, maintaining item-level delivery outcomes.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)` ON DELETE CASCADE. |
| `parcel_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `parcels(id)`. |
| `active_parcel_id`| `BIGINT` | Yes | `NULL` | **Enforces single active booking per parcel**: set to `parcel_id` when booking is active (`CONFIRMED`, `DISPATCHED`); set to `NULL` upon completion or cancellation. |
| `item_delivery_status`| `VARCHAR(30)` | No | `'PENDING'` | Enum: `PENDING`, `DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`. |
| `outcome_notes` | `VARCHAR(255)`| Yes | `NULL` | Item-level notes. |
| `updated_at` | `DATETIME` | No | `CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP` | Modification timestamp. |

- **Constraints**:
  - `uk_active_booking_parcel`: `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)`

### 3.13 `delivery_assignments`
Tracks runner assignments and reassignment history for delivery bookings.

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
  - Composite key for assignment reference: `UNIQUE KEY uk_assignment_society_id (id, society_id)`
  - Composite foreign key: `FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (runner_id, society_id) REFERENCES users(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (assigned_by_user_id, society_id) REFERENCES users(id, society_id)`

### 3.14 `handover_otps`
Unified NexDrop verification credential used for **both doorstep delivery and reception self-pickup**.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)`. Unique per booking. |
| `otp_hash` | `VARCHAR(255)` | No | - | Salted BCrypt hash of the 6-digit numeric OTP. |
| `attempts_count` | `INT` | No | `0` | Number of failed verification attempts. |
| `max_attempts` | `INT` | No | `3` | Lockout threshold. |
| `status` | `VARCHAR(20)` | No | `'ACTIVE'` | Enum: `ACTIVE`, `VERIFIED`, `EXPIRED`, `LOCKED`. |
| `verified_by_runner_id`| `BIGINT`| Yes| `NULL` | Foreign Key $\rightarrow$ `users(id)`. Staff/runner verifying OTP. |
| `verified_at` | `DATETIME` | Yes | `NULL` | Successful verification timestamp. |
| `expires_at` | `DATETIME` | No | - | Expiration timestamp matching slot window. |
| `created_at` | `DATETIME` | No | `CURRENT_TIMESTAMP` | Issuance timestamp. |

- **Constraints**:
  - `uk_handover_booking`: `UNIQUE(booking_id)`

### 3.15 `delivery_attempts`
Detailed audit log of physical doorstep handover visits. **Identifies the specific delivery assignment** responsible for the attempt.

| Column | Data Type | Nullable | Default | Description / Constraints |
| :--- | :--- | :---: | :---: | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | - | Primary Key. |
| `society_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `societies(id)`. |
| `booking_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_bookings(id)`. |
| `assignment_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `delivery_assignments(id)`. Links to the responsible runner assignment. |
| `runner_id` | `BIGINT` | No | - | Foreign Key $\rightarrow$ `users(id)`. Runner conducting attempt. |
| `attempt_number` | `INT` | No | `1` | Sequential attempt counter. |
| `attempt_status` | `VARCHAR(35)` | No | - | Enum: `SUCCESSFUL_HANDOVER`, `PARTIAL_HANDOVER`, `RESIDENT_UNAVAILABLE`, `INCORRECT_OTP_LIMIT`, `RESIDENT_REFUSED`. |
| `runner_notes` | `TEXT` | Yes | `NULL` | Observations at door. |
| `attempt_timestamp`| `DATETIME` | No | `CURRENT_TIMESTAMP` | Doorstep visit time. |

- **Constraints**:
  - Composite foreign key: `FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (assignment_id, society_id) REFERENCES delivery_assignments(id, society_id)`
  - Composite foreign key: `FOREIGN KEY (runner_id, society_id) REFERENCES users(id, society_id)`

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
  - Composite foreign key: `FOREIGN KEY (actor_id, society_id) REFERENCES users(id, society_id)`

---

## 4. Corrected Courier OTP State Transitions & Recovery Protocol

### 4.1 Distinction Between the Three Expiry Concepts
1. **External Courier OTP Validity**: Governed strictly by the external e-commerce merchant/courier. NexDrop has no external integration to know when this expires; NexDrop **never** invents arbitrary courier expiry periods.
2. **NexDrop Resident Authorisation Validity**: Controlled by the resident. Remains valid while `status = 'PENDING'` or during an active recovery window. Terminates when physically consumed, explicitly revoked, or atomically superseded by reauthorization.
3. **One-Time Access Recovery Window `[PROPOSED]`**: A short, bounded internal window (`first_accessed_at + 60s` `[PROPOSED]`), strictly bound to the authenticated staff ID and hashed idempotency key, protecting against mobile network packet drops.

### 4.2 Exact State Transitions & Active Parcel Invariant Boundary
To ensure that an old delegation does **not** become inactive for database uniqueness purposes while its recovery window is still open (unless atomically superseded by a new resident reauthorization), the lifecycle follows these transaction boundaries:

```
+-----------------------------------------------------------------------------------------------------------------------------------------+
|                                              COURIER OTP DELEGATION STATE TRANSITIONS                                                   |
|                                                                                                                                         |
| 1. Resident Authorisation:                                                                                                              |
|    - Transaction:                                                                                                                       |
|        a. If an existing delegation exists with `active_parcel_id IS NOT NULL`:                                                         |
|           UPDATE courier_otp_delegations                                                                                                |
|           SET status = 'REVOKED', recovery_expires_at = CURRENT_TIMESTAMP, active_parcel_id = NULL                                      |
|           WHERE parcel_id = :parcelId AND active_parcel_id IS NOT NULL;                                                                 |
|        b. INSERT new delegation: `status = 'PENDING'`, `active_parcel_id = parcel_id`.                                                   |
|                                                                                                                                         |
| 2. Initial Staff Access at Gate:                                                                                                        |
|    - Client passes `Idempotency-Key: <UUID>` header. Server computes `idempotency_key_hash = SHA256(key)`.                             |
|    - Transaction:                                                                                                                       |
|        UPDATE courier_otp_delegations                                                                                                   |
|        SET status = 'ACCESSED',                                                                                                         |
|            first_accessed_at = CURRENT_TIMESTAMP,                                                                                       |
|            first_accessed_by_staff_id = :staffId,                                                                                       |
|            recovery_expires_at = CURRENT_TIMESTAMP + INTERVAL 60 SECOND                                                                 |
|        WHERE id = :delegationId AND status = 'PENDING' AND active_parcel_id = :parcelId;                                                |
|        (Notice: `active_parcel_id` REMAINS `parcel_id` during the recovery window!)                                                     |
|    - Server logs to `otp_access_logs`: `access_outcome = 'INITIAL_SUCCESS'`, `idempotency_key_hash = :hash`.                             |
|    - Server notifies resident: "Your courier OTP was viewed by [Staff Name]". (Resident notified ONLY on initial access).               |
|                                                                                                                                         |
| 3. Network Disconnection Retry (Within 60s):                                                                                            |
|    - Staff client retries with SAME `Idempotency-Key` header and authenticated staff credentials.                                       |
|    - Server checks:                                                                                                                     |
|        Delegation `status = 'ACCESSED'`                                                                                                 |
|        AND `first_accessed_by_staff_id = :staffId`                                                                                      |
|        AND `recovery_expires_at > CURRENT_TIMESTAMP`                                                                                    |
|        AND matching record in `otp_access_logs` with SAME `idempotency_key_hash` AND SAME `staff_id`.                                   |
|    - IF MATCHES: Decrypts & returns OTP. Logs `IDEMPOTENT_RETRY` in `otp_access_logs`. No resident alert sent.                         |
|    - IF MISMATCH (different staff, different key, or expired window):                                                                  |
|        Rejects with HTTP 409 Conflict. Logs rejection outcome in `otp_access_logs`.                                                     |
|                                                                                                                                         |
| 4. Closure of Recovery Window:                                                                                                          |
|    - When physical reception intake is confirmed (or when the window naturally expires), `active_parcel_id` is updated to `NULL`.       |
+-----------------------------------------------------------------------------------------------------------------------------------------+
```

---

## 5. Corrected Booking & Apartment-Visit Capacity Rules

1. **Capacity Unit**: The MVP capacity metric is strictly **apartment visits / bookings**. One booking bundling multiple parcels for the same apartment counts as **one apartment visit**.
2. **Configurable Capacity Limits**: Capacity limits are configured per slot based on society logistics (no hardcoded assumption of 15–20 visits or parcel limits).
3. **Atomic Reservation Boundary**:
   - Booking creation, `booking_parcels` insertion, handover OTP generation, and capacity reservation execute within a single `@Transactional` boundary:
   ```sql
   UPDATE delivery_slots
   SET booked_count = booked_count + 1
   WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE;
   ```
   If 0 rows are updated, the transaction rolls back with `SlotCapacityExceededException`.
4. **Idempotent Capacity Release on Cancellation**:
   - Capacity is released if and only if a confirmed booking transitions to `CANCELLED`:
   ```sql
   UPDATE delivery_slots
   SET booked_count = booked_count - 1
   WHERE id = :slotId AND booked_count > 0;
   ```
   Guarded by the booking status check (`WHERE id = :bookingId AND status = 'CONFIRMED'`), ensuring duplicate cancellation requests cannot decrement capacity more than once.

---

## 6. Corrected Delivery, Handover & Self-Pickup Workflows

### 6.1 Unified Handover OTP
- One NexDrop Handover OTP per doorstep booking stop.
- **The OTP verifies the recipient's identity for that handover stop**; it does **not** automatically mark all bundled parcels as delivered.
- Item-level outcomes (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`) are recorded individually in `booking_parcels`.
- Incomplete deliveries log a `PARTIAL_HANDOVER` in `delivery_attempts` (linked to `assignment_id`). Undelivered parcels return to reception storage via `parcel_intakes(intake_type = 'RETURN_TO_STORAGE')` with status `RETURNED_TO_STORAGE`.

### 6.2 Reception Self-Pickup
- **Unified Credential**: Reception self-pickup uses the **same NexDrop Handover OTP** as doorstep delivery, eliminating the need for a separate digital claim pass.
- The resident displays their Handover OTP at the reception desk; staff enters it into the staff terminal to verify identity and release packages.
- Self-pickup slot requirements (whether self-pickup requires scheduling a desk window or operates as walk-in during desk hours) remain marked `[TBD]`.

### 6.3 Direct Courier-to-Resident Delivery (Bypassing Reception)
- For `OPEN_BOX` and `CUSTOMER_ONLY` parcels:
  - Reception staff **must not** accept the delivery through the standard process.
  - The customer receives the parcel directly from the courier at the gate or building entrance.
  - NexDrop records direct receipt **only after explicit resident confirmation** in the app.
  - The status is explicitly labeled as **resident-reported**: `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.
  - NexDrop does not claim courier delivery confirmation without an official third-party courier integration.
  - Removes any unsupported assumption that customer-only deliveries require government ID (couriers impose customer-only restrictions due to package value, personal signature, or confidential contents).

---

## 7. Tenant-Isolation Relationship Matrix

| Entity | Primary Key | Parent Reference (Composite FK) | Unique Constraints & Tenant Protection |
| :--- | :--- | :--- | :--- |
| `societies` | `id` | Root Tenant | `UNIQUE(code)` |
| `buildings` | `id` | `societies(id)` | `UNIQUE(society_id, name)`, `UNIQUE(id, society_id)` |
| `apartment_units` | `id` | `(building_id, society_id) REFERENCES buildings(id, society_id)` | `UNIQUE(building_id, unit_number)`, `UNIQUE(id, society_id)` |
| `users` | `id` | `(unit_id, society_id) REFERENCES apartment_units(id, society_id)` | `UNIQUE(society_id, phone_number)`, `UNIQUE(society_id, email)`, `UNIQUE(id, society_id)` |
| `parcels` | `id` | `(unit_id, society_id) REFERENCES apartment_units(id, society_id)` | `UNIQUE(id, society_id)` |
| `courier_otp_delegations` | `id` | `parcels(id)` | `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)` |
| `otp_access_logs` | `id` | `(staff_id, society_id) REFERENCES users(id, society_id)` | `INDEX(idempotency_key_hash, staff_id)` |
| `parcel_intakes` | `id` | `(staff_id, society_id) REFERENCES users(id, society_id)` | `INDEX(parcel_id)` |
| `delivery_slots` | `id` | `societies(id)` | `UNIQUE(society_id, slot_date, start_time, end_time)`, `UNIQUE(id, society_id)` |
| `delivery_bookings` | `id` | `(slot_id, society_id)`, `(unit_id, society_id)`, `(resident_id, society_id)` | `UNIQUE(id, society_id)` |
| `booking_parcels` | `id` | `delivery_bookings(id)`, `parcels(id)` | `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)` |
| `delivery_assignments`| `id` | `(booking_id, society_id)`, `(runner_id, society_id)` | `UNIQUE(id, society_id)` |
| `handover_otps` | `id` | `delivery_bookings(id)` | `UNIQUE(booking_id)` |
| `delivery_attempts` | `id` | `(assignment_id, society_id) REFERENCES delivery_assignments(id, society_id)` | Identifies runner and specific assignment |
| `notifications` | `id` | `(user_id, society_id) REFERENCES users(id, society_id)` | Prevents cross-society alerts |
| `parcel_history` | `id` | `(actor_id, society_id) REFERENCES users(id, society_id)` | Immutable society-scoped audit |

---

## 8. Migration Strategy — Flyway Recommendation

- **Tool**: **Flyway** (`[RECOMMENDED FOR ACCEPTANCE]`).
- **Structure**: Plain, native SQL migrations placed in `src/main/resources/db/migration/V1__initial_schema.sql`.
- **Status**: Ready for formal acceptance by stakeholders prior to Phase 2 schema execution.

---

## 9. Approved versus Unresolved Decisions

### 9.1 Approved Architectural Standards
- Primary Relational Database: MySQL 8.0+ (InnoDB).
- Capacity Metric: Apartment visits / bookings (configurable limit).
- One-time access recovery: SHA-256 hashed idempotency key, same staff binding, resident notified on initial access only.
- Inactive delegation transition: Old delegation recovery window atomically invalidated on reauthorization.
- Direct delivery: Labeled `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.
- Unified Handover OTP: Same BCrypt-hashed OTP used for doorstep and self-pickup.
- User Identity: Phone number scoped per society `(society_id, phone_number)` supporting multi-society residency.
- Delivery Attempts: Explicitly bound to `assignment_id`.

### 9.2 Unresolved Decisions (Marked TBD)
1. **Self-Pickup Slot Requirements `[TBD]`**: Whether self-pickup requires reserving a desk slot or operates as walk-in during reception hours.
2. **Recovery Window Duration `[PROPOSED]`**: 60 seconds proposed for staff mobile network recovery.
3. **Parcel Condition Photo Retention Window `[TBD]`**: Proposed 30-day retention prior to asset archiving.
