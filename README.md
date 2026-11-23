# NexDrop

**Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**

NexDrop eliminates package-related anxiety, front-desk clutter, and daytime work interruptions for residential apartment communities. It coordinates expected online deliveries, authorized reception acceptance, parcel verification, resident alerts, scheduled evening doorstep delivery, and cryptographic OTP-verified physical handover.

> [!NOTE]
> **Project State:** Complete & Verified Implementation.
> The complete Spring Boot 4.1.2 REST backend (Java 21 LTS), MySQL 8.4 LTS persistence layer with Flyway migrations (V1–V5), and responsive web frontend (`nexdrop/`) featuring Three.js 3D residential complex visualization, 4 role portals (Resident, Reception, Runner, Admin), in-app notifications with Server-Sent Events (SSE), and a dedicated Demo Guide are fully implemented and verified.

---

## 1. Core Problems Solved

1. **Undisturbed Focus for Residents**: Residents working from home are no longer disturbed by unscheduled courier calls, doorbell chimes, or security gate intercom interruptions during work hours.
2. **Parcel Security & Chain of Custody**: Reception verifies, photographs, documents, and stores packages securely on designated racks until the resident requests doorstep delivery.
3. **Resident-Controlled Delivery OTP Authorization**: Commercial courier deliveries (Amazon, Flipkart, etc.) requiring a delivery PIN at the main gate are securely handled. Residents pre-register incoming parcels with AES-256-GCM encrypted OTPs. Reception staff can reveal the OTP once upon arrival without prior approval (with instant resident notification), while all subsequent reveals strictly require explicit resident approval.
4. **Anti-Bypass Doorstep Delivery Verification**: Doorstep deliveries are secured with an ephemeral 6-digit Handover OTP generated upon booking. Runners verify the resident's PIN at the apartment door; PIN hashes are verified cryptographically via BCrypt with anti-lockout guards.
5. **Resident Special Handling Requests**: Residents submit special handling needs (fragile hold, cold storage, heavy lift assistance) directly to the reception inbox with full lifecycle tracking and real-time updates.

---

## 2. Technology Stack

- **Backend Runtime**: Java 21 LTS (OpenJDK 21)
- **Backend Framework**: Spring Boot 4.1.2 (Spring Web, Spring Data JPA / Hibernate, Spring Security)
- **Database**: MySQL 8.4 LTS (InnoDB, `utf8mb4_0900_ai_ci`, Flyway versioned migrations V1–V5)
- **Security & Cryptography**:
  - Stateless HMAC-SHA256 JWT Authentication & Multi-Tenant Role-Based Access Control (RBAC)
  - AES-256-GCM authenticated encryption for resident delivery OTPs (12-byte IV, 128-bit authentication tag)
  - Salted BCrypt password and resident Handover OTP hashing with failure throttling
  - Dual-threshold in-memory rate limiting against brute-force attacks
- **Real-Time Communication**: Server-Sent Events (SSE) via native Spring `SseEmitter` with single-use connection tickets, `Last-Event-ID` reconnection replay, and automated frontend REST polling fallback
- **API Documentation**: OpenAPI 3.0 / Swagger UI (`http://localhost:8080/swagger-ui.html`)
- **Frontend Architecture**: Modern Vanilla HTML5, CSS3 Custom Properties (Design Tokens), ES Modules JavaScript, Three.js 3D Architectural Complex
- **Build & Dev Tools**: Apache Maven (`mvn`), Python 3 (`scripts/dev_proxy_server.py`), Docker & Docker Compose

---

## 3. High-Level Architecture

NexDrop follows a clean layered domain architecture with strict multi-society tenant isolation (Composite Society Tenancy):

