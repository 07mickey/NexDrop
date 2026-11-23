-- ============================================================================
-- NexDrop — Smart Apartment Parcel Management & Scheduled Doorstep Delivery System
-- Flyway Database Migration: V1 Initial Schema
-- Target Database: MySQL 8.4 LTS / InnoDB / utf8mb4 / utf8mb4_0900_ai_ci
-- Architectural Invariants: C1-C8 Multi-Tenancy & Relationship Integrity
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. societies
-- Root tenant entity representing an apartment complex.
-- ----------------------------------------------------------------------------
CREATE TABLE societies (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(120) NOT NULL,
    code VARCHAR(30) NOT NULL,
    address VARCHAR(255) NOT NULL,
    city VARCHAR(60) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uk_societies_code UNIQUE (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 2. buildings
-- Towers, wings, or blocks within a housing society.
-- ----------------------------------------------------------------------------
CREATE TABLE buildings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    name VARCHAR(60) NOT NULL,
    total_floors INT NOT NULL DEFAULT 1,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_buildings_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT uk_building_society_name UNIQUE (society_id, name),
    CONSTRAINT uk_building_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 3. apartment_units
-- Individual residential flats within a building.
-- ----------------------------------------------------------------------------
CREATE TABLE apartment_units (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    building_id BIGINT NOT NULL,
    unit_number VARCHAR(20) NOT NULL,
    floor_number INT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_units_building_society FOREIGN KEY (building_id, society_id) REFERENCES buildings (id, society_id),
    CONSTRAINT uk_unit_building_number UNIQUE (building_id, unit_number),
    CONSTRAINT uk_unit_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 4. users
-- User accounts for residents, reception staff, runners, and administrators.
-- ----------------------------------------------------------------------------
CREATE TABLE users (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    unit_id BIGINT NULL,
    phone_number VARCHAR(20) NOT NULL,
    email VARCHAR(100) NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    role VARCHAR(30) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT fk_users_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id),
    CONSTRAINT uk_users_society_phone UNIQUE (society_id, phone_number),
    CONSTRAINT uk_users_society_email UNIQUE (society_id, email),
    CONSTRAINT uk_user_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 5. parcels
-- Central package entity tracking delivery restriction and custody status.
-- ----------------------------------------------------------------------------
CREATE TABLE parcels (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    unit_id BIGINT NOT NULL,
    resident_id BIGINT NOT NULL,
    tracking_number VARCHAR(64) NOT NULL,
    courier_partner VARCHAR(60) NOT NULL,
    vendor_name VARCHAR(100) NULL,
    item_description VARCHAR(200) NULL,
    delivery_restriction VARCHAR(30) NOT NULL DEFAULT 'STANDARD',
    status VARCHAR(45) NOT NULL DEFAULT 'EXPECTED',
    holding_location VARCHAR(50) NULL,
    expected_date DATE NULL,
    received_at DATETIME NULL,
    delivered_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_parcels_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id),
    CONSTRAINT fk_parcels_resident_society FOREIGN KEY (resident_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_parcel_society_id UNIQUE (id, society_id),
    CONSTRAINT uk_parcel_society_unit UNIQUE (id, society_id, unit_id),
    INDEX idx_parcels_society_courier_tracking (society_id, courier_partner, tracking_number),
    INDEX idx_parcels_unit_status (society_id, unit_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 6. courier_otp_delegations
-- Encrypted resident-delegated courier OTPs with single-active invariant (C2).
-- ----------------------------------------------------------------------------
CREATE TABLE courier_otp_delegations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    active_parcel_id BIGINT NULL,
    encrypted_otp VARCHAR(255) NOT NULL,
    initialization_vector VARCHAR(64) NOT NULL,
    auth_tag VARCHAR(64) NOT NULL,
    key_version INT NOT NULL DEFAULT 1,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    first_accessed_at DATETIME NULL,
    first_accessed_by_staff_id BIGINT NULL,
    recovery_expires_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_delegations_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_delegations_staff_society FOREIGN KEY (first_accessed_by_staff_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_active_otp_per_parcel UNIQUE (active_parcel_id),
    CONSTRAINT uk_delegation_parcel_society UNIQUE (id, parcel_id, society_id),
    CONSTRAINT uk_delegation_society_id UNIQUE (id, society_id),
    CONSTRAINT chk_delegation_active_parcel CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 7. otp_access_logs
-- Immutable audit log for courier OTP access and idempotent retries (C3).
-- ----------------------------------------------------------------------------
CREATE TABLE otp_access_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    delegation_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    staff_id BIGINT NOT NULL,
    idempotency_key_hash VARCHAR(64) NOT NULL,
    access_outcome VARCHAR(35) NOT NULL,
    terminal_device_id VARCHAR(64) NULL,
    accessed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_otp_logs_delegation_parcel_society FOREIGN KEY (delegation_id, parcel_id, society_id) REFERENCES courier_otp_delegations (id, parcel_id, society_id),
    CONSTRAINT fk_otp_logs_staff_society FOREIGN KEY (staff_id, society_id) REFERENCES users (id, society_id),
    INDEX idx_otp_logs_delegation (delegation_id),
    INDEX idx_otp_logs_hash_staff (idempotency_key_hash, staff_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 8. parcel_intakes
-- Physical reception check-in events establishing building custody (C1).
-- ----------------------------------------------------------------------------
CREATE TABLE parcel_intakes (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    staff_id BIGINT NOT NULL,
    intake_type VARCHAR(30) NOT NULL DEFAULT 'INITIAL_RECEIPT',
    condition_status VARCHAR(30) NOT NULL,
    holding_rack VARCHAR(50) NOT NULL,
    staff_notes TEXT NULL,
    intake_timestamp DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_intakes_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_intakes_staff_society FOREIGN KEY (staff_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_intake_parcel_society UNIQUE (id, parcel_id, society_id),
    CONSTRAINT uk_intake_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 9. parcel_photos
-- Uploaded image metadata tied to parcel and optionally intake (C1).
-- ----------------------------------------------------------------------------
CREATE TABLE parcel_photos (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    intake_id BIGINT NULL,
    photo_type VARCHAR(30) NOT NULL DEFAULT 'INTAKE_CONDITION',
    storage_path VARCHAR(255) NOT NULL,
    original_filename VARCHAR(150) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    content_type VARCHAR(50) NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_photos_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_photos_intake_parcel_society FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes (id, parcel_id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 10. delivery_slots
-- Recurring delivery windows with capacity in apartment visits / bookings.
-- ----------------------------------------------------------------------------
CREATE TABLE delivery_slots (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    slot_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    capacity_limit INT NOT NULL,
    booked_count INT NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_slots_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT uk_slot_society_time UNIQUE (society_id, slot_date, start_time, end_time),
    CONSTRAINT uk_slot_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 11. delivery_bookings
-- Delivery reservations for an apartment flat (doorstep or self-pickup) (C5, C6).
-- ----------------------------------------------------------------------------
CREATE TABLE delivery_bookings (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    slot_id BIGINT NULL,
    unit_id BIGINT NOT NULL,
    resident_id BIGINT NOT NULL,
    booking_type VARCHAR(25) NOT NULL DEFAULT 'DOORSTEP_DELIVERY',
    idempotency_key_hash VARCHAR(64) NOT NULL,
    request_payload_hash VARCHAR(64) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'CONFIRMED',
    delivery_notes TEXT NULL,
    dispatched_at DATETIME NULL,
    completed_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bookings_slot_society FOREIGN KEY (slot_id, society_id) REFERENCES delivery_slots (id, society_id),
    CONSTRAINT fk_bookings_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id),
    CONSTRAINT fk_bookings_resident_society FOREIGN KEY (resident_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_booking_resident_idempotency UNIQUE (society_id, resident_id, idempotency_key_hash),
    CONSTRAINT uk_booking_society_unit UNIQUE (id, society_id, unit_id),
    CONSTRAINT uk_booking_society_id UNIQUE (id, society_id),
    CONSTRAINT chk_booking_type_slot CHECK (
        (booking_type = 'DOORSTEP_DELIVERY' AND slot_id IS NOT NULL) OR
        (booking_type = 'SELF_PICKUP' AND slot_id IS NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 12. booking_parcels
-- Association table bundling parcels to bookings with flat match & active invariant (C7).
-- ----------------------------------------------------------------------------
CREATE TABLE booking_parcels (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    booking_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    society_id BIGINT NOT NULL,
    unit_id BIGINT NOT NULL,
    active_parcel_id BIGINT NULL,
    item_delivery_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    outcome_notes VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_booking_parcels_booking_society_unit FOREIGN KEY (booking_id, society_id, unit_id) REFERENCES delivery_bookings (id, society_id, unit_id) ON DELETE CASCADE,
    CONSTRAINT fk_booking_parcels_parcel_society_unit FOREIGN KEY (parcel_id, society_id, unit_id) REFERENCES parcels (id, society_id, unit_id),
    CONSTRAINT uk_active_booking_parcel UNIQUE (active_parcel_id),
    CONSTRAINT chk_booking_parcel_active CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 13. delivery_assignments
-- Runner assignment history per booking (C8).
-- ----------------------------------------------------------------------------
CREATE TABLE delivery_assignments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    runner_id BIGINT NOT NULL,
    assigned_by_user_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED',
    assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at DATETIME NULL,
    CONSTRAINT fk_assignments_booking_society FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings (id, society_id),
    CONSTRAINT fk_assignments_runner_society FOREIGN KEY (runner_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT fk_assignments_assigned_by_society FOREIGN KEY (assigned_by_user_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_assignment_booking_runner UNIQUE (id, booking_id, runner_id, society_id),
    CONSTRAINT uk_assignment_id_booking UNIQUE (id, booking_id, society_id),
    CONSTRAINT uk_assignment_society_id UNIQUE (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 14. handover_otps
-- Unified verification credentials for doorstep delivery and self-pickup (C4).
-- ----------------------------------------------------------------------------
CREATE TABLE handover_otps (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    active_booking_id BIGINT NULL,
    otp_hash VARCHAR(255) NOT NULL,
    attempts_count INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 3,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    verified_by_user_id BIGINT NULL,
    verified_at DATETIME NULL,
    expires_at DATETIME NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_handover_otps_booking_society FOREIGN KEY (booking_id, society_id) REFERENCES delivery_bookings (id, society_id),
    CONSTRAINT fk_handover_otps_verified_by_society FOREIGN KEY (verified_by_user_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_active_handover_otp UNIQUE (active_booking_id),
    CONSTRAINT chk_handover_active_booking CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 15. delivery_attempts
-- Doorstep delivery visit audit log bound to runner assignment (C8).
-- ----------------------------------------------------------------------------
CREATE TABLE delivery_attempts (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    booking_id BIGINT NOT NULL,
    assignment_id BIGINT NOT NULL,
    runner_id BIGINT NOT NULL,
    attempt_number INT NOT NULL DEFAULT 1,
    attempt_status VARCHAR(35) NOT NULL,
    runner_notes TEXT NULL,
    attempt_timestamp DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_attempts_assignment_booking_runner_society FOREIGN KEY (assignment_id, booking_id, runner_id, society_id) REFERENCES delivery_assignments (id, booking_id, runner_id, society_id),
    CONSTRAINT fk_attempts_runner_society FOREIGN KEY (runner_id, society_id) REFERENCES users (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 16. notifications
-- In-app alerts bound to resident and society.
-- ----------------------------------------------------------------------------
CREATE TABLE notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    parcel_id BIGINT NULL,
    notification_type VARCHAR(40) NOT NULL,
    title VARCHAR(120) NOT NULL,
    message TEXT NOT NULL,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notifications_user_society FOREIGN KEY (user_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT fk_notifications_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 17. parcel_history
-- Append-only immutable audit trail for parcel custody state transitions.
-- ----------------------------------------------------------------------------
CREATE TABLE parcel_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    from_status VARCHAR(45) NULL,
    to_status VARCHAR(45) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_role VARCHAR(30) NOT NULL,
    action_description VARCHAR(255) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_history_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_history_actor_society FOREIGN KEY (actor_id, society_id) REFERENCES users (id, society_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

