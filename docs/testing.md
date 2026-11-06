# Testing Strategy

This document defines the testing approach, verification levels, and test coverage standards for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Current Status: 6 Foundation Tests Implemented and Passing (Phase 1 Verified).**  
> Context bootstrap, health-check endpoint, security 401 unauthenticated access, sensitive data leak prevention, and OpenAPI document generation are fully verified.  
> Phase 2 database integration tests will verify Flyway migrations, composite foreign keys, single-active delegation invariant, SHA-256 hashed idempotent OTP retries, apartment-visit capacity concurrency, and unified handover OTPs.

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
- **Target**: Domain logic, AES-256-GCM encryption/decryption, SHA-256 idempotency key hashing, apartment-visit capacity increments, and BCrypt OTP verification.
- **Rules**:
  - Must execute quickly in-memory without bootstrapping the entire Spring ApplicationContext.
  - Mock repository calls and external dependencies.
  - Follow naming convention: `should<ExpectedBehavior>_when<Condition>()`.

### 2.2 Integration Tests (`@SpringBootTest` & MockMvc)
- **Target**: REST controller contract validation, security filter chains (RBAC), database transaction boundaries, composite foreign keys, and transactional concurrency.
- **Key Test Scenarios**:
  1. **Courier OTP Delegation, Active Invariant & Recovery Window**:
     - Verify AES-256-GCM encryption at rest (12-byte IV, 16-byte auth tag, key version).
     - Verify that during an active recovery window (`status = 'ACCESSED'`), `active_parcel_id` remains equal to `parcel_id`.
     - Verify resident reauthorization atomically revokes the older delegation, sets its `recovery_expires_at = CURRENT_TIMESTAMP`, sets its `active_parcel_id = NULL`, and inserts the new active record.
     - Verify database rejects two concurrent active delegations for the same parcel via `uk_active_otp_per_parcel`.
  2. **Idempotent OTP Retrieval & SHA-256 Hashed Key**:
     - Staff client provides `Idempotency-Key` header; verify server computes SHA-256 and persists `idempotency_key_hash` in `otp_access_logs`.
     - Verify resident receives push notification strictly on initial access.
     - Verify exact same staff member retrying within 60 seconds with identical `Idempotency-Key` receives decrypted OTP, logs `IDEMPOTENT_RETRY`, and **triggers no resident notification**.
     - Verify different staff member or expired window returns `HTTP 409 Conflict`.
     - **Verify invariant**: Courier OTP access does **not** change parcel status to `RECEIVED_AT_RECEPTION` or `DELIVERED`.
  3. **Society-Level Composite Foreign Keys & Tenant Isolation**:
     - Verify inserting an `apartment_unit` referencing a `building_id` from another `society_id` fails with a foreign key violation (`FOREIGN KEY (building_id, society_id) REFERENCES buildings(id, society_id)`).
     - Verify `delivery_assignments` fails if runner belongs to a different society.
     - Verify `delivery_attempts` explicitly identifies the responsible `assignment_id` and fails if assignment belongs to another society or booking.
     - Verify `users` phone uniqueness is scoped per society (`uk_users_society_phone`), permitting the same phone number in Society 1 and Society 2.
  4. **Multi-Parcel Slot Booking & Apartment-Visit Capacity**:
     - Verify booking 3 parcels for the same apartment flat increments slot `booked_count` by **1** (apartment-visit metric).
     - Verify atomic conditional update commits slot reservation, booking creation, and `booking_parcels` bundling together.
     - Simulate concurrent booking threads attempting to reserve the last remaining slot; verify exactly one succeeds.
     - Verify cancellation releases capacity if and only if booking transitions from `CONFIRMED` to `CANCELLED`.
  5. **Unified Handover OTP & Attempt Lockout (Doorstep & Self-Pickup)**:
     - Verify doorstep handover completion with correct NexDrop handover OTP.
     - Verify reception self-pickup completion with the same NexDrop handover OTP.
     - Verify that verifying the OTP does **not** automatically mark all parcels delivered; verify partial delivery outcomes in `booking_parcels` (`DELIVERED`, `REJECTED_BY_RESIDENT`).
     - Verify 3 consecutive failed OTP attempts locks the credential (`status = 'LOCKED'`).
  6. **Direct Courier Delivery (Reception Bypass)**:
     - Verify `STANDARD` parcel successfully passes through reception intake.
     - Verify `OPEN_BOX` or `CUSTOMER_ONLY` parcel bypasses reception intake and transitions to `DELIVERED_DIRECT_RESIDENT_CONFIRMED` only upon explicit resident confirmation.

### 2.3 Postman API Test Suite
- Standardized Postman collections covering complete user journeys:
  - Standard Delivery Journey: Pre-register $\rightarrow$ Reception Intake $\rightarrow$ Photo Upload $\rightarrow$ Slot Booking $\rightarrow$ Runner Assignment $\rightarrow$ Handover OTP Verification $\rightarrow$ Delivery Complete.
  - Delegated OTP Journey: Pre-register $\rightarrow$ Delegate Courier OTP $\rightarrow$ Reception OTP View (with Idempotency Key) $\rightarrow$ Retry within 60s $\rightarrow$ Physical Intake $\rightarrow$ Delivery.
  - Partial Delivery Journey: Pre-register multiple $\rightarrow$ Intake $\rightarrow$ Bundled Booking $\rightarrow$ Doorstep Handover with 1 rejected $\rightarrow$ Return to Storage.
  - Reception Self-Pickup Journey: Intake $\rightarrow$ Self-Pickup at Desk with Handover OTP.
  - Direct Customer Acceptance Journey: Pre-register `OPEN_BOX` $\rightarrow$ Resident Confirms Direct Receipt.

---

## 3. Verification Gates & Definition of Done

Before marking any task as completed in [todo.md](todo.md):
1. All unit tests must pass (`mvn test`).
2. Integration tests for modified controllers/services must pass with database rollback.
3. Crucial domain invariants must be empirically verified:
   - Courier OTP single-active delegation and idempotent retry.
   - Proof of delivery strictly tied to physical confirmation and handover OTP.
   - Slot capacity race-condition protection.
   - Society-level composite foreign key integrity.
4. Target minimum line and branch coverage: 80% on domain service packages.
