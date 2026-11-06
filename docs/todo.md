# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Confirm MySQL schema baseline and migration strategy (Flyway).
- [ ] Implement JPA domain entities (`Parcel`, `ApartmentUnit`, `User`, `ParcelIntake`, `CourierOtpDelegation`, `DeliverySlot`, `ParcelDelivery`).
- [ ] Implement AES-256-GCM Courier OTP encryption service and one-time access verification logic.

---

## NEXT
- [ ] Configure `application.yml` for local development with MySQL connection profile.
- [ ] Implement atomic delivery slot reservation service to prevent overbooking race conditions.
- [ ] Implement REST controllers for parcel pre-registration, reception intake, and slot scheduling.
- [ ] Develop Postman test collection verifying core parcel intake and doorstep delivery workflows.

---

## BLOCKED
*(No tasks currently blocked.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
- [x] Correct technology decisions baseline (Verified: Java 21, Spring Boot 4.1.2, Maven with mvnw, MySQL with mysql-connector-j, Spring Data JPA/Hibernate, Spring Security, JUnit 5/Mockito, Postman, OpenAPI recorded as ACCEPTED in decisions.md, architecture.md, setup.md, coding-standards.md).
- [x] Install OpenJDK 21 LTS via Homebrew (Verified: openjdk@21 version 21.0.13.0.3 verified at /opt/homebrew/opt/openjdk@21).
- [x] Scaffold Maven project skeleton (Verified: pom.xml with Spring Boot 4.1.2, mvnw, mvnw.cmd, .mvn/wrapper, application.yml, NexDropApplication.java, package layout, clean compile and passing context bootstrap test).
