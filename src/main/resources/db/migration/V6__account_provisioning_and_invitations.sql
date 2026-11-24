-- ============================================================================
-- V6: Account Provisioning, Initial Admin Bootstrap, and Staff Invitations
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. system_bootstrap
-- Immutable system bootstrap record ensuring initial administrator creation
-- can only happen once and cannot be reopened even if admin user is deleted.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_bootstrap (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    bootstrap_key VARCHAR(64) NOT NULL UNIQUE,
    is_completed BOOLEAN NOT NULL DEFAULT FALSE,
    completed_at DATETIME NULL,
    admin_user_id BIGINT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_bootstrap_admin FOREIGN KEY (admin_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 2. staff_invitations
-- Single-use cryptographically hashed activation invitations for staff onboarding.
-- Plaintext tokens are never stored in the database or logged.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS staff_invitations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    role VARCHAR(30) NOT NULL,
    email VARCHAR(100) NOT NULL,
    full_name VARCHAR(100) NOT NULL,
    phone_number VARCHAR(20) NOT NULL,
    invited_by_user_id BIGINT NOT NULL,
    expires_at DATETIME NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    activated_at DATETIME NULL,
    revoked_at DATETIME NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_invitation_society FOREIGN KEY (society_id) REFERENCES societies (id),
    CONSTRAINT fk_invitation_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_invitation_invited_by FOREIGN KEY (invited_by_user_id) REFERENCES users (id),
    INDEX idx_invitation_token_hash (token_hash),
    INDEX idx_invitation_society_status (society_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

-- ----------------------------------------------------------------------------
-- 3. account_audit_logs
-- Append-only audit trail for account lifecycle operations.
-- Strictly excludes passwords, hashes, or activation secrets.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS account_audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    society_id BIGINT NOT NULL,
    target_user_id BIGINT NULL,
    actor_user_id BIGINT NULL,
    action VARCHAR(50) NOT NULL,
    role VARCHAR(30) NULL,
    details VARCHAR(500) NULL,
    ip_address VARCHAR(45) NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_account_audit_society FOREIGN KEY (society_id) REFERENCES societies (id),
    INDEX idx_account_audit_target (target_user_id),
    INDEX idx_account_audit_society (society_id, action)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
