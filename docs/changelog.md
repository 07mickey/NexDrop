# Changelog

All notable changes to the NexDrop project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Planned
- Phase 2: Database architecture, entity relationships, and schema migrations.
- Base entity models (`Parcel`, `ApartmentUnit`, `DeliverySlot`, `CourierOtpDelegation`).
- Implementation of AES-256 courier OTP delegation service.
- Implementation of physical intake workflow and photo asset storage.
- Implementation of delivery slot booking and runner manifest generation.

---

## [0.1.2-alpha] - 2026-11-06

### Changed
- **Spring Boot 4 WebMVC Starter**: Replaced `spring-boot-starter-web` with `spring-boot-starter-webmvc`.
- **Springdoc 3.2.0 Upgrade**: Upgraded `springdoc-openapi-starter-webmvc-ui` to `3.2.0` for Spring Boot 4.1.x compatibility.
- **Dependency Cleanliness**: Removed unused Lombok dependency in favor of native Java 21 Records and explicit constructors.
- **Provisional Security Baseline (ADR-009)**: Documented provisional API security baseline in `SecurityConfig.java` and `docs/decisions.md`.
- **HTTP 401 vs 403 Differentiation**: Implemented explicit `AuthenticationEntryPoint` returning HTTP 401 for unauthenticated requests accessing protected endpoints.

### Added
- **OpenAPI Integration Tests**: Added `OpenApiDocumentationTest.java` verifying `/v3/api-docs` JSON generation and absence of credential leakage.
- Verified all 6 automated tests pass with `./mvnw verify`.

---

## [0.1.1-alpha] - 2026-11-06

### Changed
- **Domain Alignment Audit**: Completed comprehensive audit and correction across all 18 documentation files to accurately reflect the true project domain: **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.
- **Tech Stack Harmonization**: Standardized on **Java 21**, **Spring Boot 4.1.2**, **MySQL 8.0+**, and **Apache Maven** (`pom.xml`, Maven Wrapper `mvnw`).
- Removed all unrelated file-sharing concepts (anonymous file links, 250 MB upload limits, file download counts, cloud object storage, malware scanning).
- Documented core parcel management rules:
  - Expected parcel registration with delivery restrictions (`STANDARD`, `OPEN_BOX`, `CUSTOMER_ONLY`).
  - AES-256 encrypted courier OTP delegation with one-time viewing, staff audit, and instant resident notification.
  - Invariant that courier OTP viewing is **never** proof of delivery.
  - Physical parcel intake confirmation with condition assessment and photo proof.
  - Resident delivery slot scheduling with atomic concurrency capacity protection.
  - Separate internal NexDrop Handover OTP for doorstep delivery verification.

---

## [0.1.0-alpha] - 2026-11-06

### Added
- Initial project documentation structure established in `docs/` and `README.md`.
