# Coding Standards

This document establishes the code layout, architectural conventions, and engineering standards for Java development across NexDrop.

---

## 1. Java Package Structure

All Java source code resides within the root package `com.nexdrop`. The project follows a modular, domain-driven package organization built on Spring Boot 4.1.2:

```
com.nexdrop
├── NexDropApplication.java          # Application entrypoint
├── config/                          # Spring Boot @Configuration, security, OpenAPI beans
├── security/                        # Spring Security filters, JWT/session handlers, encryption utils
├── domain/                          # Core business domains
│   ├── parcel/                      # Parcel registration, status lifecycle, condition
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── model/                   # JPA entities (Parcel, ParcelCondition, etc.)
│   │   ├── repository/
│   │   └── service/
│   ├── delegation/                  # Courier OTP encryption, one-time viewing & audit
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── model/
│   │   ├── repository/
│   │   └── service/
│   ├── delivery/                    # Delivery slots, runner manifests, handover OTP
│   │   ├── controller/
│   │   ├── dto/
│   │   ├── model/                   # DeliverySlot, DeliveryRun, HandoverRecord
│   │   ├── repository/
│   │   └── service/
│   └── user/                        # Residents, reception staff, runners, apartment units
├── exception/                       # Custom domain exception hierarchy & global error handler
└── common/                          # Cross-cutting utilities, constants, base entities
```

---

## 2. Class Naming Conventions

All Java classes follow standard `PascalCase` and use functional suffixes that clearly convey their responsibility:

| Role | Pattern | Example |
| :--- | :--- | :--- |
| JPA Entity | Singular noun representing domain object | `Parcel`, `DeliverySlot`, `CourierOtpRecord` |
| Repository | Entity name + `Repository` suffix | `ParcelRepository`, `DeliverySlotRepository` |
| Service Interface | Domain capability + `Service` suffix | `ParcelIntakeService`, `OtpDelegationService` |
| Service Implementation | Service name + `Impl` suffix | `ParcelIntakeServiceImpl`, `OtpDelegationServiceImpl` |
| REST Controller | Domain feature + `Controller` suffix | `ParcelController`, `DeliverySlotController` |
| Request DTO | Action + `Request` suffix | `RegisterExpectedParcelRequest`, `ScheduleSlotRequest` |
| Response DTO | Entity / Data + `Response` suffix | `ParcelDetailResponse`, `DeliverySlotResponse` |
| Custom Exception | Descriptive error + `Exception` suffix | `SlotCapacityExceededException`, `OtpAlreadyAccessedException` |
| Configuration | Topic + `Config` or `Properties` suffix | `SecurityConfig`, `StorageConfig` |

---

## 3. Method Naming Conventions

All methods follow standard `camelCase`. Method names must begin with an expressive verb indicating the operation:

- **Queries / Lookups**:
  - `findById(Long id)` — Returns `Optional<T>`.
  - `findAvailableSlotsByDate(LocalDate date)` — Returns list of active slots.
  - `existsByTrackingNumber(String trackingNumber)` — Returns boolean.
- **Commands / State Transitions**:
  - `registerExpectedParcel(RegisterExpectedParcelCommand cmd)`
  - `confirmIntake(Long parcelId, IntakeDetails details)`
  - `delegateCourierOtp(Long parcelId, String rawOtp)`
  - `accessCourierOtp(Long parcelId, Long staffId)`
  - `verifyHandoverOtp(Long parcelId, String handoverOtp)`
- **Validations**:
  - `validateDeliveryRestriction(DeliveryRestriction restriction)`
  - `isSlotAvailable(DeliverySlot slot)`

---

## 4. DTO Conventions

1. **Java Records**: Request payloads and response DTOs should be declared as immutable Java `record` types.
2. **Jakarta Bean Validation**: All incoming request DTOs must use validation annotations (`@NotNull`, `@Size`, `@NotBlank`, `@Pattern`):
   ```java
   public record RegisterExpectedParcelRequest(
       @NotBlank(message = "Tracking number is required")
       @Size(max = 64, message = "Tracking number cannot exceed 64 characters")
       String trackingNumber,

       @NotBlank(message = "Courier partner is required")
       String courierPartner,

       String vendorName,

       @NotNull(message = "Delivery restriction must be specified")
       DeliveryRestriction deliveryRestriction,

       LocalDate expectedArrivalDate
   ) {}
   ```
3. **No Direct Entity Exposure**: Entities (`model/*`) must never be exposed directly by `@RestController` endpoints. Always map to dedicated Response records to prevent leaking internal database schemas or sensitive columns.

---

## 5. Exception Handling Rules

1. **Custom Domain Exception Hierarchy**:
   All business exceptions inherit from a common unchecked base exception `NexDropException`:
   ```
   NexDropException (RuntimeException)
   ├── ResourceNotFoundException
   │   ├── ParcelNotFoundException
   │   └── SlotNotFoundException
   ├── SecurityViolationException
   │   ├── OtpAlreadyAccessedException
   │   ├── InvalidHandoverOtpException
   │   └── UnauthorizedStaffAccessException
   ├── DeliveryPolicyException
   │   ├── RestrictedDeliveryException (e.g. Open-Box delivery)
   │   └── SlotCapacityExceededException
   └── ValidationException
   ```
2. **Centralized Error Handling**:
   Use a global `@RestControllerAdvice` to translate domain exceptions into RFC 7807 `ProblemDetails` responses with consistent timestamps, status codes, and error messages.
3. **Log Sanitization**:
   Raw courier OTPs, handover passcodes, and resident personal phone numbers must **never** be logged in plain text.

---

## 6. Code Organisation & Clean Code Rules

- **Build Tool & Lifecycle**: Apache Maven (`pom.xml`) is the standardized build and dependency tool, using the Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`) targeting the Java 21 compiler release. Gradle build scripts (`build.gradle`, `build.gradle.kts`, `settings.gradle`, `settings.gradle.kts`) are strictly prohibited.
- **Explicit Code & No Lombok**: Prefer explicit Java constructors and native Java 21 Records for DTOs and immutable data models. Lombok has been removed to keep code transparent, beginner-friendly, and free from hidden annotation-processing complexities.
- **Constructor Injection**: Always use explicit constructor injection for Spring components; avoid field-level `@Autowired`.
- **Database Transactions**: Any multi-step mutation (e.g., reserving a slot and incrementing booked count, or recording intake and saving photo reference) must be enclosed in a `@Transactional` boundary.
- **Fail Fast**: Check invariants (e.g., verifying `deliveryRestriction != OPEN_BOX` before allowing reception intake) early before executing database updates.
