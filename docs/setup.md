# Development Setup Guide

This document outlines prerequisites, environment configuration, and local workstation setup for contributors working on **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Prerequisites

Ensure you have the following installed on your development machine:

| Tool | Recommended Version | Purpose |
| :--- | :--- | :--- |
| **Java Development Kit (JDK)** | OpenJDK 21 LTS | Target runtime and compilation platform (release 21) |
| **Build Tool** | Apache Maven 3.9+ (`mvn` / `mvnw`) | Standard project build and dependency management via `pom.xml` |
| **Framework** | Spring Boot 4.1.2 | Core application framework |
| **Database** | MySQL 8.0+ | Relational data persistence (local install or container) |
| **API Testing** | Postman or curl | Manual API endpoint verification |
| **Version Control** | Git 2.40+ | Source code version control |

> [!NOTE]
> **Docker Policy**: Docker is **not mandatory** for developing or running NexDrop. You can run against a standard locally installed MySQL 8.0 service. If you prefer Docker for local database hosting, that is supported as an optional convenience.

---

## 2. Recommended IDE Setup

- **IntelliJ IDEA**:
  - Configure Project SDK to point to JDK 21.
  - Enable annotation processing: `Preferences > Build, Execution, Deployment > Compiler > Annotation Processors > Enable annotation processing`.
  - Maven tool window automatically detects the `pom.xml`.
- **VS Code**:
  - Install **Extension Pack for Java** and **Spring Boot Extension Pack**.

---

## 3. Planned Build & Run Commands

Once the Maven project skeleton is scaffolded with the Maven Wrapper:

```bash
# 1. Verify Maven and Java setup
./mvnw -version    # (or mvn -version)

# 2. Compile source code with Java 21 release
./mvnw clean compile

# 3. Execute unit and integration tests
./mvnw test

# 4. Launch the Spring Boot 4.1.2 application locally
./mvnw spring-boot:run
```

The application will start on `http://localhost:8080/api/v1` with Swagger UI available at `http://localhost:8080/swagger-ui.html`.

---

## 4. Planned Environment Variables & Configuration

The application reads configuration from `src/main/resources/application.yml` with support for environment variable overrides:

| Variable | Default (Local Dev) | Description |
| :--- | :--- | :--- |
| `SERVER_PORT` | `8080` | Port on which the Spring Boot server listens. |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/nexdrop_db?useSSL=false&serverTimezone=UTC` | MySQL database connection URL. |
| `SPRING_DATASOURCE_USERNAME`| `root` | MySQL username. |
| `SPRING_DATASOURCE_PASSWORD`| `password` | MySQL password. |
| `NEXDROP_SECURITY_OTP_KEY` | *(32-byte Base64 key)* | Master AES-256 key for encrypting delegated courier OTPs. |
| `NEXDROP_PHOTO_STORAGE_DIR`| `./uploads/parcel-photos` | Local directory path for storing parcel intake photos. |
| `JWT_SECRET` | *(HMAC SHA-256 secret)* | Signing key for authentication tokens. |
