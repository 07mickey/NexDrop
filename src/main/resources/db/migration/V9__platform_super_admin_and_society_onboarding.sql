-- ==============================================================================
-- NEXDROP Schema Migration V9: Platform Super Admin & Multi-Society Onboarding
-- ==============================================================================

-- 1. Support PLATFORM_SUPER_ADMIN accounts that operate globally without an individual society association
ALTER TABLE users MODIFY COLUMN society_id BIGINT NULL;

-- 2. Add society geographic and operational lifecycle tracking
ALTER TABLE societies ADD COLUMN state VARCHAR(60) NULL;
ALTER TABLE societies ADD COLUMN pincode VARCHAR(12) NULL;
ALTER TABLE societies ADD COLUMN suspension_reason VARCHAR(500) NULL;
ALTER TABLE societies ADD COLUMN suspended_at DATETIME NULL;

-- 3. Allow initial administrator invitations to have nullable invited_by_user_id (created via platform approval)
ALTER TABLE staff_invitations MODIFY COLUMN invited_by_user_id BIGINT NULL;

-- 4. Public society registration requests submitted by prospective apartment representatives
CREATE TABLE IF NOT EXISTS society_registration_requests (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_name VARCHAR(120) NOT NULL,
    address VARCHAR(255) NOT NULL,
    city VARCHAR(60) NOT NULL,
    state VARCHAR(60) NOT NULL,
    pincode VARCHAR(12) NOT NULL,
    applicant_name VARCHAR(100) NOT NULL,
    applicant_phone VARCHAR(20) NOT NULL,
    applicant_email VARCHAR(100) NOT NULL,
    unit_count INT NULL,
    additional_notes VARCHAR(500) NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    rejection_reason VARCHAR(500) NULL,
    reviewed_by_user_id BIGINT NULL,
    reviewed_at DATETIME NULL,
    created_society_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_soc_reg_reviewer FOREIGN KEY (reviewed_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_soc_reg_society FOREIGN KEY (created_society_id) REFERENCES societies (id) ON DELETE SET NULL,
    INDEX idx_soc_reg_status (status),
    INDEX idx_soc_reg_email (applicant_email),
    INDEX idx_soc_reg_phone (applicant_phone)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 5. Platform-level audit logs tracking applications, approvals, rejections, and society suspensions
CREATE TABLE IF NOT EXISTS platform_audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    actor_user_id BIGINT NULL,
    action VARCHAR(60) NOT NULL,
    target_type VARCHAR(40) NOT NULL,
    target_id VARCHAR(64) NULL,
    details VARCHAR(1000) NULL,
    ip_address VARCHAR(45) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_plat_audit_actor FOREIGN KEY (actor_user_id) REFERENCES users (id) ON DELETE SET NULL,
    INDEX idx_plat_audit_action (action),
    INDEX idx_plat_audit_target (target_type, target_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- 6. Platform bootstrap tracking table for single-use operator creation of initial PLATFORM_SUPER_ADMIN
CREATE TABLE IF NOT EXISTS platform_bootstrap (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bootstrap_key VARCHAR(64) NOT NULL UNIQUE,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at DATETIME NULL,
    super_admin_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_plat_bootstrap_user FOREIGN KEY (super_admin_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
