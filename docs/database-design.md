# Database Design

This document details the proposed relational database schema for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Status: `[PROPOSED SCHEMA DESIGN]`**  
> The schema defined below represents the structural design for **MySQL 8.0+** (using `com.mysql:mysql-connector-j` with the InnoDB storage engine).  
> **Note:** The database has NOT been created or migrated yet. PostgreSQL is strictly excluded. All tables and constraints will be applied via versioned schema migration scripts during the database setup phase.

---

## 1. Entity-Relationship Overview

```mermaid
erDiagram
    APARTMENT_UNITS ||--o{ USERS : houses
    USERS ||--o{ PARCELS : owns
    PARCELS ||--o| PARCEL_INTAKES : inspected_in
    PARCELS ||--o| COURIER_OTP_DELEGATIONS : has_otp
    PARCELS ||--o| PARCEL_DELIVERIES : delivered_via
    DELIVERY_SLOTS ||--o{ DELIVERY_RUNS : schedules
    DELIVERY_RUNS ||--o{ PARCEL_DELIVERIES : includes
    PARCELS ||--o{ PARCEL_AUDIT_EVENTS : tracks

    APARTMENT_UNITS {
        bigint id PK
        varchar unit_number UK
        varchar block_wing
        int floor_number
    }

    USERS {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone_number
        varchar role "RESIDENT, RECEPTION, RUNNER, ADMIN"
        bigint unit_id FK
    }

    PARCELS {
        bigint id PK
        varchar tracking_number "Indexed"
        varchar courier_partner
        varchar vendor_name
        varchar delivery_restriction "STANDARD, OPEN_BOX, CUSTOMER_ONLY"
        varchar status "EXPECTED, RECEIVED_AT_RECEPTION, SCHEDULED_FOR_DELIVERY, OUT_FOR_DOORSTEP_DELIVERY, DELIVERED_TO_DOORSTEP, COLLECTED_AT_RECEPTION"
        varchar holding_location
        bigint resident_id FK
        bigint unit_id FK
        timestamp created_at
        timestamp updated_at
    }

    PARCEL_INTAKES {
        bigint id PK
        bigint parcel_id FK "Indexed"
        bigint staff_id FK
        varchar condition_status "INTACT, TORN, CRUSHED, TAMPERED, LEAKING"
        varchar photo_path
        text notes
        timestamp intake_timestamp
    }

    COURIER_OTP_DELEGATIONS {
        bigint id PK
        bigint parcel_id FK "Indexed"
        varchar encrypted_otp
        varchar encryption_iv
        boolean is_accessed
        bigint accessed_by_staff_id FK
        timestamp accessed_at
        timestamp created_at
    }

    DELIVERY_SLOTS {
        bigint id PK
        date slot_date "Indexed"
        time start_time
        time end_time
        int capacity_limit
        int booked_count
        boolean is_active
    }

    DELIVERY_RUNS {
        bigint id PK
        bigint slot_id FK
        bigint runner_id FK
        varchar status "PLANNED, IN_PROGRESS, COMPLETED"
        timestamp started_at
        timestamp completed_at
    }

    PARCEL_DELIVERIES {
        bigint id PK
        bigint parcel_id FK "Indexed"
        bigint delivery_run_id FK
        varchar handover_otp_hash
        boolean is_handed_over
        timestamp handover_timestamp
        bigint runner_id FK
    }

    PARCEL_AUDIT_EVENTS {
        bigint id PK
        bigint parcel_id FK "Indexed"
        varchar event_type
        bigint actor_id
        varchar actor_role
        text notes
        timestamp created_at
    }
```

---

## 2. Table Specifications

### Table: `apartment_units`
Stores information about residential flats and units within the community.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `unit_number` | `VARCHAR(20)` | No | Unit code (e.g., `A-402`, `Tower1-12B`). Unique. |
| `block_wing` | `VARCHAR(30)` | No | Block or wing name (e.g., `Block A`). |
| `floor_number` | `INT` | No | Floor number. |
| `created_at` | `TIMESTAMP` | No | Record creation timestamp. |

### Table: `users`
Accounts for residents, reception personnel, building delivery runners, and admins.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `email` | `VARCHAR(100)` | No | Unique login email. |
| `password_hash` | `VARCHAR(255)` | No | BCrypt hashed password. |
| `full_name` | `VARCHAR(100)` | No | Full name. |
| `phone_number` | `VARCHAR(20)` | No | Primary contact phone number. |
| `role` | `VARCHAR(30)` | No | `RESIDENT`, `RECEPTION`, `RUNNER`, `ADMIN`. |
| `unit_id` | `BIGINT` | Yes | Foreign Key to `apartment_units(id)`. Required for residents. |

