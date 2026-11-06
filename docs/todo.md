# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Review Final Phase 2 Database Architecture & Corrections with stakeholders (17 tables, SHA-256 hashed idempotent recovery, active parcel ID resolution, apartment-visit capacity, unified handover OTP, resident-reported direct delivery, multi-society identity scoping, composite FK tenant isolation).
- [ ] Approve Flyway migration strategy recommendation (ADR-010 `[RECOMMENDED FOR ACCEPTANCE]`).
- [ ] Align on remaining open business questions marked `[TBD]` (self-pickup slot scheduling requirements, photo retention window).

---

## NEXT
- [ ] Phase 2 Implementation (Upon Stakeholder Approval): Add Flyway dependency to `pom.xml` and create `V1__initial_schema.sql` migration.
- [ ] Phase 2 Implementation: Implement JPA domain entities for all 17 tables (`Society`, `Building`, `ApartmentUnit`, `User`, `Parcel`, `CourierOtpDelegation`, `OtpAccessLog`, `ParcelIntake`, `ParcelPhoto`, `DeliverySlot`, `DeliveryBooking`, `BookingParcel`, `DeliveryAssignment`, `HandoverOtp`, `DeliveryAttempt`, `Notification`, `ParcelHistory`).
- [ ] Phase 2 Implementation: Connect to live MySQL 8.0+ instance, execute Flyway migrations, and verify composite foreign key constraints, unique single-active delegation index, SHA-256 hashed idempotent OTP retrieval, and atomic slot capacity reservation queries.
- [ ] Phase 3: Authentication and authorization (Resident, Reception, Runner, Admin roles, Bearer JWT vs Secure Sessions evaluation).

---

## BLOCKED
*(No tasks currently blocked. Awaiting final Phase 2 Database Architecture review and stakeholder approval.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
- [x] Correct technology decisions baseline (Verified: Java 21, Spring Boot 4.1.2, Maven with mvnw, MySQL with mysql-connector-j, Spring Data JPA/Hibernate, Spring Security, JUnit 5/Mockito, Postman, OpenAPI recorded as ACCEPTED in decisions.md, architecture.md, setup.md, coding-standards.md).
- [x] Install OpenJDK 21 LTS via Homebrew (Verified: openjdk@21 version 21.0.13.0.3 verified at /opt/homebrew/opt/openjdk@21).
- [x] Scaffold Maven project skeleton (Verified: pom.xml with Spring Boot 4.1.2, mvnw, mvnw.cmd, .mvn/wrapper, application.yml, NexDropApplication.java, package layout, clean compile).
- [x] Phase 1: Backend Foundation (Verified: Centralized exception handling, SecurityConfig baseline, HealthController /api/v1/health, and 4 automated tests passing with BUILD SUCCESS).
- [x] Phase 1 Final Quality Review (Verified: Upgraded springdoc to 3.2.0, switched to webmvc starter, removed unused Lombok, added explicit AuthenticationEntryPoint returning 401, added OpenAPI tests, all 6 tests pass with ./mvnw verify).
- [x] Phase 2: Database Architecture Specification & Final Corrections (Verified: comprehensive documentation update covering 17 tables, single-active delegation invariant, SHA-256 hashed idempotent recovery, apartment-visit capacity, unified handover OTP, resident-reported direct delivery, multi-society identity scoping, composite FK tenant isolation, and Flyway migration recommendation).
