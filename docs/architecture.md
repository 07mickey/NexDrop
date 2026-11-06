# Architecture

This document describes the high-level system architecture, component boundaries, and technical decisions for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. System Overview

NexDrop follows a layered, domain-centric architecture built on Spring Boot and MySQL. It coordinates external courier package arrival, reception intake and holding, resident slot scheduling, runner dispatch, and internal doorstep delivery runs.

```mermaid
graph TD
    Client["Client Devices (Resident App / Staff Web / Scanner)"] -->|HTTPS / REST| APILayer["REST API Layer (@RestController)"]
    APILayer -->|Security Filter & JWT / Session [TBD]| SecurityLayer["Spring Security & RBAC"]
    SecurityLayer -->|DTOs & Commands| ServiceLayer["Domain Services (Business Logic)"]
    
    subgraph Core Services
        ParcelService["Parcel Intake & Lifecycle Service"]
        CourierOtpService["Courier OTP Delegation & Encryption Service"]
        SlotService["Delivery Slot & Concurrency Service"]
        BookingService["Multi-Parcel Delivery Booking Service"]
        AssignmentService["Runner Assignment & Manifest Service"]
        HandoverService["Unified Handover OTP & Verification Service"]
        NotificationService["Resident Notification Service"]
        AuditService["Immutable Parcel Audit History Service"]
    end
    
    ServiceLayer --> CoreServices
    CoreServices -->|JPA / Hibernate| RepoLayer["Spring Data JPA Repositories"]
    RepoLayer --> MySQL[(MySQL 8.0 Database - InnoDB)]
    ParcelService --> PhotoStorage["Parcel Photo Asset Store (Local Filesystem)"]
```

---

## 2. Layer Responsibilities

### 2.1 API & Presentation Layer (`com.nexdrop.domain.*.controller`)
- Exposes RESTful JSON endpoints.
- Validates request payload constraints (`@Valid`, Jakarta Bean Validation).
- Enforces role-based permissions via Spring Security (`@PreAuthorize`).
- Documents endpoints using OpenAPI 3.0 annotations for Swagger UI and Postman export.
- Extracts operation headers, including:
  - `Idempotency-Key: <UUID>` for courier OTP access.
  - `Idempotency-Key: <UUID>` for resident booking creation (scoped with request payload hashing).

### 2.2 Security & Encryption Layer (`com.nexdrop.security`)
- Role-Based Access Control (RBAC):
  - `ROLE_RESIDENT`: Registers expected parcels, delegates courier OTPs, creates multi-parcel delivery bookings (`DOORSTEP_DELIVERY` or `SELF_PICKUP`), confirms direct deliveries, and views handover OTPs for their own apartment unit.
  - `ROLE_RECEPTION`: Views incoming expected deliveries, requests one-time decrypted courier OTPs (with idempotent recovery), executes physical reception intake, and assigns runners to delivery runs.
  - `ROLE_RUNNER`: Views assigned delivery run manifests, marks packages out for delivery, submits resident handover OTPs, and logs delivery attempts with item-level outcomes.
  - `ROLE_ADMIN`: Manages housing societies, buildings, apartment units, user accounts, delivery slot capacities, and inspects immutable security audit logs.
- Courier OTP Encryption: Utilizes **AES-256-GCM** authenticated encryption with unique 12-byte initialization vectors and 16-byte authentication tags. Keys are versioned (`key_version`) and supplied via environment variables.
- Handover OTP Generation: Produces cryptographically random 6-digit verification passcodes (`SecureRandom`), hashed with salted BCrypt, restricted to 3 maximum verification attempts. Supports multiple historical records per booking with at most one active OTP. Anti-bypass rules prohibit resident regeneration of locked OTPs.

### 2.3 Domain Service Layer (`com.nexdrop.domain.*.service`)
- Enforces core business invariants:
  - Delivery restrictions: routes `STANDARD` packages to reception holding while diverting `OPEN_BOX` and `CUSTOMER_ONLY` parcels to direct customer acceptance.
  - Single-active courier OTP delegation per parcel with atomic invalidation of older recovery windows upon resident reauthorization. CHECK constraint ensures active parcel references match primary parent.
  - One-time courier OTP retrieval with bounded idempotent recovery strictly for the authenticated staff member and hashed idempotency key.
  - Resident alerts dispatched strictly on initial OTP access (suppressed on idempotent retries).
  - Booking idempotency handled across discrete transaction boundaries: initial booking attempt in an isolated transaction (`REQUIRES_NEW`), rollback on duplicate-key race, and fresh read-only boundary for replay queries.
  - Atomic slot capacity verification for `DOORSTEP_DELIVERY` bookings (capacity is not consumed by `SELF_PICKUP`).
  - Multi-parcel bundling ensuring parcels belong to the booking flat.
  - Runner assignment tracking and doorstep handover verification via unified Handover OTP.

