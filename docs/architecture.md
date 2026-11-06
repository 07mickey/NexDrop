# Architecture

This document describes the high-level system architecture, component boundaries, and technical decisions for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. System Overview

NexDrop follows a layered, domain-centric architecture built on Spring Boot and MySQL. It coordinates external courier package arrival, reception intake and holding, resident slot scheduling, and internal doorstep delivery runs.

```mermaid
graph TD
    Client["Client Devices (Resident App / Staff Web / Scanner)"] -->|HTTPS / REST| APILayer["REST API Layer (@RestController)"]
    APILayer -->|Security Filter & JWT| SecurityLayer["Spring Security & RBAC"]
    SecurityLayer -->|DTOs & Commands| ServiceLayer["Domain Services (Business Logic)"]
    
    subgraph Core Services
        ParcelService["Parcel Intake & Lifecycle Service"]
        OtpService["Courier OTP Delegation & Encryption Service"]
        SlotService["Delivery Slot & Concurrency Service"]
        HandoverService["Doorstep Handover OTP Service"]
        NotificationService["Resident Notification Service"]
    end
    
    ServiceLayer --> CoreServices
    CoreServices -->|JPA / Hibernate| RepoLayer["Spring Data JPA Repositories"]
    RepoLayer --> MySQL[(MySQL 8.0 Database)]
    ParcelService --> PhotoStorage["Parcel Photo Asset Store (Local / Volume)"]
```

---

## 2. Layer Responsibilities

### 2.1 API & Presentation Layer (`com.nexdrop.domain.*.controller`)
- Exposes RESTful JSON endpoints.
- Validates request payload constraints (`@Valid`, Jakarta Bean Validation).
- Enforces role-based permissions via Spring Security (`@PreAuthorize`).
- Documents endpoints using OpenAPI 3.0 annotations for Swagger UI and Postman export.

### 2.2 Security & Encryption Layer (`com.nexdrop.security`)
- Role-Based Access Control (RBAC):
  - `ROLE_RESIDENT`: Can register expected parcels, delegate OTPs, book delivery slots, and view handover OTPs for their own unit.
  - `ROLE_RECEPTION`: Can view expected arrivals, perform physical intake, capture photos, and request one-time courier OTP viewing.
  - `ROLE_RUNNER`: Can view assigned delivery run manifests, update delivery progress, and submit handover OTPs.
  - `ROLE_ADMIN`: Can manage units, users, slot capacities, and inspect security audit logs.
- Courier OTP Encryption: Utilizes AES-256-GCM authenticated encryption for resident-delegated OTPs stored in MySQL.
- Handover OTP Generation: Produces cryptographically random verification codes hashed with BCrypt.

### 2.3 Domain Service Layer (`com.nexdrop.domain.*.service`)
- Enforces business invariants:
  - Verifying parcel condition and rejecting intake for `OPEN_BOX` or `CUSTOMER_ONLY` deliveries.
  - Enforcing strict one-time access on delegated courier OTPs and immediately dispatching access notifications to residents.
  - Atomic slot capacity verification to prevent overbooking during high-traffic scheduling windows.
  - Dispatching runner manifests and verifying NexDrop handover OTPs at the doorstep.

### 2.4 Persistence Layer (`com.nexdrop.domain.*.repository`)
- Spring Data JPA with Hibernate object-relational mapping.
- MySQL 8.0+ relational database with InnoDB storage engine for ACID transaction guarantees.
- Schema versioning via Flyway migrations (`V1__initial_schema.sql` `[PROPOSED]`).
- Row-level locking and atomic conditional queries for slot capacity reservation.
- Society-level tenant boundary enforced via `society_id` foreign keys across domain models.

---

## 3. Approved Technology Decisions

| Component | Approved Technology | Details & Justification |
| :--- | :--- | :--- |
| **Language** | Java 21 LTS | Modern LTS Java runtime (Records, Virtual Threads, Pattern Matching, compiler release 21). |
| **Framework** | Spring Boot 4.1.2 | Approved enterprise framework (Spring WebMVC, Spring Data JPA / Hibernate, Spring Security). |
| **Database** | MySQL 8.0+ | Relational integrity, row-level locking for slot reservations, strong indexing. Driver: `com.mysql:mysql-connector-j`. |
| **ORM** | Spring Data JPA / Hibernate | Object-relational mapping, transactional boundaries, and repository abstractions. |
| **Database Migration** | Flyway `[PROPOSED]` | Plain SQL versioned migrations (`V1__initial_schema.sql`) for transparent, beginner-friendly DDL management. |
| **Security** | Spring Security | Role-Based Access Control (RBAC), authentication, and authorization filters. |
| **Build Tool** | Apache Maven | Standardized build lifecycle via `pom.xml`, Maven Wrapper (`mvnw`), and wrapper properties. |
| **Testing** | JUnit 5 & Mockito | Comprehensive unit and integration test coverage. |
| **API Testing** | Postman | End-to-end API verification collections. |
| **API Documentation** | OpenAPI 3.0 / Swagger | Standardized interactive contract documentation (`springdoc-openapi-starter-webmvc-ui:3.2.0`). |
| **Frontend Strategy** | Stitch (Planned / Separate Phase) | Frontend design will be created using Stitch in a dedicated subsequent phase. No frontend code is built now. |
| **Containerization** | Docker (Optional / Non-Mandatory) | Docker is not mandatory for local execution. Standard Maven runs and native MySQL are fully supported. |

---

## 4. Key Architectural Patterns

### 4.1 Courier OTP Protection, Authenticated Encryption & One-Time Access Invariant
- Courier OTPs are encrypted with **AES-256-GCM** with a unique 12-byte random IV/nonce and 16-byte authentication tag per encryption event.
- Stored with `key_version` to support zero-downtime key rotation.
- A 60-second recovery window hash (`recovery_token_hash`) prevents lost OTP views due to staff cellular network interruptions while guaranteeing single-use to third parties.
- Access audit records (`otp_access_logs`) log staff identity, terminal IP, and timestamp.
- **Rule**: Viewing a courier OTP does **not** transition a parcel to received status. Only a physical intake confirmation with condition assessment creates internal building custody.

### 4.2 Slot Reservation Concurrency Protection
- Delivery slot tables maintain `booked_count` and `capacity_limit`.
- Booking operations execute under transactional atomic updates:
  ```sql
  UPDATE delivery_slots 
  SET booked_count = booked_count + 1 
  WHERE id = :slotId AND booked_count < capacity_limit AND is_active = TRUE;
  ```
- If zero rows are affected, the service throws `SlotCapacityExceededException`, immediately prompting the resident to choose another window.

### 4.3 Distinct Handover OTP & Multi-Parcel Bundling
- To avoid reliance on external courier codes, NexDrop issues an internal **Handover OTP** when a parcel is out for doorstep delivery.
- A single delivery booking can bundle multiple parcels for the same apartment unit, generating **one** verified handover run and **one** NexDrop handover OTP for the resident.
- Stored as a salted BCrypt hash with max 3 failed attempt verification limits.

### 4.4 Local Filesystem Asset Storage with Relative Database Keys
- Photographs captured during intake or handover are stored in a managed local directory (`uploads/parcel-photos/{society_code}/{year}/{month}/{uuid}.jpg`).
- Database records only relative paths, file size, SHA-256 checksum, and MIME types.
- Enables frictionless future migration to S3/MinIO cloud storage post-MVP without modifying database schema.
