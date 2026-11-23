-- ============================================================================
-- NEXDROP Schema Migration V5
-- Feature: Direct Initial Parcel OTP Reveal Entitlement & Metadata
-- Dialect: MySQL 8.4 LTS
-- ============================================================================

ALTER TABLE parcels
    ADD COLUMN initial_reveal_consumed BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN initial_revealed_at DATETIME NULL,
    ADD COLUMN initial_revealed_by_staff_id BIGINT NULL,
    ADD CONSTRAINT fk_parcels_initial_revealed_staff 
        FOREIGN KEY (initial_revealed_by_staff_id, society_id) REFERENCES users (id, society_id);
