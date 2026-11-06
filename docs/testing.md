# Testing Strategy

This document defines the testing approach, verification levels, and test coverage standards for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Current Status: 6 Foundation Tests Implemented and Passing (Phase 1 Verified).**  
> Context bootstrap, health-check endpoint, security 401 unauthenticated access, sensitive data leak prevention, and OpenAPI document generation are fully verified.  
> Phase 2 database integration tests will verify Flyway migrations (`ACCEPTED`), composite foreign keys, booking idempotency, self-pickup slot independence, handover OTP regeneration history, and apartment-visit capacity concurrency.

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
- **Target**: REST controller contract validation, security filter chains (RBAC), database transaction boundaries, composite foreign keys, and transactional concurrency.
- **Key Test Scenarios**:
  1. **Booking-Creation Idempotency & Concurrency**:
     - Verify initial `DOORSTEP_DELIVERY` request increments slot `booked_count` by 1 and returns `HTTP 201 Created`.
     - Verify repeating identical request with same `Idempotency-Key` and matching payload returns original booking with `HTTP 200 OK` **without decrementing slot capacity again**.
     - Verify submitting the same `Idempotency-Key` with a different request payload returns `HTTP 409 Conflict`.
  2. **Self-Pickup Booking Model**:
     - Verify resident can create a `SELF_PICKUP` booking with `slot_id = NULL`.
     - Verify that `SELF_PICKUP` bookings **do not** touch `delivery_slots(booked_count)`.
     - Verify reception staff can complete self-pickup using the resident's NexDrop Handover OTP.
  3. **Composite Foreign Key & Unit-Matching Enforcement**:
     - Verify database rejects inserting a `booking_parcels` row where the parcel belongs to a different apartment flat than the booking (`FOREIGN KEY (parcel_id, society_id, unit_id) REFERENCES parcels(id, society_id, unit_id)`).
     - Verify database rejects inserting a `delivery_attempt` referencing an `assignment_id` that belongs to a different booking (`FOREIGN KEY (assignment_id, booking_id, society_id) REFERENCES delivery_assignments(id, booking_id, society_id)`).
     - Verify inserting an `apartment_unit` referencing a building from another society fails at the database level.
  4. **Handover OTP History & Regeneration**:
     - Verify initial booking issuance sets `active_booking_id = booking_id`.
     - Verify OTP regeneration marks existing record as `SUPERSEDED`, sets `active_booking_id = NULL`, and inserts new active OTP.
     - Verify database rejects two concurrent active OTPs for the same booking via `uk_active_handover_otp`.
     - Verify 3 failed verification attempts locks the active OTP (`status = 'LOCKED'`).
  5. **Courier OTP Delegation, Active Invariant & Hashed Recovery**:
     - Verify that while a delegation is in an active recovery window (`status = 'ACCESSED'`), `active_parcel_id` remains equal to `parcel_id`.
     - Verify resident reauthorization atomically revokes the older delegation, sets its `recovery_expires_at = CURRENT_TIMESTAMP`, sets its `active_parcel_id = NULL`, and inserts the new active record.
     - Verify exact same staff member retrying within 60 seconds with identical `Idempotency-Key` receives decrypted OTP, logs `IDEMPOTENT_RETRY`, and **triggers no resident notification**.
  6. **MVP User Identity Constraints**:
     - Verify phone number is unique within society (`uk_users_society_phone`).
     - Verify multiple resident accounts can reference the same apartment flat `(unit_id, society_id)`.
  7. **Direct Courier Delivery (Reception Bypass)**:
     - Verify `OPEN_BOX` and `CUSTOMER_ONLY` parcels bypass reception intake and transition to `DELIVERED_DIRECT_RESIDENT_CONFIRMED` only upon explicit resident confirmation.
  8. **Flyway Migration Execution**:
     - Verify that Spring Boot executes `V1__initial_schema.sql` cleanly on startup against MySQL, creating all 17 tables, composite foreign keys, and indexes.

### 2.3 Postman API Test Suite
- Standardized Postman collections covering complete user journeys:
  - Doorstep Delivery Journey: Pre-register $\rightarrow$ Reception Intake $\rightarrow$ Slot Booking $\rightarrow$ Runner Assignment $\rightarrow$ Doorstep Handover.
  - Self-Pickup Journey: Pre-register $\rightarrow$ Reception Intake $\rightarrow$ Self-Pickup Booking (no slot) $\rightarrow$ Desk Handover with Handover OTP.
  - Idempotent Replay Journey: Send booking request $\rightarrow$ Send identical request with same header $\rightarrow$ Verify HTTP 200 OK and same booking ID.
  - Delegated Courier OTP Journey: Pre-register $\rightarrow$ Delegate OTP $\rightarrow$ Reception View with Idempotency Key $\rightarrow$ Retry $\rightarrow$ Intake.
  - Direct Customer Acceptance Journey: Pre-register `OPEN_BOX` $\rightarrow$ Resident Confirms Direct Receipt.

---

## 3. Verification Gates & Definition of Done

Before marking any task as completed in [todo.md](todo.md):
1. All unit tests must pass (`mvn test`).
2. Integration tests for modified controllers/services must pass with database rollback.
3. Crucial domain invariants must be empirically verified:
   - Booking idempotency and slot capacity protection.
   - Unit-matching composite foreign key integrity.
   - Handover OTP history and single-active guarantee.
   - Courier OTP single-active delegation and idempotent retry.
   - Proof of delivery strictly tied to physical confirmation and handover OTP.
4. Target minimum line and branch coverage: 80% on domain service packages.
