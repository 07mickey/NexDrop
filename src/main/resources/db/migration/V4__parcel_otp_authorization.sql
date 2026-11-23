-- ============================================================================
-- NEXDROP Schema Migration V4
-- Feature: Resident Parcel Request & Resident-Controlled One-Time OTP Access
-- Dialect: MySQL 8.4 LTS
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Alter parcels table to support OTP requirement & delivery instructions
-- ----------------------------------------------------------------------------
ALTER TABLE parcels
    ADD COLUMN is_otp_required BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN delivery_instructions VARCHAR(500) NULL,
    ADD COLUMN encrypted_otp VARCHAR(255) NULL,
    ADD COLUMN initialization_vector VARCHAR(64) NULL,
    ADD COLUMN auth_tag VARCHAR(64) NULL,
    ADD COLUMN key_version INT NULL DEFAULT 1;

-- ----------------------------------------------------------------------------
-- 2. parcel_otp_authorizations
-- Resident-controlled, narrowly scoped, single-use OTP access grants
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS parcel_otp_authorizations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    resident_id BIGINT NOT NULL,
    requesting_staff_id BIGINT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'REQUESTED',
    requested_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    responded_at DATETIME NULL,
    consumed_at DATETIME NULL,
    expires_at DATETIME NULL,
    staff_notes VARCHAR(255) NULL,
    resident_notes VARCHAR(255) NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_poa_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT fk_poa_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_poa_resident_society FOREIGN KEY (resident_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT fk_poa_staff_society FOREIGN KEY (requesting_staff_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_poa_society_id UNIQUE (id, society_id),
    INDEX idx_poa_parcel_status (society_id, parcel_id, status),
    INDEX idx_poa_resident_status (society_id, resident_id, status),
    INDEX idx_poa_staff_status (society_id, requesting_staff_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 3. parcel_otp_authorization_history
-- Immutable audit log for authorization requests, approvals, denials, revocations, and reveals
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS parcel_otp_authorization_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    authorization_id BIGINT NOT NULL,
    society_id BIGINT NOT NULL,
    parcel_id BIGINT NOT NULL,
    previous_status VARCHAR(30) NULL,
    new_status VARCHAR(30) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_role VARCHAR(30) NOT NULL,
    notes VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_poah_auth_society FOREIGN KEY (authorization_id, society_id) REFERENCES parcel_otp_authorizations (id, society_id),
    CONSTRAINT fk_poah_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_poah_actor_society FOREIGN KEY (actor_id, society_id) REFERENCES users (id, society_id),
    INDEX idx_poah_auth (authorization_id, created_at),
    INDEX idx_poah_parcel (society_id, parcel_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
