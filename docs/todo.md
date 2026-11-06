# Todo & Task Tracking

This document tracks immediate and upcoming engineering tasks for the NexDrop project.

> [!IMPORTANT]
> **Verification Rule:** Tasks may **only** be moved to `COMPLETED` after they have been implemented and verified with automated tests or documented manual validation. Never mark unverified work as complete.

---

## NOW
- [ ] Scaffold base Java 21 / Spring Boot 3 project skeleton with Gradle (Kotlin DSL) according to [coding-standards.md](coding-standards.md).
- [ ] Finalize MVP file upload size ceiling (250 MB proposed) and default TTL parameters (24h proposed).

---

## NEXT
- [ ] Set up automated CI workflow for compiling code and running unit tests.
- [ ] Implement `StorageProvider` interface with initial `LocalStorageProvider` implementation.
- [ ] Implement database migration setup (Flyway) for `drops` and `drop_files` tables.
- [ ] Implement `DropController` endpoints for drop creation and metadata inspection.

---

## BLOCKED
*(No tasks currently blocked.)*

---

## COMPLETED
- [x] Establish comprehensive documentation system and repository structure (Verified: all 18 standard documentation files created, linked, and reviewed for structural compliance).
- [x] Review documentation baseline with stakeholders and confirm initial architectural proposals (Verified: ADR-001 and ADR-002 formally accepted).
- [x] Align on build system selection: Gradle (Kotlin DSL) with Java 21 LTS and Spring Boot 3.3+ (Verified: recorded in decisions.md and setup.md).
- [x] Initialize Git repository and configure root `.gitignore` (Verified: git repo initialized, .gitignore configured, initial baseline committed).

