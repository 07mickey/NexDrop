# Database Design

This document details the proposed relational database schema for NexDrop.

> [!IMPORTANT]
> **Status: `[PROPOSED]`**  
> The schema defined below represents the planned structural baseline for the MVP. It has not yet been applied or migrated in any physical database.

---

## 1. Entity-Relationship Overview

```mermaid
erDiagram
    DROPS ||--o{ DROP_FILES : contains
    DROPS ||--o{ DROP_EVENTS : logs

    DROPS {
        uuid id PK
        varchar access_token UK "Indexed"
        varchar management_key_hash
        varchar title
        varchar status "ACTIVE, EXPIRED, REVOKED"
        varchar passcode_hash
        integer max_downloads
        integer download_count
        timestamp created_at
        timestamp expires_at "Indexed"
        boolean storage_deleted
    }

    DROP_FILES {
        uuid id PK
        uuid drop_id FK "Indexed"
        varchar file_name
        varchar content_type
        bigint file_size_bytes
        varchar checksum_sha256
        varchar storage_key
        timestamp created_at
    }

    DROP_EVENTS {
        uuid id PK
        uuid drop_id FK "Indexed"
        varchar event_type "CREATED, VIEWED, DOWNLOADED, EXPIRED, REVOKED"
        varchar client_ip_hash
        timestamp created_at
    }
```

---

## 2. Table Specifications

### Table: `drops`
Stores primary container metadata, access tokens, security policies, and lifecycle status.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | No | Primary Key. Generated via UUIDv7 or UUIDv4. |
| `access_token` | `VARCHAR(64)` | No | High-entropy token required for recipient retrieval. Unique index. |
| `management_key_hash` | `VARCHAR(255)` | No | Salted hash of the secret key returned to sender for revocation. |
| `title` | `VARCHAR(120)` | Yes | Optional friendly title or description provided by sender. |
| `status` | `VARCHAR(20)` | No | Enum: `ACTIVE`, `EXPIRED`, `REVOKED`. Default `ACTIVE`. |
| `passcode_hash` | `VARCHAR(255)` | Yes | Salted hash of optional download unlock passcode. |
| `max_downloads` | `INTEGER` | Yes | Maximum permissible downloads before auto-expiry. `NULL` = unlimited within TTL. |
| `download_count` | `INTEGER` | No | Tally of completed file downloads. Default `0`. |
| `created_at` | `TIMESTAMPTZ` | No | Timestamp of drop creation. |
| `expires_at` | `TIMESTAMPTZ` | No | Absolute expiration timestamp. Indexed for cleanup queries. |
| `storage_deleted` | `BOOLEAN` | No | `true` if physical files were deleted by cleanup worker. Default `false`. |

### Table: `drop_files`
Stores file-specific metadata for files included within a drop.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | No | Primary Key. |
| `drop_id` | `UUID` | No | Foreign Key referencing `drops(id)` with `ON DELETE CASCADE`. |
| `file_name` | `VARCHAR(255)` | No | Sanitized original filename. |
| `content_type` | `VARCHAR(100)` | No | Detected MIME type (e.g., `application/pdf`). |
| `file_size_bytes` | `BIGINT` | No | File size in bytes. |
| `checksum_sha256` | `VARCHAR(64)` | No | SHA-256 hex digest for integrity verification. |
| `storage_key` | `VARCHAR(255)` | No | Unique path or key in the underlying storage provider. |
| `created_at` | `TIMESTAMPTZ` | No | Record creation timestamp. |

### Table: `drop_events` `[PROPOSED / TBD]`
Stores audit trail and access logs for drops to power security auditing and download statistics.

| Column | Data Type | Nullable | Description / Constraints |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | No | Primary Key. |
| `drop_id` | `UUID` | No | Foreign Key referencing `drops(id)`. |
| `event_type` | `VARCHAR(30)` | No | `CREATED`, `DOWNLOADED`, `REVOKED`, `EXPIRED`. |
| `client_ip_hash` | `VARCHAR(64)` | Yes | Pseudonymized (hashed) client IP for audit protection without PII. |
| `created_at` | `TIMESTAMPTZ` | No | Event occurrence timestamp. |

---

## 3. Database Indexing Strategy

1. **Token Lookup**:
   - `CREATE UNIQUE INDEX idx_drops_access_token ON drops(access_token);`
   - Speeds up public recipient link resolution to sub-millisecond query time.
2. **Scheduled Cleanup**:
   - `CREATE INDEX idx_drops_status_expires ON drops(status, expires_at) WHERE storage_deleted = false;`
   - Allows the background scheduler to quickly poll for expired items needing binary cleanup without full table scans.
3. **Foreign Key Performance**:
   - `CREATE INDEX idx_drop_files_drop_id ON drop_files(drop_id);`
   - Optimizes file retrieval and cascade deletes.

---

## 4. Concurrency & Integrity Considerations

- **Atomic Download Counter Increment**:  
  When a recipient initiates a download that counts against `max_downloads`, the database counter must be incremented atomically (e.g., `UPDATE drops SET download_count = download_count + 1 WHERE id = :id AND download_count < max_downloads`). This prevents race conditions under concurrent download requests.

