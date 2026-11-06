# Architecture

This document describes the high-level architecture, layer responsibilities, storage abstractions, and proposed technology stack for NexDrop.

---

## 1. System Overview

NexDrop follows a modular, layered architecture built on modern Java. It separates concerns between HTTP request coordination, business logic and policy enforcement, database persistence, and binary storage.

```mermaid
graph TD
    Client["Client (Browser / API Consumer)"] -->|HTTPS / REST| WebLayer["Web / API Layer (@RestController)"]
    WebLayer -->|DTOs / Commands| ServiceLayer["Service Layer (Domain Logic & Policies)"]
    ServiceLayer -->|Entities| RepoLayer["Persistence Layer (Spring Data / JDBC)"]
    ServiceLayer -->|Binary Streams| StorageAbstraction["Storage Service Interface"]
    
    RepoLayer --> Database[(PostgreSQL / H2 Database)]
    StorageAbstraction --> LocalFS["Local File System (Dev)"]
    StorageAbstraction --> S3Store["S3 / MinIO Object Storage (Prod)"]
    
    Scheduler["Cleanup Scheduler (@Scheduled)"] -->|Periodic Scan| ServiceLayer
```

---

## 2. Layer Responsibilities

### Web / Controller Layer (`com.nexdrop.controller`)
- Exposes RESTful HTTP endpoints.
- Validates request structure, sizes, and field constraints.
- Maps domain results to standard HTTP response codes and DTOs.
- Translates exceptions to standardized JSON error responses via `@RestControllerAdvice`.

### Domain / Service Layer (`com.nexdrop.service`)
- Enforces business rules: TTL calculations, download counter increments, passcode verification, and drop revocation.
- Coordinates multi-step operations (e.g., streaming upload bytes to storage and recording drop metadata in the database).
- Houses scheduled routines for discovering expired drops and triggering cleanup.

### Persistence Layer (`com.nexdrop.repository`)
- Manages relational metadata (drop lifecycle, file references, access statistics).
- Optimized queries for indexing on access tokens, status, and expiration timestamps.

### Storage Abstraction Layer (`com.nexdrop.storage`)
- Defines a uniform interface `StorageProvider`:
  ```java
  public interface StorageProvider {
      String store(String storageKey, InputStream stream, long sizeBytes);
      InputStream retrieve(String storageKey);
      void delete(String storageKey);
      boolean exists(String storageKey);
  }
  ```
- Decouples file IO mechanics from business logic. Local file system storage is used for local development and integration tests; S3-compatible cloud storage (AWS S3, MinIO) is used for scalable deployments.

---

## 3. Proposed Technology Stack

> [!NOTE]
> All technology selections below are currently **`[PROPOSED]`** pending confirmation in [decisions.md](decisions.md).

| Component | Proposed Technology | Rationale / Consideration |
| :--- | :--- | :--- |
| **Language Runtime** | Java 21 (LTS) | Modern language features (Records, Pattern Matching, Virtual Threads) and long-term stability. |
| **Framework** | Spring Boot 3.3.x+ | Mature ecosystem for enterprise REST APIs, scheduling, and validation. |
| **Database (Dev/Test)** | H2 In-Memory / PostgreSQL Testcontainers | Fast iteration during development; high-fidelity integration testing. |
| **Database (Production)**| PostgreSQL 16+ | ACID compliance, strong indexing, row-level locking for download counters, JSON support. |
| **Migration Tool** | Flyway or Liquibase `[TBD]` | Version-controlled, reproducible schema migrations across environments. |
| **Storage Driver** | Local Disk (Dev) / AWS S3 SDK (Prod) | Configurable via Spring profile properties without application changes. |
| **Build Tool** | Gradle (Kotlin DSL) or Maven `[TBD]` | Standard dependency management and automated build lifecycle. |

---

## 4. Key Architectural Design Choices

1. **Streaming Binary I/O**: File payloads are streamed directly between client requests and storage endpoints. Server JVM heap memory only holds small chunk buffers (e.g., 8–64 KB), preventing OutOfMemory errors when handling concurrent file drops.
2. **Decoupled Binary Storage and Metadata**: The relational database stores only metadata (identifiers, file names, hash checksums, timestamps, size in bytes). Raw binaries are stored exclusively in the target storage backend referenced by an opaque `storageKey`.
3. **Graceful Degradation and Invalidation**: Expiration logic is evaluated both actively (on read request) and passively (via scheduled cleanup). If a recipient requests a link 1 second after expiration before the cleanup job runs, the API immediately rejects the request based on the metadata `expires_at` column.

