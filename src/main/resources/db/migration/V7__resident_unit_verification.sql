-- ==============================================================================
-- NEXDROP Schema Migration V7: Resident Unit Verification and Approval State
-- ==============================================================================

ALTER TABLE users ADD COLUMN unit_verified BOOLEAN NOT NULL DEFAULT TRUE;
