# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Complete documentation audit and review with stakeholders to approve corrected NexDrop specifications.
- [ ] Confirm MySQL schema baseline and migration strategy (Flyway).
- [ ] Confirm local parcel photograph storage directory structure.

---

## NEXT
- [ ] Initialize Maven project (`pom.xml`) with Spring Boot 3.3+, Spring Web, Spring Data JPA, Spring Security, MySQL Connector, and OpenAPI.
- [ ] Configure `application.yml` for local development with MySQL connection profile.
- [ ] Scaffold package layout according to [coding-standards.md](coding-standards.md).
- [ ] Implement JPA entities (`Parcel`, `ApartmentUnit`, `User`, `ParcelIntake`, `CourierOtpDelegation`, `DeliverySlot`, `ParcelDelivery`).
- [ ] Implement AES-256-GCM Courier OTP encryption service and one-time access verification logic.
- [ ] Implement atomic delivery slot reservation service to prevent overbooking race conditions.
- [ ] Implement REST controllers for parcel pre-registration, reception intake, and slot scheduling.
- [ ] Develop Postman test collection verifying core parcel intake and doorstep delivery workflows.

---

## BLOCKED
*(No tasks currently blocked. Awaiting stakeholder review and approval of corrected documentation.)*

---

## COMPLETED
- [x] Initial repository setup and Git configuration (Verified: Git initialized, .gitignore configured for Java/Maven/IDE).
- [x] Documentation audit and domain correction (Verified: all 18 documents audited and rewritten to accurately reflect NexDrop apartment parcel management; all unrelated file-sharing references removed).
