# Testing Strategy

This document defines the testing approach, verification levels, and test coverage standards for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Current Status: 6 Foundation Tests Implemented and Passing (Phase 1 Verified).**  
> Context bootstrap, health-check endpoint, security 401 unauthenticated access, sensitive data leak prevention, and OpenAPI document generation are fully verified.  
> Phase 2 database integration tests will verify Flyway migrations (`ACCEPTED`), composite foreign keys, CHECK constraints, booking idempotency across isolated transaction boundaries, cancellation replay safety, self-pickup slot independence, handover OTP regeneration history, and apartment-visit capacity concurrency.

---

## 1. Testing Pyramid

```
        / \
       /   \        Postman End-to-End API Collections (Contract verification)
      / ----\
     /       \      Integration Tests (Spring Boot Test, MockMvc, JPA Repositories)
    / --------\
   /           \    Unit Tests (JUnit 5, Mockito: Domain rules, OTP encryption, slot logic)
  /-------------\
```

---

## 2. Test Types & Standards

### 2.1 Unit Tests (JUnit 5 & Mockito)
- **Target**: Domain logic, AES-256-GCM encryption/decryption, SHA-256 idempotency key and payload hashing, apartment-visit capacity increments, and BCrypt OTP verification.
- **Rules**:
  - Must execute quickly in-memory without bootstrapping the entire Spring ApplicationContext.
  - Mock repository calls and external dependencies.
  - Follow naming convention: `should<ExpectedBehavior>_when<Condition>()`.

### 2.2 Integration Tests (`@SpringBootTest` & MockMvc)
- **Target**: REST controller contract validation, security filter chains (RBAC), database transaction boundaries, composite foreign keys, CHECK constraints, and transactional concurrency.
- **Key Test Scenarios**:
  1. **Booking-Creation Idempotency & Concurrency Races**:
     - Simulate two parallel threads submitting the same resident booking with identical `Idempotency-Key` headers.
     - Verify Thread 1 commits booking and increments slot capacity by 1.
     - Verify Thread 2 receives `DuplicateKeyException` on `uk_booking_resident_idempotency`, triggering complete rollback of its isolated transaction (speculative slot increment reverted).
     - Verify Thread 2's fresh read-only transaction retrieves Thread 1's booking and returns `HTTP 200 OK` (slot capacity incremented exactly once).
     - Verify submitting the same `Idempotency-Key` with a different request payload returns `HTTP 409 Conflict`.
  2. **Atomic Booking Cancellation & Capacity Replay Protection**:
     - Verify cancelling a `CONFIRMED` doorstep booking transitions to `CANCELLED` and decrements slot `booked_count` by 1.
     - Verify sending a duplicate/replayed cancellation request affects 0 rows, returns `HTTP 409 Conflict`, and **does not decrement slot capacity a second time**.
     - Verify cancelling a `SELF_PICKUP` booking transitions status to `CANCELLED` and **never decrements delivery-slot capacity**.
  3. **Self-Pickup Booking Model & Slot Independence**:
     - Verify resident can create a `SELF_PICKUP` booking with `slot_id = NULL`.
     - Verify attempting to create a `SELF_PICKUP` booking with a non-null `slot_id` violates `chk_booking_type_slot`.
     - Verify attempting to create a `DOORSTEP_DELIVERY` booking with `slot_id = NULL` violates `chk_booking_type_slot`.
     - Verify that `SELF_PICKUP` bookings do not touch `delivery_slots(booked_count)`.
  4. **Composite Foreign Key & Unit-Matching Enforcement**:
     - Verify database rejects inserting a `booking_parcels` row where the parcel belongs to a different apartment flat than the booking (`FOREIGN KEY (parcel_id, society_id, unit_id) REFERENCES parcels(id, society_id, unit_id)`).
     - Verify database rejects inserting a `parcel_photos` row where `intake_id` belongs to a different parcel (`FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes(id, parcel_id, society_id)`).
     - Verify database rejects inserting an `otp_access_logs` row where `delegation_id` belongs to a different parcel (`FOREIGN KEY (delegation_id, parcel_id, society_id) REFERENCES courier_otp_delegations(id, parcel_id, society_id)`).
     - Verify database rejects inserting a `delivery_attempt` referencing an `assignment_id` with a different runner or belonging to a different booking (`FOREIGN KEY (assignment_id, booking_id, runner_id, society_id) REFERENCES delivery_assignments(id, booking_id, runner_id, society_id)`).
  5. **CHECK Constraints & Active Reference Integrity**:
     - Verify database rejects `booking_parcels` where `active_parcel_id != parcel_id` via `chk_booking_parcel_active`.
     - Verify database rejects `courier_otp_delegations` where `active_parcel_id != parcel_id` via `chk_delegation_active_parcel`.
     - Verify database rejects `handover_otps` where `active_booking_id != booking_id` via `chk_handover_active_booking`.
     - Verify releasing active status (`active_parcel_id = NULL`, `active_booking_id = NULL`) succeeds and frees the unique constraint.
  6. **Handover OTP History, Lockout & Anti-Bypass**:
     - Verify initial booking issuance sets `active_booking_id = booking_id`.
     - Verify 3 failed verification attempts locks the active OTP (`status = 'LOCKED'`, `active_booking_id = NULL`).
     - Verify resident self-service regeneration of a `LOCKED` OTP is rejected (anti-bypass rule).
     - Verify supervisor override can regenerate a new active OTP, preserving the locked record in audit history.
  7. **Courier OTP Delegation, Active Invariant & Hashed Recovery**:
     - Verify that while a delegation is in an active recovery window (`status = 'ACCESSED'`), `active_parcel_id` remains equal to `parcel_id`.
     - Verify resident reauthorization atomically revokes the older delegation, sets its `recovery_expires_at = CURRENT_TIMESTAMP`, sets its `active_parcel_id = NULL`, and inserts the new active record.
     - Verify exact same staff member retrying within 60 seconds with identical `Idempotency-Key` receives decrypted OTP, logs `IDEMPOTENT_RETRY`, and triggers no resident notification.
  8. **Flyway Migration Execution**:
     - Verify that Spring Boot executes `V1__initial_schema.sql` cleanly on startup against MySQL, creating all 17 tables, composite foreign keys, CHECK constraints, and indexes.

