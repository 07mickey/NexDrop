# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Review Final Database Design Approval Corrections with stakeholders (User identity MVP simplification, self-pickup booking model, composite booking/parcel and assignment constraints, booking-creation idempotency, handover OTP history, Flyway accepted).
- [ ] Align on remaining open business questions marked `[TBD]` (self-pickup slot scheduling policy, photo retention window).

---

## NEXT
- [ ] Phase 2 Implementation (Upon Stakeholder Approval): Add Flyway dependencies (`flyway-core`, `flyway-mysql`) to `pom.xml`.
- [ ] Phase 2 Implementation: Create `src/main/resources/db/migration/V1__initial_schema.sql` implementing the 17 tables, composite foreign keys, unique active parcel and active handover constraints, and indexes.
- [ ] Phase 2 Implementation: Implement JPA domain entities for all 17 tables (`Society`, `Building`, `ApartmentUnit`, `User`, `Parcel`, `CourierOtpDelegation`, `OtpAccessLog`, `ParcelIntake`, `ParcelPhoto`, `DeliverySlot`, `DeliveryBooking`, `BookingParcel`, `DeliveryAssignment`, `HandoverOtp`, `DeliveryAttempt`, `Notification`, `ParcelHistory`).
- [ ] Phase 2 Implementation: Connect to live MySQL 8.0+ instance, execute Flyway migrations, and verify composite foreign key constraints, unique single-active delegation index, SHA-256 hashed idempotent OTP retrieval, booking idempotency, and atomic slot capacity reservation queries.
- [ ] Phase 3: Authentication and authorization (Resident, Reception, Runner, Admin roles, Bearer JWT vs Secure Sessions evaluation).

---

## BLOCKED
*(No tasks currently blocked. Awaiting final database design approval review.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
- [x] Correct technology decisions baseline (Verified: Java 21, Spring Boot 4.1.2, Maven with mvnw, MySQL with mysql-connector-j, Spring Data JPA/Hibernate, Spring Security, JUnit 5/Mockito, Postman, OpenAPI recorded as ACCEPTED in decisions.md, architecture.md, setup.md, coding-standards.md).
- [x] Install OpenJDK 21 LTS via Homebrew (Verified: openjdk@21 version 21.0.13.0.3 verified at /opt/homebrew/opt/openjdk@21).
- [x] Scaffold Maven project skeleton (Verified: pom.xml with Spring Boot 4.1.2, mvnw, mvnw.cmd, .mvn/wrapper, application.yml, NexDropApplication.java, package layout, clean compile).
- [x] Phase 1: Backend Foundation (Verified: Centralized exception handling, SecurityConfig baseline, HealthController /api/v1/health, and 4 automated tests passing with BUILD SUCCESS).
- [x] Phase 1 Final Quality Review (Verified: Upgraded springdoc to 3.2.0, switched to webmvc starter, removed unused Lombok, added explicit AuthenticationEntryPoint returning 401, added OpenAPI tests, all 6 tests pass with ./mvnw verify).
- [x] Phase 2: Database Architecture Specification & Corrections (Verified: comprehensive documentation update covering 17 tables, single-active delegation invariant, SHA-256 hashed idempotent recovery, apartment-visit capacity, unified handover OTP, resident-reported direct delivery, multi-society identity scoping, composite FK tenant isolation, and Flyway migration recommendation).
- [x] Phase 2: Final Database Design Approval Corrections (Verified: MVP user identity simplification, distinct booking types DOORSTEP vs SELF_PICKUP with slot independence, composite booking/parcel unit constraints, booking-creation idempotency, handover OTP history with single-active unique constraint, and Flyway recorded as ACCEPTED).
