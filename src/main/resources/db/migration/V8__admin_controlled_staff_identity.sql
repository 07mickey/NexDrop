-- ==============================================================================
-- NEXDROP Schema Migration V8: Admin-Controlled Staff Identity and Credentials
-- ==============================================================================

-- 1. Add permanent staff_login_id and token_invalidated_at to users
ALTER TABLE users ADD COLUMN staff_login_id VARCHAR(32) NULL UNIQUE;
ALTER TABLE users ADD COLUMN token_invalidated_at DATETIME NULL;

-- 2. Add staff_login_id and invitation_type to staff_invitations
ALTER TABLE staff_invitations ADD COLUMN staff_login_id VARCHAR(32) NULL;
ALTER TABLE staff_invitations ADD COLUMN invitation_type VARCHAR(30) NOT NULL DEFAULT 'ACTIVATION';
CREATE INDEX idx_invitation_staff_login_id ON staff_invitations (staff_login_id);

-- 3. Safely backfill existing staff accounts with permanent Login IDs
UPDATE users 
SET staff_login_id = CONCAT('REC-', LPAD(id, 4, '0')) 
WHERE role = 'RECEPTION' AND staff_login_id IS NULL;

UPDATE users 
SET staff_login_id = CONCAT('RUN-', LPAD(id, 4, '0')) 
WHERE role = 'RUNNER' AND staff_login_id IS NULL;

-- 4. Backfill existing invitations with staff_login_id
UPDATE staff_invitations si
JOIN users u ON si.user_id = u.id
SET si.staff_login_id = u.staff_login_id
WHERE si.staff_login_id IS NULL AND u.staff_login_id IS NOT NULL;
