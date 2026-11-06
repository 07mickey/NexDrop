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
- Extracts operation headers, including the mandatory `Idempotency-Key: <UUID>` for courier OTP access.

### 2.2 Security & Encryption Layer (`com.nexdrop.security`)
- Role-Based Access Control (RBAC):
  - `ROLE_RESIDENT`: Registers expected parcels, delegates courier OTPs, schedules multi-parcel delivery bookings, confirms direct deliveries, and retrieves handover OTPs for their own apartment unit.
  - `ROLE_RECEPTION`: Views incoming expected deliveries, requests one-time decrypted courier OTPs (with idempotent recovery), executes physical reception intake, and assigns runners to delivery runs.
  - `ROLE_RUNNER`: Views assigned delivery run manifests, marks packages out for delivery, submits resident handover OTPs, and logs delivery attempts with item-level outcomes.
  - `ROLE_ADMIN`: Manages housing societies, buildings, apartment units, user accounts, delivery slot capacities, and inspects immutable security audit logs.
- Courier OTP Encryption: Utilizes **AES-256-GCM** authenticated encryption with unique 12-byte initialization vectors and 16-byte authentication tags. Keys are versioned (`key_version`) and supplied via environment variables.
- Handover OTP Generation: Produces cryptographically random 6-digit verification passcodes (`SecureRandom`), hashed with salted BCrypt, restricted to 3 maximum verification attempts.