### 2.4 Persistence Layer (`com.nexdrop.domain.*.repository`)
- Spring Data JPA with Hibernate object-relational mapping.
- MySQL 8.0+ relational database with InnoDB storage engine for ACID transaction guarantees.
- Schema versioning via Flyway plain SQL migrations (`src/main/resources/db/migration/V1__initial_schema.sql` `[ACCEPTED]`).
- Row-level locking and atomic conditional queries for slot capacity reservation and OTP state changes.
- Multi-tenancy isolation enforced via `society_id` and composite foreign keys across all domain models.

---

## 3. Approved Technology Decisions

| Component | Approved Technology | Details & Justification |
| :--- | :--- | :--- |
| **Language** | Java 21 LTS | Modern LTS Java runtime (Records, Virtual Threads, Pattern Matching, compiler release 21). |
| **Framework** | Spring Boot 4.1.2 | Approved enterprise framework (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`). |
| **Database** | MySQL 8.0+ | Relational integrity, row-level locking for slot reservations, strong indexing. Driver: `com.mysql:mysql-connector-j`. |
| **ORM** | Spring Data JPA / Hibernate | Object-relational mapping, transactional boundaries, and repository abstractions. |
| **Database Migration** | Flyway (`ACCEPTED`) | Plain SQL versioned migrations (`V1__initial_schema.sql`) for transparent, reproducible DDL management. |
| **Security** | Spring Security | Role-Based Access Control (RBAC), authentication, and authorization filters. |
| **Build Tool** | Apache Maven | Standardized build lifecycle via `pom.xml`, Maven Wrapper (`mvnw`), and wrapper properties. |
| **Testing** | JUnit 5 & Mockito | Comprehensive unit and integration test coverage. |
| **API Testing** | Postman | End-to-end API verification collections. |
| **API Documentation** | OpenAPI 3.0 / Swagger | Standardized interactive contract documentation (`springdoc-openapi-starter-webmvc-ui:3.2.0`). |
| **Frontend Strategy** | Stitch (Planned / Separate Phase) | Frontend design will be created using Stitch in a dedicated subsequent phase. No frontend code is built now. |
| **Containerization** | Docker (Optional / Non-Mandatory) | Docker is not mandatory for local execution. Standard Maven runs and native MySQL are fully supported. |

---

## 4. Key Architectural Patterns

### 4.1 User Identity Model (MVP Simplification)
- **One User, One Society**: In the MVP, a user account belongs strictly to one society. Global multi-society accounts are deferred until a genuine operational requirement arises.
- **Multiple Residents per Apartment**: Multiple user accounts can reference the same `(unit_id, society_id)`, allowing family members or flatmates separate logins.
- **Society-Scoped Uniqueness**: Phone number is unique within the society (`UNIQUE(society_id, phone_number)`). Email is optional and unique within the society if provided.

### 4.2 Self-Pickup vs Doorstep Delivery Booking Models
- Bookings explicitly specify `booking_type`:
  - `DOORSTEP_DELIVERY`: Requires a delivery slot (`slot_id IS NOT NULL`) and consumes 1 apartment-visit unit from slot capacity.
  - `SELF_PICKUP`: Does **not** require or consume a delivery slot (`slot_id = NULL`). Does not decrement runner slot capacity.
- Both delivery methods utilize the **same unified NexDrop Handover OTP** to verify the resident's identity.
- Self-pickup desk scheduling policy (walk-in desk hours vs scheduled pickup windows) remains marked `[TBD]`.

### 4.3 Composite Relational Constraints & Defense-in-Depth
- **Unit Matching Invariant**: The database enforces that a booking and its bundled parcels belong to the exact same society AND exact same apartment flat:
  - `booking_parcels` maintains composite foreign keys `(booking_id, society_id, unit_id) REFERENCES delivery_bookings(id, society_id, unit_id)` and `(parcel_id, society_id, unit_id) REFERENCES parcels(id, society_id, unit_id)`.
- **Photo Intake Invariant**: `parcel_photos` enforces `FOREIGN KEY (intake_id, parcel_id, society_id) REFERENCES parcel_intakes(id, parcel_id, society_id)`, physically guaranteeing that photos cannot link to an intake of a different parcel.
- **OTP Access Log Invariant**: `otp_access_logs` enforces `FOREIGN KEY (delegation_id, parcel_id, society_id) REFERENCES courier_otp_delegations(id, parcel_id, society_id)`.
- **Assignment & Attempt Matching Invariants**:
  - `delivery_assignments` maintains candidate key `UNIQUE KEY uk_assignment_booking_runner (id, booking_id, runner_id, society_id)`.
  - `delivery_attempts` references `FOREIGN KEY (assignment_id, booking_id, runner_id, society_id) REFERENCES delivery_assignments(id, booking_id, runner_id, society_id)`, physically guaranteeing that doorstep delivery attempts cannot be logged by a runner different from the assigned runner.
- **Active Parent Reference Invariants**:
  - `booking_parcels` enforces `CONSTRAINT chk_booking_parcel_active CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)`.
  - `courier_otp_delegations` enforces `CONSTRAINT chk_delegation_active_parcel CHECK (active_parcel_id IS NULL OR active_parcel_id = parcel_id)`.
  - `handover_otps` enforces `CONSTRAINT chk_handover_active_booking CHECK (active_booking_id IS NULL OR active_booking_id = booking_id)`.

### 4.4 Booking-Creation Idempotency Protocol & Transaction Boundaries
- Resident client sends `Idempotency-Key: <UUID>` header along with the booking payload.
- Server computes `idempotency_key_hash` and `request_payload_hash` (SHA-256 of canonical JSON).
- `delivery_bookings` enforces `UNIQUE KEY uk_booking_resident_idempotency (society_id, resident_id, idempotency_key_hash)`.
- **Spring Transaction Boundary Separation**:
  - The booking attempt executes within an isolated transaction boundary (`REQUIRES_NEW`).
  - If a concurrent duplicate occurs, the database throws `DuplicateKeyException`, which marks that isolated transaction as rollback-only and rolls back its speculative slot capacity increment.
  - The outer service catches the exception and opens a fresh read-only transaction to query the winning booking by `(society_id, resident_id, idempotency_key_hash)`.
  - Compares payload hashes: matching payload returns `HTTP 200 OK` (original booking); differing payload returns `HTTP 409 Conflict`.

### 4.5 Handover OTP Lifecycle & Anti-Bypass Lockout Rules
- Table `handover_otps` supports multiple historical records per booking while guaranteeing **at most one active OTP** via `UNIQUE KEY uk_active_handover_otp (active_booking_id)`.
- When an OTP is active, `active_booking_id = booking_id`.
- Terminal states (`VERIFIED`, `EXPIRED`, `LOCKED`, `SUPERSEDED`) clear `active_booking_id = NULL` and can never revert to `ACTIVE`.
- **Anti-Bypass Rule**: If an active OTP reaches 3 failed attempts (`status = 'LOCKED'`), resident self-service regeneration is blocked; supervisor override is required to reset the lockout.

### 4.6 Courier OTP Protection, Controlled Recovery & Active Delegation Invariant
- Courier OTPs are encrypted with **AES-256-GCM** with 12-byte IV and 16-byte tag.
- Multiple delegations permitted per parcel with at most one active delegation or open recovery window via `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`.
- Staff requests pass `Idempotency-Key` (persisted as SHA-256 hash). Bounded recovery window (`[PROPOSED]`, 60s) allows retry by the same authenticated staff member without re-notifying the resident.
- An older delegation's recovery window is atomically invalidated upon resident reauthorization.
- Viewing an OTP **never** counts as proof of physical delivery or custody.

### 4.7 Direct Courier-to-Resident Delivery (Bypassing Reception)
- For `OPEN_BOX` and `CUSTOMER_ONLY` parcels:
  - Reception staff must not accept through the standard process.
  - Customer receives package directly from the courier at the gate or entrance.
  - NexDrop records direct receipt **only after explicit resident confirmation** in the app.
  - Status is labeled as **resident-reported**: `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.
  - Removes unsupported assumption that customer-only parcels require government ID.

### 4.8 Atomic Cancellation & Slot Capacity Boundary
- Executed within a single database transaction:
  1. Conditionally update booking: `UPDATE delivery_bookings SET status = 'CANCELLED' WHERE id = :bookingId AND status = 'CONFIRMED'`. If 0 rows updated, transaction aborts.
  2. If `booking_type == 'DOORSTEP_DELIVERY'`, conditionally decrement slot capacity: `UPDATE delivery_slots SET booked_count = booked_count - 1 WHERE id = :slotId AND booked_count > 0`.
  3. If `booking_type == 'SELF_PICKUP'`, slot capacity decrement is skipped.
  4. Invalidate active handover OTP and unbind bundled parcels (`active_parcel_id = NULL`).
  - If any step fails, the entire transaction rolls back cleanly.

---

## 5. Unresolved Decisions (Marked TBD)

1. Self-Pickup Desk Scheduling Policy: Walk-in during desk hours vs scheduled desk window `[TBD]`.
2. Recovery Window Duration: 60 seconds proposed for staff mobile network recovery `[PROPOSED]`.
3. Photograph Retention Window: Proposed 30-day retention prior to asset archiving `[TBD]`.