### Table: `parcels`
Central record for all tracked deliveries.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `tracking_number` | `VARCHAR(64)` | No | Courier tracking or AWB barcode number. Indexed. |
| `courier_partner` | `VARCHAR(60)` | No | Courier company (Amazon, Flipkart, FedEx, etc.). |
| `vendor_name` | `VARCHAR(100)` | Yes | Merchant or sender name. |
| `delivery_restriction` | `VARCHAR(30)` | No | `STANDARD`, `OPEN_BOX`, `CUSTOMER_ONLY`. |
| `status` | `VARCHAR(40)` | No | `EXPECTED`, `RECEIVED_AT_RECEPTION`, `SCHEDULED_FOR_DELIVERY`, `OUT_FOR_DOORSTEP_DELIVERY`, `DELIVERED_TO_DOORSTEP`, `COLLECTED_AT_RECEPTION`, `CANCELLED`. |
| `holding_location` | `VARCHAR(50)` | Yes | Reception shelf/bin identifier (e.g. `RACK-3-B`). |
| `resident_id` | `BIGINT` | No | Foreign Key to `users(id)`. |
| `unit_id` | `BIGINT` | No | Foreign Key to `apartment_units(id)`. |
| `created_at` | `TIMESTAMP` | No | Expected record creation time. |
| `updated_at` | `TIMESTAMP` | No | Last status update time. |

### Table: `parcel_intakes`
Detailed log of physical package arrival, condition evaluation, and photographic proof.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `parcel_id` | `BIGINT` | No | Foreign Key to `parcels(id)`. Unique. |
| `staff_id` | `BIGINT` | No | Foreign Key to `users(id)` (Reception staff). |
| `condition_status` | `VARCHAR(30)` | No | `INTACT`, `TORN`, `CRUSHED`, `TAMPERED`, `LEAKING`. |
| `photo_path` | `VARCHAR(255)` | No | Stored path of parcel photograph showing condition and label. |
| `notes` | `TEXT` | Yes | Additional observations by reception staff. |
| `intake_timestamp` | `TIMESTAMP` | No | Exact time physical parcel was logged. |

### Table: `courier_otp_delegations`
Secure, one-time delegation of courier delivery OTPs by residents.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `parcel_id` | `BIGINT` | No | Foreign Key to `parcels(id)`. Unique. |
| `encrypted_otp` | `VARCHAR(255)` | No | AES-256 encrypted courier OTP ciphertext. |
| `encryption_iv` | `VARCHAR(64)` | No | Initialization vector for AES-GCM. |
| `is_accessed` | `BOOLEAN` | No | Default `FALSE`. Transitions to `TRUE` upon first staff read. |
| `accessed_by_staff_id` | `BIGINT` | Yes | Foreign Key to `users(id)`. |
| `accessed_at` | `TIMESTAMP` | Yes | Exact time staff accessed the decrypted OTP. |
| `created_at` | `TIMESTAMP` | No | Delegation timestamp. |

### Table: `delivery_slots`
Configured time windows for internal doorstep delivery runs.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `slot_date` | `DATE` | No | Scheduled calendar date. |
| `start_time` | `TIME` | No | Window start time (e.g., `18:30:00`). |
| `end_time` | `TIME` | No | Window end time (e.g., `19:30:00`). |
| `capacity_limit` | `INT` | No | Max parcels deliverable in this window (e.g., `20`). |
| `booked_count` | `INT` | No | Current count of confirmed parcel bookings. Default `0`. |
| `is_active` | `BOOLEAN` | No | Slot availability toggle. Default `TRUE`. |

### Table: `parcel_deliveries`
Links parcels to delivery runs and tracks the separate NexDrop handover OTP.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `parcel_id` | `BIGINT` | No | Foreign Key to `parcels(id)`. |
| `delivery_run_id` | `BIGINT` | No | Foreign Key to `delivery_runs(id)`. |
| `handover_otp_hash` | `VARCHAR(255)` | No | Hashed internal NexDrop handover OTP. |
| `is_handed_over` | `BOOLEAN` | No | Default `FALSE`. |
| `handover_timestamp` | `TIMESTAMP` | Yes | Doorstep handover completion time. |
| `runner_id` | `BIGINT` | Yes | Foreign Key to `users(id)` (Runner). |

### Table: `parcel_audit_events`
Immutable audit log recording every change in package custody or security access.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT AUTO_INCREMENT` | No | Primary Key. |
| `parcel_id` | `BIGINT` | No | Foreign Key to `parcels(id)`. |
| `event_type` | `VARCHAR(50)` | No | `EXPECTED_REGISTERED`, `COURIER_OTP_DELEGATED`, `COURIER_OTP_ACCESSED`, `PARCEL_RECEIVED`, `SLOT_SCHEDULED`, `OUT_FOR_DELIVERY`, `DELIVERED`. |
| `actor_id` | `BIGINT` | No | User ID who triggered the action. |
| `actor_role` | `VARCHAR(30)` | No | Role at time of action. |
| `notes` | `TEXT` | Yes | Contextual details (e.g., staff name or condition tag). |
| `created_at` | `TIMESTAMP` | No | Audit event timestamp. |

---

## 3. Concurrency Protection Strategy

To prevent slot overbooking under concurrent resident requests:
```sql
UPDATE delivery_slots
SET booked_count = booked_count + 1
WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE;
```
If the update count is `0`, the slot is full. The application rolls back the transaction and reports `SlotCapacityExceededException`.