### 2.3 Domain Service Layer (`com.nexdrop.domain.*.service`)
- Enforces core business invariants:
  - Delivery restrictions: routes `STANDARD` packages to reception holding while diverting `OPEN_BOX` and `CUSTOMER_ONLY` parcels to direct customer acceptance.
  - Single-active courier OTP delegation per parcel with atomic invalidation of older recovery windows upon resident reauthorization.
  - One-time courier OTP retrieval with bounded idempotent recovery strictly for the authenticated staff member and hashed idempotency key.
  - Resident alerts dispatched strictly on initial OTP access (suppressed on idempotent retries).
  - Atomic slot capacity verification based on apartment visits / bookings to prevent overbooking.
  - Multi-parcel bundling and item-level delivery outcome management (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`).
  - Runner assignment tracking and doorstep handover verification via unified Handover OTP.

### 2.4 Persistence Layer (`com.nexdrop.domain.*.repository`)
- Spring Data JPA with Hibernate object-relational mapping.
- MySQL 8.0+ relational database with InnoDB storage engine for ACID transaction guarantees.
- Schema versioning via Flyway plain SQL migrations (`src/main/resources/db/migration/V1__initial_schema.sql` `[RECOMMENDED FOR ACCEPTANCE]`).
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
| **Database Migration** | Flyway `[RECOMMENDED]` | Plain SQL versioned migrations (`V1__initial_schema.sql`) for transparent, reproducible DDL management. |
| **Security** | Spring Security | Role-Based Access Control (RBAC), authentication, and authorization filters. |
| **Build Tool** | Apache Maven | Standardized build lifecycle via `pom.xml`, Maven Wrapper (`mvnw`), and wrapper properties. |
| **Testing** | JUnit 5 & Mockito | Comprehensive unit and integration test coverage. |
| **API Testing** | Postman | End-to-end API verification collections. |
| **API Documentation** | OpenAPI 3.0 / Swagger | Standardized interactive contract documentation (`springdoc-openapi-starter-webmvc-ui:3.2.0`). |
| **Frontend Strategy** | Stitch (Planned / Separate Phase) | Frontend design will be created using Stitch in a dedicated subsequent phase. No frontend code is built now. |
| **Containerization** | Docker (Optional / Non-Mandatory) | Docker is not mandatory for local execution. Standard Maven runs and native MySQL are fully supported. |

---

## 4. Key Architectural Patterns

### 4.1 Courier OTP Protection, Controlled Recovery & Active Delegation Invariant
- **The Three Expiry Boundaries**:
  1. *External Courier OTP Validity*: Governed solely by the external e-commerce merchant/courier. NexDrop has no external integration to know when it expires; NexDrop does not invent courier expiry periods.
  2. *NexDrop Resident Authorisation Validity*: Resident-controlled delegation state. Active while `status = 'PENDING'` or during an open recovery window; terminates when consumed, explicitly revoked, or atomically superseded.
  3. *One-Time Access Recovery Window `[PROPOSED]`*: Transient internal window (`first_accessed_at + 60s` `[PROPOSED]`), strictly bound to the authenticated staff ID and hashed idempotency key, protecting against mobile network packet drops.
- **Controlled Idempotent Recovery Protocol**:
  - The client provides an `Idempotency-Key: <UUID>` header with staff credentials. The server computes `idempotency_key_hash = SHA256(key)`.
  - Initial access sets `status = 'ACCESSED'`, `first_accessed_by_staff_id = :staffId`, `first_accessed_at = NOW()`, `recovery_expires_at = NOW() + INTERVAL 60 SECOND`, decrypts the OTP, logs `INITIAL_SUCCESS`, and sends an instant push alert to the resident.
  - Retries within 60 seconds with matching staff ID and matching `idempotency_key_hash` return the decrypted OTP and log `IDEMPOTENT_RETRY` **without sending another notification to the resident**.
  - Any request from another staff member, with a mismatched key, or after 60 seconds is rejected with `HTTP 409 Conflict`.
- **Active Parcel ID Invariant & Reauthorization Boundary**:
  - `courier_otp_delegations` enforces `UNIQUE KEY uk_active_otp_per_parcel (active_parcel_id)`.
  - An active delegation retains `active_parcel_id = parcel_id` while `PENDING` AND while `ACCESSED` with an open recovery window (`recovery_expires_at > NOW()`).
  - If a resident submits a new authorization, a single ACID transaction atomically:
    1. Sets the older delegation's `status = 'REVOKED'`, `recovery_expires_at = CURRENT_TIMESTAMP` (invalidating any open recovery attempt), and `active_parcel_id = NULL`.
    2. Inserts the new delegation with `active_parcel_id = parcel_id` and `status = 'PENDING'`.
  - This guarantees that an old delegation does not become inactive for uniqueness purposes while its recovery window is open, unless atomically invalidated.
- **Strict Invariant**: Viewing an OTP **never** counts as proof of physical delivery or custody.

### 4.2 Slot Reservation Concurrency & Apartment-Visit Capacity
- The MVP capacity metric is strictly **apartment visits / bookings**. One booking bundling multiple parcels for the same apartment counts as **one apartment visit**.
- Slot capacity limits are configurable per slot and society (no hardcoded assumption of 15–20 visits).
- Slot reservations execute under transactional atomic updates:
  ```sql
  UPDATE delivery_slots 
  SET booked_count = booked_count + 1 
  WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE;
  ```
- If 0 rows are affected, the service throws `SlotCapacityExceededException`, immediately prompting the resident to select an alternate window.
- The capacity update, booking creation (`delivery_bookings`), and parcel bundling (`booking_parcels`) commit or roll back together in a single ACID transaction.
- Cancellation releases capacity if and only if booking status changes from `CONFIRMED` to `CANCELLED`, preventing double-decrement.

### 4.3 Multi-Parcel Bundling, Staff Assignment & Unified Handover Verification
- Residents can bundle up to $N$ received parcels destined for the same flat into a single delivery booking stop via `booking_parcels`.
- **Single Active Booking Invariant**: Enforced via `UNIQUE KEY uk_active_booking_parcel (active_parcel_id)` in `booking_parcels`.
- **Staff Assignment History**: Runner assignments and reassignments are recorded in `delivery_assignments`.
- **Unified Handover OTP**: One NexDrop Handover OTP per doorstep booking stop (and self-pickup). Stored as a salted BCrypt hash with 3-attempt lockout.
  - **The OTP verifies recipient identity for that stop; it does NOT automatically mark all parcels as delivered.**
  - Item-level outcomes (`DELIVERED`, `FAILED_DAMAGED`, `REJECTED_BY_RESIDENT`) are logged individually in `booking_parcels`.
  - Incomplete handovers log a `PARTIAL_HANDOVER` in `delivery_attempts` (explicitly referencing `assignment_id`). Undelivered parcels return to reception storage via `parcel_intakes(intake_type = 'RETURN_TO_STORAGE')` with status `RETURNED_TO_STORAGE`.

### 4.4 Direct Courier-to-Resident Delivery (Bypassing Reception)
- For `OPEN_BOX` and `CUSTOMER_ONLY` parcels:
  - Reception staff **must not** accept through the standard process.
  - Customer receives the package directly from the courier at the gate or entrance.
  - NexDrop records direct receipt **only after explicit resident confirmation** in the resident app.
  - Status is explicitly labeled as **resident-reported**: `DELIVERED_DIRECT_RESIDENT_CONFIRMED`.
  - NexDrop does not claim courier delivery confirmation without an official third-party courier integration.
  - Removes unsupported assumption that customer-only parcels require government ID.

### 4.5 Self-Pickup via Unified Handover OTP
- Reception self-pickup uses the **same NexDrop Handover OTP** as doorstep delivery.
- No separate digital claim pass is implemented in the MVP.
- Self-pickup slot requirements (walk-in vs reserved desk window) remain marked `[TBD]`.

### 4.6 Society-Level Multi-Tenancy via Composite Foreign Keys
- Housing societies require strict tenant boundary enforcement.
- Database constraints prevent cross-society references:
  - `buildings(id, society_id)` is unique; `apartment_units` references `buildings(id, society_id)`.
  - `users` phone numbers are scoped per society: `UNIQUE(society_id, phone_number)`, allowing residents to hold accounts in multiple societies.
  - Multiple occupants per unit can hold distinct accounts referencing `(unit_id, society_id)`.
  - `delivery_assignments` and `delivery_attempts` enforce society matching via composite foreign keys.
  - Database schema constraints physically reject cross-society associations even if application-level checks fail.

---

## 5. Unresolved Decisions (Marked TBD)

1. Self-Pickup Slot Scheduling Requirements: Reserved desk slot vs walk-in desk hours `[TBD]`.
2. Recovery Window Duration: 60 seconds proposed for staff mobile network recovery `[PROPOSED]`.
3. Photograph Retention Window: Proposed 30-day retention prior to asset archiving `[TBD]`.
