# Architecture Decision Records (ADRs)

This document records the architectural and engineering decisions for NexDrop.

---

### ADR-001: Documentation-First Project Baseline
- **Decision**: Establish a comprehensive, permanent documentation structure prior to implementing application code or database schemas.
- **Reason**: To eliminate assumptions, prevent architectural drift, ensure cross-functional alignment, and maintain clear records of planned vs verified capabilities.
- **Alternatives considered**:
  - *Code-first prototyping*: Rapid initial prototype without formal documentation. Rejected due to high risk of undocumented design decisions and technical debt.
- **Consequences**: Requires upfront documentation authoring and ongoing discipline to update documentation in lockstep with code changes.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-002: Java 21 LTS, Spring Boot 3, and Gradle (Kotlin DSL)
- **Decision**: Select Java 21 (LTS) and Spring Boot 3.3+ as the backend runtime and framework, built using Gradle with Kotlin DSL (`build.gradle.kts`).
- **Reason**: Java 21 provides enterprise stability, long-term support, and modern language capabilities (Records, Pattern Matching, Virtual Threads for non-blocking I/O). Spring Boot offers a battle-tested ecosystem for REST APIs, transaction management, scheduled jobs, and security. Gradle (Kotlin DSL) provides type-safe, concise build scripts and fast incremental compilation.
- **Alternatives considered**:
  - *Maven*: Standard enterprise build tool, but more verbose XML configuration and slower incremental build caching.
  - *Node.js / Express or NestJS*: Fast prototyping, but weaker standard streaming abstractions for complex file validation and lower compile-time type safety for complex business logic.
  - *Go*: Fast execution and lightweight binaries, but smaller ecosystem for enterprise integrations and higher boilerplate for complex relational mappings.
- **Consequences**: Standard JVM memory footprint; developers must follow strict streaming practices to avoid buffering large files into the heap.
- **Date**: 2026-11-06
- **Status**: ACCEPTED

---

### ADR-003: Pluggable Storage Provider Abstraction
- **Decision**: Decouple business logic from physical binary storage via a `StorageProvider` interface, providing `LocalStorageProvider` for dev/test and `S3StorageProvider` for cloud deployment.
- **Reason**: Allows seamless local development without cloud credentials or internet connectivity, while enabling elastic, cost-effective object storage in production.
- **Alternatives considered**:
  - *Direct disk file IO*: Tightly couples application to local server filesystem, preventing horizontal scaling across multiple container instances.
  - *Direct AWS S3 SDK integration throughout services*: Prevents running tests and local development without localstack or AWS credentials.
- **Consequences**: Requires maintaining interface contracts and testing both local filesystem and object storage drivers.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-004: Relational Metadata Persistence with Versioned Migrations
- **Decision**: Use a relational database (PostgreSQL for production, H2 / Testcontainers for local testing) managed via automated migration scripts (Flyway).
- **Reason**: Drop metadata requires ACID guarantees (specifically atomic download counter updates to enforce download limits) and predictable indexing on expiration dates and access tokens.
- **Alternatives considered**:
  - *NoSQL / Document Store (MongoDB)*: Flexible schema, but weaker concurrency guarantees around atomic counter increments and cascade deletes.
  - *Key-Value / Redis only*: Excellent for TTL, but limits complex queries (e.g., storage audit queries, metadata filtering) and risks data loss without durable disk snapshots.
- **Consequences**: Requires disciplined schema management and migration script authoring.
- **Date**: 2026-11-06
- **Status**: PROPOSED

---

### ADR-005: Token-Based Link Security with Optional Passcode
- **Decision**: Secure drops using high-entropy random access tokens embedded in the link, supplemented by optional user-configured passcodes and sender management keys.
- **Reason**: Delivers minimal friction for both senders and recipients for MVP transfers without requiring recipient registration, while maintaining defense-in-depth against unauthorized access.
- **Alternatives considered**:
  - *Mandatory user accounts for both sender and recipient*: Adds substantial onboarding friction and limits quick file sharing adoption.
  - *Short guessable codes (e.g., 4-digit PINs)*: Highly vulnerable to brute-force enumeration attacks without heavy rate limiting.
- **Consequences**: Senders must securely share the link and passcode out-of-band with the recipient.
- **Date**: 2026-11-06
- **Status**: PROPOSED