```
┌────────────────────────────────────────────────────────┐
│             NexDrop Modern Web Client (`nexdrop/`)     │
│   (Resident, Reception Desk, Doorstep Runner, Admin)   │
│   Three.js 3D Complex · Real-Time SSE Notifications    │
└───────────────────────────┬────────────────────────────┘
                            │ REST / JSON (JWT Bearer) & SSE
                            ▼
┌────────────────────────────────────────────────────────┐
│            Spring Boot Security & REST Layer           │
│  - JwtAuthenticationFilter & SecurityConfig (RBAC)     │
│  - AuthController (/api/v1/auth)                       │
│  - ParcelController & ParcelOtpAuthorizationController │
│  - SpecialRequestController (/api/v1/special-requests) │
│  - NotificationController (/api/v1/notifications)      │
│  - DeliveryBookingController & RunnerDeliveryController│
└───────────────────────────┬────────────────────────────┘
                            │ Domain Services & Invariants
                            ▼
┌────────────────────────────────────────────────────────┐
│                    Business Domain                     │
│  - Parcel Intake & Rack Storage Management (C1, C4)    │
│  - One-Time Initial & Repeat OTP Authorization Service │
│  - Special Handling Request Lifecycle Management       │
│  - In-App Notification & SSE Connection Management     │
│  - Scheduled Delivery Booking & Capacity Slots (C5, C6)│
│  - Runner Assignment & Handover OTP Verification (C7)  │
│  - AES-256-GCM Cryptographic Service                   │
└───────────────────────────┬────────────────────────────┘
                            │ Spring Data JPA / Hibernate
                            ▼
┌────────────────────────────────────────────────────────┐
│           MySQL 8.4 LTS Relational Database            │
│  - Schema Tables with Composite Multi-Tenant FKs       │
│  - Flyway Migrations (V1 Initial, V2 Special Requests, │
│    V3 Notifications SSE, V4 Parcel OTP Authorization,  │
│    V5 Initial Reveal Entitlement)                      │
└────────────────────────────────────────────────────────┘
```

---

## 4. Prerequisites

- **Java**: OpenJDK 21 LTS (`java -version`)
- **Maven**: Apache Maven 3.9+ (`mvn -version`)
- **Python**: Python 3.9+ (used by `scripts/dev_proxy_server.py`)
- **Docker & Docker Compose**: For local MySQL 8.4 database container

---

## 5. Environment Configuration

Copy `.env.example` to `.env` in the project root:

```bash
cp .env.example .env
```

| Environment Variable | Description | Default / Example |
|:---|:---|:---|
| `MYSQL_ROOT_PASSWORD` | Root password for MySQL Docker container | Provided in `.env.example` |
| `MYSQL_DATABASE` | Database name | `nexdrop_db` |
| `MYSQL_USER` | Dedicated application database user | `nexdrop_app` |
| `MYSQL_PASSWORD` | Application user password | Provided in `.env.example` |
| `SPRING_DATASOURCE_URL` | JDBC URL for MySQL 8.4 container | `jdbc:mysql://127.0.0.1:3307/nexdrop_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC` |
| `JWT_SECRET` | 256-bit secret key (min 64 hex characters) | Custom or `.env.example` default |
| `NEXDROP_SECURITY_OTP_KEY` | 256-bit AES-GCM master key | `hex:<64_hex_chars>` |

---

## 6. Startup Instructions

### Step 1: Start MySQL Database
Launch the MySQL 8.4 container via Docker Compose:

```bash
docker compose up -d
```
*The container listens on `127.0.0.1:3307` and automatically creates `nexdrop_db` with dedicated user `nexdrop_app`.*

### Step 2: Start Spring Boot Backend
You can launch the backend using the provided startup script:

```bash
./scripts/start-backend.sh
```

Or directly via Maven:

```bash
mvn spring-boot:run
```

*The backend starts on `http://localhost:8080`. Flyway executes migrations V1 through V5, and demo seed data is initialized automatically under the active `demo` profile.*

- **Health Endpoint**: `http://localhost:8080/api/v1/health`
- **Swagger UI**: `http://localhost:8080/swagger-ui.html`
- **OpenAPI Docs**: `http://localhost:8080/v3/api-docs`

### Step 3: Start Frontend Dev Proxy
In another terminal, start the multi-threaded dev proxy server:

```bash
python3 scripts/dev_proxy_server.py
```
*The dev server serves the static frontend and proxies all `/api/v1` and SSE `/api/v1/notifications/stream` requests seamlessly to `http://localhost:8080`.*

- **Application Web Portal**: `http://localhost:5555/nexdrop/index.html`

---

## 7. Demo Accounts & Credentials (Demo-Only)

> [!WARNING]
> **DEVELOPMENT & DEMO USE ONLY**: The following disposable seed accounts are provisioned exclusively when the `demo` profile is active. They must **never** be used in production environments.

All demo accounts belong to **Society ID 1 (Prestige Oasis)**:

| Role | Name | Phone Number | Password | Context |
|:---|:---|:---|:---|:---|
| **Resident** | Vikram Sen | `+919200000002` | `ResidentPass123!` | Tower B, Flat 304 |
| **Reception Staff** | Staff Desk (Anita Sharma) | `+919100000001` | `StaffPass123!` | Ground Floor Lobby Desk |
| **Delivery Runner** | Ramesh Kumar | `+919300000003` | `RunnerPass123!` | Community Doorstep Runner |
| **Society Admin** | Priya Nair | `+919400000004` | `AdminPass123!` | Society Facility Manager |

