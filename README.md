# NexDrop

**NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System.**

NexDrop eliminates package-related anxiety and daytime work interruptions for residential apartment communities. It seamlessly coordinates expected online deliveries, authorized reception acceptance, parcel verification, resident alerts, and scheduled evening doorstep delivery.

> [!IMPORTANT]
> **Project State:** Project Planning / Documentation Baseline.  
> No application code, backend services, or frontend clients have been implemented yet. All technical specifications and architectural choices are documented here as approved standards or proposed designs pending stakeholder review.

---

## 1. Core Problems Solved

1. **Undisturbed Focus for Residents**: Residents working from home are no longer disturbed by unscheduled courier calls, doorbell chimes, or security gate intercom interruptions during work hours.
2. **Parcel Security & Peace of Mind**: Residents no longer worry about stolen packages, lost deliveries, or rain damage. Reception verifies, documents, and stores packages securely until the resident is ready for delivery.

---

## 2. Approved Technology Stack

- **Language Runtime**: Java 21 (LTS)
- **Framework**: Spring Boot 4.1.2 (Spring Web, Spring Data JPA / Hibernate, Spring Security)
- **Database**: MySQL 8.0+
- **Build & Dependency Tool**: Apache Maven (`pom.xml`, Maven Wrapper `mvnw`)
- **Testing**: JUnit 5, Mockito
- **API Documentation & Testing**: OpenAPI 3.0 / Swagger (Springdoc), Postman collections
- **Frontend**: Designed using Stitch (post-MVP / separate phase; no frontend files currently)

---

## 3. Documentation Navigation

This repository adheres to a strict documentation-first engineering standard. All contributors must consult and update these documents as the project evolves:

| Document | Responsibility & Purpose |
| :--- | :--- |
| [**Project Context**](docs/project-context.md) | Vision, problem statement, resident/staff personas, and scope boundaries. |
| [**Requirements**](docs/requirements.md) | Functional and non-functional requirements, distinguishing planned vs verified capabilities. |
| [**Workflows**](docs/workflows.md) | End-to-end lifecycle: parcel registration, reception intake, OTP delegation, slot booking, and handover. |
| [**Glossary**](docs/glossary.md) | Standard domain terminology, definitions, concrete examples, and significance. |
| [**Coding Standards**](docs/coding-standards.md) | Java package structure, naming conventions, DTO patterns, exception handling, and Maven layout. |
| [**Architecture**](docs/architecture.md) | System layers, Spring Boot components, security architecture, and integration boundaries. |
| [**Database Design**](docs/database-design.md) | Relational schema (MySQL), entities, relationships, constraints, and audit tables. |
| [**API Contract**](docs/api-contract.md) | RESTful API specifications, request/response DTOs, HTTP status codes, and OpenAPI standards. |
| [**Security**](docs/security.md) | Courier OTP encryption, one-time viewing rules, audit logging, role-based access, and handover security. |
| [**Testing**](docs/testing.md) | Quality assurance strategy, unit testing, MockMvc integration testing, and verification gates. |
| [**Limitations**](docs/limitations.md) | Technical limitations, external dependencies, unverified assumptions, MVP exclusions, and risks. |
| [**Lessons**](docs/lessons.md) | Engineering post-mortem and knowledge log capturing lessons, context, and rules introduced. |
| [**Todo**](docs/todo.md) | Execution task tracking across `NOW`, `NEXT`, `BLOCKED`, and `COMPLETED`. |
| [**Decisions (ADRs)**](docs/decisions.md) | Architecture Decision Records capturing approved decisions and proposed designs. |
| [**Changelog**](docs/changelog.md) | Chronological log of notable additions, modifications, and corrections. |
| [**Setup**](docs/setup.md) | Prerequisites (JDK 21, Maven, MySQL), local workstation setup, and configuration guidelines. |
| [**Team Workflow**](docs/team-workflow.md) | Git branching, commit conventions, code reviews, and the Definition of Done. |

---

## 4. Key NexDrop Rules

- **Courier OTP Viewing is NOT Proof of Delivery**: Viewing or providing a courier OTP only assists authorized couriers. Proof of delivery requires physical parcel arrival, condition verification, and reception staff confirmation.
- **Strict Courier OTP Delegation**: Courier OTPs are stored with AES-256 encryption, accessible only once per authorization, logged with staff ID and timestamp, and trigger an immediate notification to the resident.
- **Delivery Restrictions**: Open-box and customer-only deliveries cannot be accepted by reception; residents must attend to them directly.
- **Dedicated Handover OTP**: Doorstep delivery completion requires a separate, dedicated NexDrop handover OTP provided by the resident to the apartment delivery runner.
