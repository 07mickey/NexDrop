# Architecture Decision Records (ADRs)

This document records the architectural and engineering decisions for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

### ADR-001: Documentation-First Project Baseline
- **Decision**: Establish a comprehensive, permanent documentation structure prior to implementing application code or database schemas.
- **Reason**: To eliminate assumptions, prevent architectural drift, ensure cross-functional alignment, and maintain clear records of planned vs verified capabilities.
- **Alternatives considered**:
  - *Code-first prototyping*: Rapid initial prototype without formal documentation. Rejected due to high risk of undocumented design decisions and technical debt.
- **Consequences**: Requires upfront documentation authoring and ongoing discipline to update documentation in lockstep with code changes.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-002: Java 21 LTS, Spring Boot 4.1.2, and Apache Maven
- **Decision**: Standardize on Java 21 (LTS), Spring Boot 4.1.2 (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`), and Apache Maven (`pom.xml`, Maven Wrapper `mvnw`, Java 21 compiler release) as the core backend development and build platform.
- **Reason**: Java 21 provides enterprise stability, long-term support, and modern language features (Records, Pattern Matching, Virtual Threads). Spring Boot 4.1.2 provides next-generation capabilities for REST APIs, transaction management, and role-based security. Maven is the approved build tool with reproducible builds via `mvnw` and standardized XML dependency declarations.
- **Alternatives considered**:
  - *Gradle*: Discarded in favor of Maven as the confirmed team standard.
  - *Node.js / Express*: Discarded due to lack of compile-time type safety and weaker transactional boundaries for custody-grade logging.
- **Consequences**: Standard Maven layout (`pom.xml`, `src/main/java`, `src/test/java`, `.mvn/wrapper`) must be used. No Gradle build files (`build.gradle`, `build.gradle.kts`, `settings.gradle`, `settings.gradle.kts`) may be created.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-003: MySQL 8.0+ as Primary Relational Database
- **Decision**: Use MySQL 8.0+ (InnoDB storage engine) for relational data persistence.
- **Reason**: MySQL provides strong ACID compliance, row-level locking for concurrent slot reservations, reliable foreign key integrity across apartment units and parcels, and seamless integration with Spring Data JPA / Hibernate.
- **Alternatives considered**:
  - *PostgreSQL*: Discarded in favor of MySQL as the standardized target platform for this deployment.
  - *MongoDB*: Document model does not offer the multi-table transactional guarantees needed for concurrent slot booking and custody logging.
- **Consequences**: Schema migrations and constraints must be tailored for MySQL InnoDB data types and dialect.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-004: Invariant: Courier OTP Viewing is Not Proof of Delivery
- **Decision**: Viewing or accessing a delegated courier OTP must never be treated by the system as proof that a parcel has been physically delivered.
- **Reason**: Third-party delivery drivers may receive an OTP and still fail to hand over the package, or deliver a crushed/tampered item. Physical parcel receipt confirmation with condition assessment and photograph by reception staff in `parcel_intakes` is the only valid proof of internal building custody.
- **Alternatives considered**:
  - *Auto-marking parcel received upon OTP viewing*: Discarded because it creates severe liability risks and dispute vulnerabilities when parcels are missing.
- **Consequences**: System requires a two-step sequence: OTP access releases the driver; a separate physical intake endpoint logs custody.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-005: Unified Handover OTP for Doorstep Delivery & Self-Pickup
- **Decision**: Issue a dedicated, dynamic NexDrop Handover OTP when parcels are scheduled/dispatched, independent of any external courier OTP. Recommend the **same NexDrop Handover OTP for both doorstep delivery and reception self-pickup**.
- **Reason**: External courier OTPs are consumed at the reception gate. Internal custody release requires a dedicated verification token to guarantee that personnel hand packages to the rightful recipient. Using the same OTP for self-pickup eliminates the unnecessary complexity of a separate digital claim pass in the MVP.
- **Alternatives considered**:
  - *Separate digital claim pass for self-pickup*: Adds redundant infrastructure and complex QR scanning without security benefit over the existing OTP.
  - *Physical signature on delivery*: Hard to verify reliably on mobile devices; prone to runner scribbles.
- **Consequences**: Resident presents their NexDrop Handover OTP at the doorstep or reception desk to close out the handover.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-006: AES-256-GCM Courier OTP Encryption, Active Invariant & Hashed Idempotent Recovery
- **Decision**: Encrypt resident-delegated courier OTPs at rest using AES-256-GCM. Support multiple delegation records per parcel while enforcing at most one active delegation or open recovery window via `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`. Enforce `CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)` to guarantee active references match the parent parcel. Support controlled idempotent recovery within a short recovery window (`[PROPOSED]`, e.g. 60s) strictly for the same authenticated staff member using a client-supplied `Idempotency-Key` header whose SHA-256 hash is recorded in `otp_access_logs`. Resident notification is dispatched strictly on initial access. If the resident issues a new authorization, the transaction atomically revokes the older delegation, closes its recovery window, and inserts the new active record.
- **Reason**: Protects e-commerce credentials against unauthorized internal viewing or database leakage while providing complete audit accountability. Solves mobile connection drops at the gate without granting repeated decryption to unauthorized users.
- **Alternatives considered**:
  - *Setting `active_parcel_id = NULL` immediately on initial access*: Violates uniqueness by allowing a second active delegation to be inserted while an older recovery window is still open.
  - *Plaintext storage*: Severe security vulnerability.
- **Consequences**: Recovery requires exact staff ID and SHA-256 hashed idempotency key matching; older recovery windows are atomically truncated upon resident reauthorization.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-007: Slot Concurrency Protection & Apartment-Visit Capacity Model
- **Decision**: Enforce delivery slot capacity limits via atomic conditional database updates. Adopt **apartment visits / bookings** as the proposed MVP capacity unit (one booking bundling multiple parcels for the same apartment counts as one visit). Slot capacity limits are configurable per slot and society (no hardcoded assumption of 15–20 visits). Remove unnecessary `capacity_type` alternatives. Ensure booking creation, `booking_parcels` insertion, and capacity reservation are atomic. Cancellation releases capacity if and only if booking status changes from `CONFIRMED` to `CANCELLED`.
- **Reason**: Prevents overbooking race conditions when multiple residents attempt to schedule evening delivery slots simultaneously. Accurately reflects runner transit and elevator time regardless of package count.
- **Alternatives considered**:
  - *Raw parcel count capacity*: Inefficiently counts 3 small packets to the same flat as 3 separate stops, prematurely exhausting runner bandwidth.
- **Consequences**: Capacity increment, booking creation, and parcel associations must be committed together in a single ACID transaction.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-008: Testing & API Documentation Standards
- **Decision**: Standardize on JUnit 5 and Mockito for automated unit and integration tests, Postman collections for manual and regression API testing, and OpenAPI 3.0 / Swagger (`springdoc-openapi-starter-webmvc-ui:3.2.0`) for interactive API documentation.
- **Reason**: Guarantees test reliability, clear contract definitions across teams, and reproducible API testing workflows without custom test harnesses.
- **Alternatives considered**:
  - *Manual ad-hoc testing*: Error-prone and unverifiable.
- **Consequences**: All endpoints must maintain OpenAPI annotations and corresponding Postman requests.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-009: Provisional API Security Baseline & Future Authentication Architecture
- **Decision**: Adopt a provisional API security baseline in Phase 1 that establishes stateless session policy, disables CSRF for REST APIs, permits only `/api/v1/health` and OpenAPI documentation, and returns HTTP 401 Unauthorized for unauthenticated access to protected routes via an explicit `AuthenticationEntryPoint`. Full authentication and authorization will be designed and implemented in Phase 3.
- **Reason**: Allows foundation and telemetry endpoints to be validated without prematurely locking in authentication mechanics before the Phase 3 architecture review.
- **Alternatives considered**:
  - *Immediate implementation of JWT or Basic Auth*: Premature for Phase 1 and risks building an unapproved security model before user/resident entities exist.
  - *Leaving all routes open during Phase 1*: Rejected as a critical security risk that fails to establish default-deny boundaries.
- **Consequences**: The architecture decision between **Bearer JWTs** vs **HttpOnly Secure Sessions** is explicitly reserved for Phase 3 evaluation. The distinction between HTTP 401 (unauthenticated) and HTTP 403 (authenticated but unauthorized) is preserved.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-010: Database Migration Strategy — Flyway
- **Decision**: Adopt Flyway for version-controlled, reproducible SQL database migrations (`src/main/resources/db/migration/V1__initial_schema.sql`).
- **Reason**: Flyway executes plain, native MySQL SQL scripts without requiring XML/YAML DSL abstractions, making it highly transparent and straightforward for beginner-level student developers while providing production-grade schema checksumming. Integrates cleanly with Spring Boot via `org.flywaydb:flyway-core` and `org.flywaydb:flyway-mysql`.
- **Alternatives considered**:
  - *Liquibase*: Powerful, but uses verbose XML/YAML format with higher complexity and unnecessary overhead for our schema scope.
  - *Hibernate `ddl-auto=update`*: Unsafe for production; prone to data loss and lacks version audit history.
- **Consequences**: Developers author versioned `.sql` scripts following the strict `V<Version>__<Description>.sql` naming pattern and never modify historical migration files once merged.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-011: Society-Level Data Integrity via Composite Foreign Keys & CHECK Constraints
- **Decision**: Enforce society-level isolation using multi-column composite foreign keys and CHECK constraints across all parent-child relationships:
  1. `apartment_units` references `buildings(id, society_id)`.
  2. `booking_parcels` references `delivery_bookings(id, society_id, unit_id)` and `parcels(id, society_id, unit_id)`, physically guaranteeing that a booking and its bundled parcels belong to the exact same society AND exact same apartment flat.
  3. `parcel_photos` references `parcel_intakes(id, parcel_id, society_id)`, physically guaranteeing that photos cannot link to an intake of a different parcel.
  4. `otp_access_logs` references `courier_otp_delegations(id, parcel_id, society_id)`, physically guaranteeing that logged views match the exact parcel.
  5. `delivery_assignments` references `delivery_bookings(id, society_id)` with candidate key `(id, booking_id, runner_id, society_id)`.
  6. `delivery_attempts` references `delivery_assignments(id, booking_id, runner_id, society_id)`, physically guaranteeing that an attempt references an assignment belonging to that exact booking and runner.
  7. `booking_parcels` enforces `CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)`.
  8. `courier_otp_delegations` enforces `CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)`.
  9. `handover_otps` enforces `CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)`.
- **Reason**: Gated apartment communities require strict legal and operational privacy. Enforcing composite foreign keys and check constraints at the physical database layer prevents records from referencing cross-parcel or cross-unit records, providing defense-in-depth even if service-layer tenant filters have bugs.
- **Consequences**: Child tables must include composite keys and foreign keys.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-012: Multi-Parcel Bundling via Dedicated Association Table (`booking_parcels`)
- **Decision**: Model multi-parcel doorstep deliveries using a dedicated `booking_parcels` association table linking `delivery_bookings` to `parcels`, with item-level delivery outcome tracking (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`).
- **Reason**: Residents frequently have multiple packages arriving on the same day. Bundling them into one doorstep run improves resident experience and runner efficiency. A dedicated association table supports item-level status updates (e.g. 2 packages accepted, 1 damaged/rejected) and preserves parcel booking history across attempts.
- **Alternatives considered**:
  - *1:1 Parcel to Booking model*: Forces multiple doorbell rings and multiple OTP verifications for the same apartment.
