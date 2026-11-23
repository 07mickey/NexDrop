-- ============================================================================
-- NexDrop — Demo Seed Data for Local Development & MVP Demonstration
-- 
-- WARNING: FOR LOCAL DEMONSTRATION AND TESTING PURPOSES ONLY.
-- DO NOT RUN IN STAGING OR PRODUCTION ENVIRONMENTS.
-- THIS IS A MANUAL SEED SCRIPT AND NOT A FLYWAY DATABASE MIGRATION.
--
-- Safety Guarantees:
-- - Uses 'INSERT IGNORE' to prevent overwriting or mutating existing data.
-- - Contains only disposable mock user accounts used in integration tests.
-- - Contains NO production secrets, API keys, or reusable master encryption keys.
-- ============================================================================

-- 1. Demo Society (Prestige Oasis)
INSERT IGNORE INTO societies (id, name, code, address, city, is_active, created_at, updated_at)
VALUES (1, 'Prestige Oasis', 'PO-01', 'Whitefield Main Road', 'Bangalore', TRUE, NOW(), NOW());

-- 2. Building & Flat
INSERT IGNORE INTO buildings (id, society_id, name, total_floors, created_at, updated_at)
VALUES (1, 1, 'Tower B', 12, NOW(), NOW());

INSERT IGNORE INTO apartment_units (id, society_id, building_id, unit_number, floor_number, created_at)
VALUES (1, 1, 1, '304', 3, NOW());

-- 3. Demo Role Accounts (BCrypt hashed disposable test passwords)
-- Reception Staff: +919100000001 (Disposable Test Password: StaffPass123!)
INSERT IGNORE INTO users (id, society_id, unit_id, phone_number, email, password_hash, full_name, role, is_active, created_at, updated_at)
VALUES (1, 1, NULL, '+919100000001', 'reception@po.com', '$2a$10$4B9YyX/p3m48wL3dUk4Qe.5kF8QJ5t5l1w6BwE2vD1qC0mP9rS0ty', 'Staff Desk', 'RECEPTION', TRUE, NOW(), NOW());

-- Resident (Flat 304): +919200000002 (Disposable Test Password: ResidentPass123!)
INSERT IGNORE INTO users (id, society_id, unit_id, phone_number, email, password_hash, full_name, role, is_active, created_at, updated_at)
VALUES (2, 1, 1, '+919200000002', 'resident@po.com', '$2a$10$7R9ZyX/q4m59xM4eVl5Rf.6lG9RK6u6m2x7CxF3wE2rD1nQ0sT1uz', 'Vikram Sen', 'RESIDENT', TRUE, NOW(), NOW());

-- Delivery Runner: +919300000003 (Disposable Test Password: RunnerPass123!)
INSERT IGNORE INTO users (id, society_id, unit_id, phone_number, email, password_hash, full_name, role, is_active, created_at, updated_at)
VALUES (3, 1, NULL, '+919300000003', 'runner@po.com', '$2a$10$8S0AyY/r5n60yN5fWm6Sg.7mH0SL7v7n3y8DyG4xF3sE2oR1tU2va', 'Ramesh Kumar', 'RUNNER', TRUE, NOW(), NOW());

-- Society Admin: +919400000004 (Disposable Test Password: AdminPass123!)
INSERT IGNORE INTO users (id, society_id, unit_id, phone_number, email, password_hash, full_name, role, is_active, created_at, updated_at)
VALUES (4, 1, NULL, '+919400000004', 'admin@po.com', '$2a$10$9T1BzZ/s6o71zO6gXn7Th.8nI1TM8w8o4z9EzH5yG4tF3pS2uV3wb', 'Society Manager', 'ADMIN', TRUE, NOW(), NOW());

-- 4. Initial Delivery Slots for Today and Tomorrow (Safely ignored if exists)
INSERT IGNORE INTO delivery_slots (society_id, slot_date, start_time, end_time, capacity_limit, booked_count, is_active, created_at)
VALUES 
(1, CURDATE(), '18:00:00', '20:00:00', 10, 0, TRUE, NOW()),
(1, CURDATE(), '20:00:00', '21:30:00', 10, 0, TRUE, NOW()),
(1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), '18:00:00', '20:00:00', 10, 0, TRUE, NOW()),
(1, DATE_ADD(CURDATE(), INTERVAL 1 DAY), '20:00:00', '21:30:00', 10, 0, TRUE, NOW());
