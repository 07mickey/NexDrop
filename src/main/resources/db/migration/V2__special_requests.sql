-- ============================================================================
-- NEXDROP Schema Migration V2
-- Feature: Resident Special Handling Requests and Lifecycle Audit History
-- Dialect: MySQL 8.4 LTS
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. special_requests
-- Core table tracking resident special handling needs (fragile, heavy lift, cold storage, etc.)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS special_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    resident_id BIGINT NOT NULL,
    unit_id BIGINT NOT NULL,
    parcel_id BIGINT NULL,
    category VARCHAR(40) NOT NULL,
    description TEXT NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'NORMAL',
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    assigned_staff_id BIGINT NULL,
    staff_notes TEXT NULL,
    rejection_reason VARCHAR(255) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    resolved_at DATETIME NULL,
    CONSTRAINT fk_sp_req_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT fk_sp_req_resident_society FOREIGN KEY (resident_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT fk_sp_req_unit_society FOREIGN KEY (unit_id, society_id) REFERENCES apartment_units (id, society_id),
    CONSTRAINT fk_sp_req_parcel_society FOREIGN KEY (parcel_id, society_id) REFERENCES parcels (id, society_id),
    CONSTRAINT fk_sp_req_staff_society FOREIGN KEY (assigned_staff_id, society_id) REFERENCES users (id, society_id),
    CONSTRAINT uk_sp_req_society_id UNIQUE (id, society_id),
    INDEX idx_sp_req_society_status (society_id, status),
    INDEX idx_sp_req_resident (society_id, resident_id, created_at),
    INDEX idx_sp_req_parcel (society_id, parcel_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 2. special_request_history
-- Append-only audit trail recording state transitions, staff responses, and actors
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS special_request_history (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    special_request_id BIGINT NOT NULL,
    society_id BIGINT NOT NULL,
    previous_status VARCHAR(30) NULL,
    new_status VARCHAR(30) NOT NULL,
    actor_id BIGINT NOT NULL,
    actor_role VARCHAR(30) NOT NULL,
    notes TEXT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_srh_request_society FOREIGN KEY (special_request_id, society_id) REFERENCES special_requests (id, society_id),
    CONSTRAINT fk_srh_actor_society FOREIGN KEY (actor_id, society_id) REFERENCES users (id, society_id),
    INDEX idx_srh_request (special_request_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