- **Consequences**: Delivery completion must record individual parcel statuses in `booking_parcels` and log rejected items for return to storage.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-013: Dedicated Delivery Assignment, Handover Verification History & Anti-Bypass Rules
- **Decision**: Introduce discrete entities for `delivery_assignments`, `handover_otps`, and `delivery_attempts` instead of overloading the `delivery_bookings` table. Support multiple historical handover OTP records per booking while guaranteeing at most one active OTP via `UNIQUE KEY uk_active_handover_otp (active_booking_id)` and `CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)`. If an OTP is locked after 3 failed attempts, resident self-service regeneration is blocked; supervisor override is required to reset the lockout. Ensure `delivery_attempts` explicitly identifies the responsible `assignment_id`.
- **Reason**: Clean separation between resident booking reservations, runner assignment dispatch, and doorstep execution audits, while preventing attackers from bypassing brute-force lockouts via self-service regeneration.
- **Consequences**: Regeneration of locked OTPs requires supervisor credentials.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-014: Resident-Reported Direct Delivery Confirmation for Restricted Shipments
- **Decision**: For `OPEN_BOX` and `CUSTOMER_ONLY` parcels, reception staff must not accept the delivery. The customer receives the parcel directly from the courier, and NexDrop records delivery only upon explicit resident confirmation labeled as `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.
- **Reason**: Avoids false liability for reception staff and does not claim courier delivery confirmation without an official third-party courier integration.
- **Consequences**: Requires a dedicated confirmation endpoint in the resident app.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-015: MVP Single-Society User Identity Model
- **Decision**: Model user accounts strictly within a single society for the MVP (`UNIQUE KEY uk_users_society_phone (society_id, phone_number)`). Allow multiple resident accounts per apartment unit. Defer global cross-society user identity federation.
- **Reason**: Matches the actual apartment management domain without introducing premature complexity. Gated communities operate as isolated tenant domains.
- **Consequences**: A user belongs to one society. Cross-society accounts will be evaluated when multi-society features are required.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-016: Distinct Booking Types (`DOORSTEP_DELIVERY` vs `SELF_PICKUP`)
- **Decision**: Model `delivery_bookings` with an explicit `booking_type` enum (`DOORSTEP_DELIVERY`, `SELF_PICKUP`) enforced by database check constraint `CHECK ((booking_type = 'DOORSTEP_DELIVERY' AND slot_id IS NOT NULL) OR (booking_type = 'SELF_PICKUP' AND slot_id IS NULL))`. `DOORSTEP_DELIVERY` requires a delivery slot and consumes slot capacity; `SELF_PICKUP` leaves `slot_id = NULL` and does **not** consume slot capacity. Both use the unified NexDrop Handover OTP.
- **Reason**: Provides clean database representation for resident self-collection without wasting delivery runner slot allocations.
- **Consequences**: Service layer routes slot validation conditionally based on `booking_type`.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-017: Resident-Scoped Booking-Creation Idempotency Protocol & Transaction Boundaries
- **Decision**: Implement resident-scoped booking idempotency in `delivery_bookings` via `UNIQUE KEY uk_booking_resident_idempotency (society_id, resident_id, idempotency_key_hash)`. Execute booking attempt in an isolated transaction boundary (`REQUIRES_NEW`). Upon duplicate key exception, roll back the failed transaction (automatically undoing speculative slot updates), and retrieve the existing booking in a fresh read-only transaction boundary to compare `request_payload_hash`.
- **Reason**: Guarantees that mobile client connection retries return the original booking without re-decrementing slot capacity or triggering `UnexpectedRollbackException` on Spring transaction managers.
- **Consequences**: Outer service orchestrates execution across two distinct transaction boundaries.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-018: Atomic Single-Transaction Booking Cancellation and Slot Capacity Release
- **Decision**: Execute booking cancellation and slot capacity release inside a single `@Transactional` database boundary. Conditionally transition status (`UPDATE delivery_bookings SET status = 'CANCELLED' WHERE id = :bookingId AND status = 'CONFIRMED'`). Only if row affected == 1 and `booking_type == 'DOORSTEP_DELIVERY'`, decrement slot capacity (`UPDATE delivery_slots SET booked_count = booked_count - 1 WHERE id = :slotId AND booked_count > 0`). If `booking_type == 'SELF_PICKUP'`, slot decrement is skipped. If any step fails, the entire transaction rolls back.
- **Reason**: Guarantees that repeated cancellation requests cannot decrement slot capacity multiple times, and self-pickup cancellations never affect delivery runner capacity.
- **Consequences**: Cancellation endpoints must verify row-count transitions.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-019: Handover OTP Expiration Lifecycle Policy & Grace Period
- **Decision**: Adopt the official 4-part expiration resolution policy for Handover OTPs:
  - **Rule A (Future Slot)**: If the scheduled delivery slot end time is in the future, `expires_at = slot.slotDate + slot.endTime`.
  - **Rule B (Past Slot / Grace Period)**: If the scheduled slot end time has already elapsed (e.g. late delivery runs or off-hours intake), `expires_at = NOW() + 2 hours` as the approved grace period.
  - **Rule C (Slotless Booking / Self-Pickup)**: If the booking has no delivery slot (`slot_id IS NULL`), `expires_at = NOW() + 24 hours`.
  - **Rule D (Explicit Expiry)**: If an authorized operation explicitly supplies a requested expiry, that timestamp is honored directly.
- **Reason**: Prevents Handover OTPs from being generated pre-expired when delivery runs are delayed past the scheduled slot window or during evening intake, while maintaining strict bounded expiration and 3-attempt lockout security.
- **Consequences**: Runners can complete doorstep delivery during evening delays without premature HTTP 410 rejection. Terminal bookings (`CANCELLED`, `COMPLETED`, `FAILED`) reject OTP generation.
- **Date**: 2026-11-14
- **Status**: ACCEPTED