*Note: The sign-in page (`login.html`) provides quick role buttons to auto-fill these demo credentials with a single click.*

---

## 8. Core Workflows Walkthrough

### Workflow A: Resident Parcel Pre-Registration & Delivery OTP Authorization
1. **Pre-Register with OTP**: Log in as **Resident** (`+919200000002`). Navigate to **Pre-Register Parcel** (`resident/pre-register.html`). Enter courier (e.g. Amazon), tracking number, and toggle **OTP Required: Yes**. Enter delivery OTP (e.g. `849201`). OTP is encrypted at rest using AES-256-GCM.
2. **Initial One-Time Reveal at Front Desk**: Log in as **Reception** (`+919100000001`). In **Parcels Directory** (`reception/parcels.html`), find the expected parcel. Click `👁 Reveal OTP (One-Time)`. Reception immediately views the OTP in a temporary modal without prior approval. The initial reveal entitlement is atomically consumed in the database.
3. **Resident Notification**: Vikram Sen receives an automated alert: *"Reception staff Anita Sharma viewed your delivery OTP at [timestamp]."*
4. **Subsequent Access Control**: Reception's button changes to `✓ OTP Already Viewed` with a `Request Access Again` button. Clicking it places a request in `REQUESTED` status.
5. **Resident Approval**: The resident's portal displays an approval banner: *"Reception requested OTP access for parcel [tracking number]"*. Resident clicks **Approve** (granting a single-use 15-minute window).
6. **Repeat Reveal**: Reception can now reveal the OTP a second time using the approved grant; the grant is atomically consumed.

### Workflow B: Special Handling Requests
1. **Submit Request**: Resident navigates to **Special Requests** (`resident/requests.html`) and submits a handling request (e.g., Cold Storage for perishable medicine).
2. **Reception Inbox**: Reception views the request in real time via SSE on `reception/requests.html`.
3. **Status Progression**: Reception accepts and completes the request (`SUBMITTED` &rarr; `ACCEPTED` &rarr; `IN_PROGRESS` &rarr; `COMPLETED`). Resident is alerted at each transition.

### Workflow C: Scheduled Doorstep Delivery & Handover OTP
1. **Schedule Delivery**: Resident selects an arrived parcel and books an available evening delivery slot (e.g., 18:00–20:00). A 6-digit Handover OTP is generated for doorstep verification.
2. **Assign Runner**: Reception assigns runner **Ramesh Kumar** on `reception/delivery-management.html`.
3. **Doorstep Handover**: Runner opens `delivery/dashboard.html`, arrives at Flat 304, asks the resident for their Handover OTP, enters it, and clicks **Verify OTP & Complete Delivery**. BCrypt validates the PIN; the parcel transitions to `DELIVERED_TO_DOORSTEP`.

---

## 9. Running Tests

### 9.1 Fast In-Memory Test Suite (H2)
Executes all unit, slice, and integration tests across security, controllers, domain services, SSE, and rate limiting:

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21 mvn test
```
*Current Suite: 286 passing tests, 0 failures, 0 errors.*

### 9.2 Dedicated Live MySQL 8.4 Integration Suite
Executes the live MySQL tests against the running container, validating Flyway V1–V5 migrations on clean schemas, composite foreign key constraints, and InnoDB multi-tenant isolation:

```bash
JAVA_HOME=/opt/homebrew/opt/openjdk@21 SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:3307/nexdrop_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC" mvn test -Dtest=MySqlParcelIntegrationVerificationTest,MySqlParcelManagementIntegrationVerificationTest,FlywayCleanMigrationVerificationTest
```
*Current Suite: 8 passing tests, 0 failures, 0 errors.*

---

## 10. Security Design Highlights

- **Zero Plaintext OTP Exposure**: Plaintext OTP is never stored in tables, never serialized into standard parcel DTOs, and never included in audit logs or notification messages.
- **Atomic Concurrency Protection**: Database-level conditional updates (`WHERE initial_reveal_consumed = false`) guarantee that concurrent requests cannot double-reveal OTPs.
- **Transaction Rollback on Decryption Failure**: Service methods are wrapped in `@Transactional`. If cryptographic decryption fails, the database update is rolled back, preventing premature consumption of entitlements.
- **Strict Staff Pinning**: Approved repeat OTP grants are strictly non-transferable; other receptionists cannot reveal another staff member's grant.
- **Composite Society Multi-Tenancy**: All domain tables enforce composite foreign keys referencing `(id, society_id)`, preventing cross-society data leakage at the database engine level.
