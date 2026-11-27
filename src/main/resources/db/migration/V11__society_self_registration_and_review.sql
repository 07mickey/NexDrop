-- ==============================================================================
-- NEXDROP Schema Migration V11: Society Self-Registration & Platform Review
-- ==============================================================================

-- 1. Add review status, rejection tracking, and approval timestamps to societies
ALTER TABLE societies ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE societies ADD COLUMN rejection_reason VARCHAR(500) NULL;
ALTER TABLE societies ADD COLUMN rejected_at DATETIME NULL;
ALTER TABLE societies ADD COLUMN approved_at DATETIME NULL;
ALTER TABLE societies ADD INDEX idx_societies_status (status);

-- 2. Add server-side password change enforcement flag to users
ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
