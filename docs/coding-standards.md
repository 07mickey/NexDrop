# Coding Standards

This document establishes the code layout, architectural conventions, and engineering standards for Java development across NexDrop.

---

## 1. Java Package Structure

All Java source code will reside within the root package `com.nexdrop`. The project follows a domain-driven, layered package organisation:

```
com.nexdrop
├── NexDropApplication.java          # Application entrypoint
├── config/                          # Spring Boot @Configuration, security beans, storage beans
├── controller/                      # REST API endpoints (@RestController)
│   ├── dto/                         # Request and Response record DTOs
│   │   ├── request/
│   │   └── response/
├── service/                         # Domain business logic interfaces & implementations
├── repository/                      # Spring Data JPA / JDBC repositories
├── model/                           # Domain entities / database models
├── storage/                         # Storage abstraction & provider implementations (Local, S3)
├── exception/                       # Custom exception hierarchy & global error handlers
└── util/                            # Pure helper utilities, constants, validators
```

---

## 2. Class Naming Conventions

All Java classes follow standard `PascalCase` and use standard functional suffixes to clearly convey their responsibility:

| Role | Pattern | Example |
| :--- | :--- | :--- |
| Entity | Singular noun representing domain object | `Drop`, `DropFile` |
| Repository | Entity name + `Repository` suffix | `DropRepository`, `DropFileRepository` |
| Service Interface | Entity or capability + `Service` suffix | `DropService`, `StorageService` |
| Service Implementation | Service name + `Impl` suffix (or self-contained if no interface) | `DropServiceImpl`, `LocalStorageService` |
| Controller | Domain feature + `Controller` suffix | `DropController`, `HealthController` |
| Request DTO | Action / Entity + `Request` suffix | `CreateDropRequest`, `UnlockDropRequest` |
| Response DTO | Entity or data bundle + `Response` suffix | `DropDetailResponse`, `FileDownloadResponse` |
| Exception | Descriptive error + `Exception` suffix | `DropExpiredException`, `StorageException` |
| Configuration | Topic + `Config` or `Properties` suffix | `StorageProperties`, `SecurityConfig` |

---

## 3. Method Naming Conventions

All methods follow standard `camelCase`. Method names must begin with an expressive verb indicating the operation:

- **Query / Fetch**:
  - `findById(UUID id)` — Returns `Optional<T>` or specific entity.
  - `findAllExpiredBefore(Instant timestamp)` — Returns collection.
  - `existsByToken(String token)` — Returns boolean.
- **Commands / Mutations**:
  - `createDrop(CreateDropCommand cmd)`
  - `revokeDrop(UUID id, String managementKey)`
  - `incrementDownloadCount(UUID dropId)`
- **Validation / Checks**:
  - `validateExpiryWindow(Duration duration)`
  - `isExpired(Drop drop)`
  - `matchesPasscode(String rawPasscode, String hashedPasscode)`

---

## 4. DTO Conventions

1. **Use Java Records**: All DTOs (Data Transfer Objects) for request payloads and response bodies should be declared as immutable Java `record` types where feasible.
2. **Strict Validation**: Request DTOs must use Jakarta Bean Validation annotations (`@NotNull`, `@Size`, `@Min`, `@Max`, `@NotBlank`):
   ```java
   public record CreateDropRequest(
       @Size(max = 120, message = "Title must not exceed 120 characters")
       String title,

       @Min(value = 10, message = "TTL must be at least 10 minutes")
       @Max(value = 10080, message = "TTL cannot exceed 7 days")
       Integer ttlMinutes,

       @Min(value = 1, message = "Max downloads must be at least 1")
       Integer maxDownloads,

       String passcode
   ) {}
   ```
3. **No Direct Entity Exposure**: Entities (`model/*`) must never be returned directly by controller endpoints. Always map entities to dedicated Response records to prevent accidental internal data exposure.

---

## 5. Exception Handling Rules

1. **Custom Business Exception Hierarchy**:
   All business and domain exceptions must inherit from a common runtime base exception `NexDropException`:
   ```
   NexDropException (RuntimeException)
   ├── ResourceNotFoundException
   │   ├── DropNotFoundException
   │   └── FileNotFoundException
   ├── DropAccessDeniedException
   │   ├── DropExpiredException
   │   ├── DownloadLimitExceededException
   │   └── InvalidPasscodeException
   ├── StorageException
   │   ├── StorageCapacityExceededException
   │   └── StorageReadWriteException
   └── ValidationException
   ```
2. **Centralized Error Handling**:
   Use a global `@RestControllerAdvice` to intercept exceptions and map them to standard RFC 7807 `ProblemDetails` or consistent JSON error structures.
3. **No Swallowing Exceptions**: Never catch an exception and discard it silently. Always rethrow as a domain exception or log the full stack trace with appropriate severity.
4. **Log Sanitization**: Never log raw passcodes, authorization tokens, or customer proprietary payload bytes.

---

## 6. Code Organisation & Clean Code Rules

- **Lombok Usage**: If Lombok is used, limit to `@Getter`, `@Setter`, and `@RequiredArgsConstructor`. Avoid `@Data` or `@AllArgsConstructor` on persistent JPA entities to prevent unintentional `equals`/`hashCode` issues.
- **Constructor Injection**: Always use constructor injection for Spring beans; avoid field-level `@Autowired`.
- **Stateless Services**: All `@Service` classes must be stateless and thread-safe.
- **Fail Fast**: Validate inputs and invariants at the earliest opportunity in the call chain.
- **Streams & Large Files**: File handling must always use streaming (`InputStream`, `OutputStream`, `ResourceRegion`) to avoid buffering complete files into memory.

