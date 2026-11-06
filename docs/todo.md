# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Review Phase 2 Database Architecture & Data Dictionary with stakeholders.
- [ ] Align on open business questions (multi-society MVP scope, multi-occupant unit policy, photo retention window).
- [ ] Approve Flyway migration strategy decision (ADR-010).

---

## NEXT
- [ ] Phase 2 Implementation: Add Flyway dependency and create `V1__initial_schema.sql` migration.
- [ ] Phase 2 Implementation: Implement JPA domain entities (`Society`, `Building`, `ApartmentUnit`, `User`, `Parcel`, `CourierOtpDelegation`, `OtpAccessLog`, `ParcelIntake`, `ParcelPhoto`, `DeliverySlot`, `DeliveryBooking`, `Notification`, `ParcelHistory`).
- [ ] Phase 2 Implementation: Connect to live MySQL 8.0+ instance, execute migrations, and verify foreign key constraints and atomic slot booking query.
- [ ] Phase 3: Authentication and authorization (Resident, Reception, Runner, Admin roles, JWT/Session).

---

## BLOCKED
*(No tasks currently blocked. Awaiting Phase 2 Database Architecture review and stakeholder approval.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
- [x] Correct technology decisions baseline (Verified: Java 21, Spring Boot 4.1.2, Maven with mvnw, MySQL with mysql-connector-j, Spring Data JPA/Hibernate, Spring Security, JUnit 5/Mockito, Postman, OpenAPI recorded as ACCEPTED in decisions.md, architecture.md, setup.md, coding-standards.md).
- [x] Install OpenJDK 21 LTS via Homebrew (Verified: openjdk@21 version 21.0.13.0.3 verified at /opt/homebrew/opt/openjdk@21).
- [x] Scaffold Maven project skeleton (Verified: pom.xml with Spring Boot 4.1.2, mvnw, mvnw.cmd, .mvn/wrapper, application.yml, NexDropApplication.java, package layout, clean compile).
- [x] Phase 1: Backend Foundation (Verified: Centralized exception handling, SecurityConfig baseline, HealthController /api/v1/health, and 4 automated tests passing with BUILD SUCCESS).
- [x] Phase 1 Final Quality Review (Verified: Upgraded springdoc to 3.2.0, switched to webmvc starter, removed unused Lombok, added explicit AuthenticationEntryPoint returning 401, added OpenAPI tests, all 6 tests pass with ./mvnw verify).