### 2.3 Postman API Test Suite
- Standardized Postman collections covering complete user journeys:
  - Doorstep Delivery Journey: Pre-register $\rightarrow$ Reception Intake $\rightarrow$ Slot Booking $\rightarrow$ Runner Assignment $\rightarrow$ Doorstep Handover.
  - Self-Pickup Journey: Pre-register $\rightarrow$ Reception Intake $\rightarrow$ Self-Pickup Booking (no slot) $\rightarrow$ Desk Handover with Handover OTP.
  - Idempotent Replay Journey: Send booking request $\rightarrow$ Send identical request with same header $\rightarrow$ Verify HTTP 200 OK and same booking ID.
  - Cancellation Replay Journey: Cancel booking $\rightarrow$ Repeat cancellation $\rightarrow$ Verify HTTP 409 and slot capacity untouched.
  - Delegated Courier OTP Journey: Pre-register $\rightarrow$ Delegate OTP $\rightarrow$ Reception View with Idempotency Key $\rightarrow$ Retry $\rightarrow$ Intake.
  - Direct Customer Acceptance Journey: Pre-register `OPEN_BOX` $\rightarrow$ Resident Confirms Direct Receipt.

---

## 3. Verification Gates & Definition of Done

Before marking any task as completed in [todo.md](todo.md):
1. All unit tests must pass (`mvn test`).
2. Integration tests for modified controllers/services must pass with database rollback.
3. Crucial domain invariants must be empirically verified:
   - Booking idempotency transaction boundary separation.
   - Atomic cancellation and slot capacity replay safety.
   - Unit-matching and parcel-matching composite foreign key integrity.
   - Active reference CHECK constraint integrity.
   - Handover OTP history, lockout, and anti-bypass protection.
   - Courier OTP single-active delegation and idempotent retry.
   - Proof of delivery strictly tied to physical confirmation and handover OTP.
4. Target minimum line and branch coverage: 80% on domain service packages.
