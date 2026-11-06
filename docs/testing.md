# Testing Strategy

This document defines the testing approach, verification levels, and test coverage standards for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Current Status: 6 Foundation Tests Implemented and Passing (Phase 1 Verified).**  
> Context bootstrap, health-check endpoint, security 401 unauthenticated access, sensitive data leak prevention, and OpenAPI document generation are fully verified.  
> Phase 2 database tests will verify Flyway migrations, foreign key integrity, and slot capacity concurrency under simulated parallel threads.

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
- **Target**: Pure domain rules, AES-256 OTP encryption/decryption routines, one-time access flag enforcement, and slot capacity calculation.
- **Rules**:
  - Must execute quickly in-memory without bootstrapping the entire Spring ApplicationContext.
  - Mock repository calls and external dependencies.
  - Follow naming convention: `should<ExpectedBehavior>_when<Condition>()` (e.g., `shouldThrowException_whenCourierOtpAccessedTwice()`).

### 2.2 Integration Tests (`@SpringBootTest` & MockMvc)
- **Target**: REST controller contract validation, security filter chains (RBAC), database transaction boundaries, and transactional concurrency.
- **Key Test Scenarios**:
  1. **Courier OTP Delegation & One-Time Access**:
     - Verify AES-256 encryption at rest.
     - Verify that staff can retrieve decrypted OTP once.
     - Verify second access attempt returns HTTP 409 Conflict.
     - **Verify invariant**: Courier OTP access does **not** change parcel status to `RECEIVED_AT_RECEPTION` or `DELIVERED`.
  2. **Physical Parcel Intake**:
     - Verify status transitions from `EXPECTED` to `RECEIVED_AT_RECEPTION`.
     - Verify rejection of intake for `OPEN_BOX` or `CUSTOMER_ONLY` deliveries.
     - Verify parcel condition logging and photo attachment.
  3. **Concurrent Slot Booking Protection**:
     - Simulate concurrent resident booking threads attempting to reserve the last remaining slot.
     - Verify that exactly one thread succeeds and the other receives `SlotCapacityExceededException`.
  4. **Doorstep Handover OTP Verification**:
     - Verify delivery completion with correct NexDrop handover OTP.
     - Verify rejection and error on invalid OTP.
  5. **Role-Based Security Enforcement**:
     - Verify residents cannot access reception intake endpoints (`403 Forbidden`).
     - Verify reception staff cannot delegate OTPs for resident parcels.

### 2.3 Postman API Test Suite
- Standardized Postman collections covering complete user journeys:
  - Resident registers expected parcel $\rightarrow$ delegates OTP $\rightarrow$ reception retrieves OTP $\rightarrow$ reception confirms physical intake $\rightarrow$ resident books slot $\rightarrow$ runner completes delivery with handover OTP.

---

## 3. Verification Gates & Definition of Done

Before marking any task as completed in [todo.md](todo.md):
1. All unit tests must pass (`mvn test`).
2. Integration tests for modified controllers/services must pass with database rollback.
3. Crucial domain invariants must be verified:
   - Courier OTP one-time access constraint.
   - Proof of delivery strictly tied to physical confirmation and handover OTP.
   - Slot capacity race-condition protection.
4. Target minimum line and branch coverage: 80% on domain service packages.
