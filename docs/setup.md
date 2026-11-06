# Development Setup Guide

This document outlines prerequisites, environment configuration, and local workstation setup for NexDrop contributors.

---

## 1. Prerequisites

Before setting up the project locally, ensure you have the following installed on your machine:

| Tool | Recommended Version | Purpose |
| :--- | :--- | :--- |
| **Java Development Kit (JDK)** | OpenJDK 21 LTS | Core runtime and compilation platform |
| **Build Tool** | Gradle 8.8+ (Kotlin DSL) | Dependency management and build lifecycle |
| **Docker & Docker Compose** | Docker Desktop 24+ | Local development database (PostgreSQL) and MinIO object store |
| **Git** | 2.40+ | Version control |
| **HTTP Client / Terminal** | curl, Postman, or HTTPie | Manual API testing and verification |

---

## 2. Recommended IDE Setup

- **IntelliJ IDEA** (Ultimate or Community):
  - Ensure the **Lombok** plugin is enabled (if Lombok is utilized).
  - Configure Project SDK to point to JDK 21.
  - Enable annotation processing: `Preferences > Build, Execution, Deployment > Compiler > Annotation Processors > Enable annotation processing`.
- **VS Code**:
  - Install the **Extension Pack for Java** and **Spring Boot Extension Pack**.

---

## 3. Planned Build & Run Commands `[PROPOSED]`

Once the initial project skeleton is scaffolded:

```bash
# 1. Clone the repository (once hosted)
git clone <repo-url>
cd "Java Project"

# 2. Start local support services (PostgreSQL & MinIO) via Docker Compose
docker compose up -d

# 3. Build and execute tests
./gradlew test        # (or ./mvnw test)

# 4. Launch the application locally
./gradlew bootRun     # (or ./mvnw spring-boot:run)
```

The application will be accessible at `http://localhost:8080/api/v1`.

---

## 4. Planned Environment Variables & Configuration

The application will read environment configuration via `application.yml` and environment variable overrides:

| Variable | Default (Dev) | Description |
| :--- | :--- | :--- |
| `SERVER_PORT` | `8080` | Port on which the Spring Boot server listens. |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://localhost:5432/nexdrop` | PostgreSQL database connection URL. |
| `SPRING_DATASOURCE_USERNAME`| `nexdrop` | Database username. |
| `SPRING_DATASOURCE_PASSWORD`| `nexdrop_dev_secret` | Database password. |
| `NEXDROP_STORAGE_TYPE` | `LOCAL` | Storage driver (`LOCAL` or `S3`). |
| `NEXDROP_STORAGE_LOCAL_DIR`| `/tmp/nexdrop-storage` | Root path for storing files when using `LOCAL` driver. |
| `NEXDROP_MAX_FILE_SIZE` | `250MB` | Maximum total payload size permitted per drop. |
| `NEXDROP_DEFAULT_TTL_MINS` | `1440` | Default drop lifespan in minutes (24 hours). |

