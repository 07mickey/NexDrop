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
- **Decision**: Standardize on Java 21 (LTS), Spring Boot 4.1.2 (Spring Web, Spring Data JPA / Hibernate, Spring Security), and Apache Maven (`pom.xml`, Maven Wrapper `mvnw`, Java 21 compiler release) as the core backend development and build platform.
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
  - *PostgreSQL*: Equally capable, but MySQL was selected as the standardized target platform for this deployment.
  - *MongoDB*: Document model does not offer the same multi-table transactional guarantees needed for concurrent slot booking and custody logging.
- **Consequences**: Requires schema migrations to be tailored for MySQL data types and dialect.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-004: Invariant: Courier OTP Viewing is Not Proof of Delivery
- **Decision**: Viewing or accessing a delegated courier OTP must never be treated by the system as proof that a parcel has been delivered.
- **Reason**: Third-party delivery drivers may receive an OTP and still fail to hand over the package, or deliver a crushed/tampered item. Physical parcel receipt confirmation with condition assessment and photograph by reception staff is the only valid proof of reception custody.
- **Alternatives considered**:
  - *Auto-marking parcel received upon OTP viewing*: Discarded because it creates severe liability risks and dispute vulnerabilities when parcels are missing.
- **Consequences**: System requires a two-step sequence: OTP access releases the driver; a separate physical intake endpoint logs custody.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-005: Separate Handover OTP for Doorstep Delivery Verification
- **Decision**: Issue a dedicated, dynamic NexDrop Handover OTP when parcels are dispatched on a doorstep delivery run, independent of any courier OTP.
- **Reason**: External courier OTPs are already consumed at the reception gate. Doorstep delivery requires a separate verification token to guarantee that internal runners hand packages to the rightful resident.
- **Alternatives considered**:
  - *Physical signature on delivery*: Hard to verify reliably on mobile devices; prone to runner scribbles.
  - *Unverified doorstep drop*: Reintroduces parcel theft anxiety.
- **Consequences**: Resident must provide the NexDrop handover OTP to the runner at the door to close out the delivery run.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-006: AES-256-GCM Encryption for Delegated Courier OTPs
- **Decision**: Encrypt all resident-delegated courier OTPs at rest using AES-256-GCM with unique Initialization Vectors (IVs) and strictly enforce one-time access with staff identity and timestamp logging.
- **Reason**: Protects residents' e-commerce credentials against unauthorized internal viewing or database leakage while providing complete audit accountability.
- **Alternatives considered**:
  - *Plaintext storage in database*: Severe security vulnerability and breach of trust.
  - *Hashing (BCrypt)*: Infeasible because reception staff needs to read the plain OTP to release the courier.
- **Consequences**: Encryption keys must be securely injected via environment configuration; decrypted OTP can only be read once.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-007: Atomic Database Updates for Delivery Slot Concurrency Protection
- **Decision**: Enforce delivery slot capacity limits via atomic conditional database updates (`UPDATE delivery_slots SET booked_count = booked_count + 1 WHERE id = :id AND booked_count < capacity_limit`).
- **Reason**: Prevents overbooking race conditions when multiple residents attempt to schedule evening delivery slots simultaneously.
- **Alternatives considered**:
  - *Application-level synchronized blocks*: Fails when running multiple backend application instances.
- **Consequences**: Guarantees strict capacity limits without requiring distributed lock managers.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-008: Testing & API Documentation Standards
- **Decision**: Standardize on JUnit 5 and Mockito for automated unit and integration tests, Postman collections for manual and regression API testing, and OpenAPI 3.0 / Swagger (springdoc-openapi-starter-webmvc-ui 3.2.0) for interactive API documentation.
- **Reason**: Guarantees test reliability, clear contract definitions across teams, and reproducible API testing workflows without custom test harnesses.
- **Alternatives considered**:
  - *Manual ad-hoc testing*: Error-prone and unverifiable.
- **Consequences**: All endpoints must maintain OpenAPI annotations and corresponding Postman requests.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-009: Provisional API Security Baseline & Future Authentication Architecture
- **Decision**: Adopt a provisional API security baseline in Phase 1 that establishes stateless session policy, disables CSRF for REST APIs, permits only `/api/v1/health` and OpenAPI documentation, and returns HTTP 401 Unauthorized for unauthenticated access to protected routes via an explicit `AuthenticationEntryPoint`. Full authentication and authorization will be designed and implemented in Phase 3.
- **Reason**: Allows the foundation and telemetry endpoints to be validated without prematurely locking in authentication mechanics before the Phase 3 architecture review.
- **Alternatives considered**:
  - *Immediate implementation of JWT or Basic Auth*: Premature for Phase 1 and risks building an unapproved security model before user/resident entities exist.
  - *Leaving all routes open during Phase 1*: Rejected as a critical security risk that fails to establish default-deny boundaries.
- **Consequences**: The architecture decision between **Bearer JWTs** vs **HttpOnly Secure Sessions** is explicitly reserved for Phase 3 evaluation. The distinction between HTTP 401 (unauthenticated) and HTTP 403 (authenticated but unauthorized) is preserved.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-010: Database Migration Strategy — Flyway
- **Decision**: Adopt Flyway for version-controlled, reproducible SQL database migrations (`src/main/resources/db/migration/V1__initial_schema.sql`).
- **Reason**: Flyway executes plain, native MySQL SQL scripts without requiring XML/YAML DSL abstractions, making it highly transparent and straightforward for beginner-level student developers while providing production-grade schema checksumming.
- **Alternatives considered**:
  - *Liquibase*: Powerful, but uses verbose XML/YAML format with higher complexity and unnecessary overhead for our schema scope.
  - *Hibernate `ddl-auto=update`*: Unsafe for production; prone to data loss and lacks version audit history.
- **Consequences**: Developers must author versioned `.sql` scripts and never modify historical migration files once merged.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-011: Society-Level Multi-Tenancy Partitioning
- **Decision**: Include `society_id` as a foreign key on all core domain tables (`buildings`, `apartment_units`, `users`, `parcels`, `delivery_slots`) from Day 1.
- **Reason**: Gated apartment communities require strict legal and operational privacy. Enforcing `society_id` in the database prevents cross-society data leakage and avoids complex retrofitting when expanding beyond the first pilot society.
- **Alternatives considered**:
  - *Single-society hardcoded schema*: Simpler initially, but requires a complete database schema overhaul and massive data migrations to support a second complex later.
- **Consequences**: Queries filtering units, slots, and parcels must include `society_id` in `WHERE` clauses (supported by composite indexes).
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-012: Multi-Parcel Bundling per Delivery Booking
- **Decision**: Model `delivery_bookings` as an apartment unit reservation that bundles one or more received parcels, generating a single combined doorstep run and a single NexDrop Handover OTP.
- **Reason**: When residents have multiple packages delivered on the same day, requiring separate slots and separate OTP verifications creates terrible user experience for residents and delivery runners.
- **Alternatives considered**:
  - *Strict 1:1 Parcel to Booking model*: Simpler table relationship, but runner must ring the bell 3 times and verify 3 separate OTPs for 3 packages for the same apartment.
- **Consequences**: Parcel table links to `delivery_bookings` via nullable `booking_id`; Handover OTP is generated at the booking level.
- **Date**: 2026-11-06
- **Status**: PROPOSED
