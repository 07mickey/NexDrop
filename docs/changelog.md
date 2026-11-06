# Changelog

All notable changes to the NexDrop project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Planned
- Maven project initialization (`pom.xml`, Maven Wrapper `mvnw`) with Spring Boot 4.1.2, Java 21 compiler release, and MySQL Connector (`mysql-connector-j`).
- Schema migration scripts (Flyway) for MySQL tables.
- Base entity models (`Parcel`, `ApartmentUnit`, `DeliverySlot`, `CourierOtpDelegation`).
- Implementation of AES-256 courier OTP delegation service.
- Implementation of physical intake workflow and photo asset storage.
- Implementation of delivery slot booking and runner manifest generation.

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
