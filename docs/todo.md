# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Phase 2: Database architecture — finalize entity relationships and constraints.
- [ ] Phase 2: Create schema migrations baseline for MySQL 8.0+.
- [ ] Phase 2: Configure JPA/Hibernate entities (`Parcel`, `ApartmentUnit`, `User`, `ParcelIntake`, `CourierOtpDelegation`, `DeliverySlot`, `ParcelDelivery`).
- [ ] Phase 2: Test database connectivity against live MySQL and verify transactions.

---

## NEXT
- [ ] Phase 3: Authentication and authorization (Resident, Reception, Runner, Admin roles, JWT/Session).
- [ ] Phase 4: Resident and apartment unit management APIs.
- [ ] Phase 5: Expected parcel registration workflows.
- [ ] Phase 6: Courier OTP encryption service and atomic one-time access verification.

---

## BLOCKED
*(No tasks currently blocked. Awaiting Phase 1 review before beginning Phase 2.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
- [x] Correct technology decisions baseline (Verified: Java 21, Spring Boot 4.1.2, Maven with mvnw, MySQL with mysql-connector-j, Spring Data JPA/Hibernate, Spring Security, JUnit 5/Mockito, Postman, OpenAPI recorded as ACCEPTED in decisions.md, architecture.md, setup.md, coding-standards.md).
- [x] Install OpenJDK 21 LTS via Homebrew (Verified: openjdk@21 version 21.0.13.0.3 verified at /opt/homebrew/opt/openjdk@21).
- [x] Scaffold Maven project skeleton (Verified: pom.xml with Spring Boot 4.1.2, mvnw, mvnw.cmd, .mvn/wrapper, application.yml, NexDropApplication.java, package layout, clean compile).
- [x] Phase 1: Backend Foundation (Verified: Centralized exception handling, SecurityConfig baseline, HealthController /api/v1/health, and 4 automated tests passing with BUILD SUCCESS).
