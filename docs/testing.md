# Testing Strategy

This document defines the testing approach, verification levels, and test coverage standards for the NexDrop project.

> [!IMPORTANT]
> **Current Status: No tests implemented yet (0% coverage).**  
> All test structures and tools described below represent the established testing plan and requirements for future implementation.

---

## 1. Testing Pyramid

```
        / \
       /   \        End-to-End Tests (Full system, HTTP / Storage integration)
      / ----\
     /       \      Integration Tests (Spring Context, Database, Mock Storage)
    / --------\
   /           \    Unit Tests (Domain rules, TTL logic, token entropy, validators)
  /-------------\
```

---

## 2. Test Types & Standards

### 2.1 Unit Tests
- **Framework**: JUnit 5, Mockito, AssertJ.
- **Target**: Pure business logic, token generators, filename sanitizers, TTL calculation, and validation logic.
- **Rules**:
  - Must execute quickly in-memory without starting the full Spring ApplicationContext.
  - No external network or disk IO.
  - Test naming follows `should<ExpectedBehavior>_when<Condition>()` (e.g., `shouldRejectUpload_whenFileExceedsMaximumSize()`).

### 2.2 Integration Tests
- **Framework**: `@SpringBootTest`, Spring MockMvc / WebTestClient, Testcontainers (PostgreSQL).
- **Target**: REST controller contract validation, database repository queries, transaction rollback behavior, and scheduled task triggering.
- **Rules**:
  - Use ephemeral test containers for database operations to ensure parity with production PostgreSQL.
  - Verify HTTP status codes, problem details JSON schema, and header handling.

### 2.3 Storage Tests
- **Target**: Verify `StorageProvider` implementations (`LocalStorageProvider`, `S3StorageProvider`).
- **Rules**:
  - Test streaming of files without memory exhaustion.
  - Test cleanup/deletion routines to confirm no orphaned files remain on disk or mock S3 buckets (e.g., LocalStack).

---

## 3. Verification Gates & DoD

Before marking any item as completed in [todo.md](todo.md):
1. All unit tests must pass (`./gradlew test` or `mvn test`).
2. Integration tests for changed endpoints must pass with database verification.
3. Edge cases must be explicitly tested:
   - Expired TTL (must return 410 Gone).
   - Exceeded download counts (must terminate immediately).
   - Invalid or missing passcodes (must reject with 401).
   - Tampered tokens or malicious filenames (must reject with 403 or 400).
4. Code coverage targets: minimum 80% line and branch coverage on domain service packages.

