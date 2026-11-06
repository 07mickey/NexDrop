# Workflows

This document details the step-by-step lifecycle and operational workflows in NexDrop.

---

## 1. Drop Creation Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Sender
    participant API as NexDrop API
    participant DB as Metadata Database
    participant Store as Storage Provider

    Sender->>API: POST /api/v1/drops (files, retention settings, optional passcode)
    API->>API: Validate file size, extension, and TTL parameters
    API->>Store: Stream and persist file binaries; calculate SHA-256
    API->>DB: Save drop record (Token, ExpireAt, MaxDownloads, PasscodeHash, Status=ACTIVE)
    API-->>Sender: Return Drop Details (Public Link, Management/Revocation Key)
```

### Steps:
1. **Initiation**: The sender chooses one or more files and configures retention parameters (time-to-live, max downloads, optional passcode).
2. **Validation**: The API checks payload limits, allowed file types, and valid TTL ranges.
3. **Payload Streaming**: File data is streamed to the configured storage provider (e.g., local storage for development or S3-compatible bucket for production), computing a SHA-256 checksum on the fly.
4. **Metadata Persistence**: A database transaction records the drop, file references, access token, hashed passcode (if supplied), and management key.
5. **Confirmation**: The sender receives the access URL to share with the recipient, along with a secret management key for early revocation.

---

## 2. Drop Retrieval & Download Workflow

```mermaid
sequenceDiagram
    autonumber
    actor Recipient
    participant API as NexDrop API
    participant DB as Metadata Database
    participant Store as Storage Provider

    Recipient->>API: GET /api/v1/drops/{id}?token={token}
    API->>DB: Query drop record by ID and Token
    alt Drop Expired, Exceeded Downloads, or Revoked
        API-->>Recipient: 410 Gone / 404 Not Found
    else Passcode Required & Not Provided
        API-->>Recipient: 401 Unauthorized (Passcode Required)
    else Drop Accessible
        API-->>Recipient: 200 OK (Drop Metadata: file names, sizes, expiration)
        Recipient->>API: GET /api/v1/drops/{id}/files/{fileId}?token={token}
        API->>DB: Increment download count; evaluate MaxDownloads limit
        API->>Store: Stream file bytes
        Store-->>API: Binary stream
        API-->>Recipient: File stream (Content-Disposition: attachment)
    end
```

### Steps:
1. **Inspection**: The recipient visits the drop URL. The client requests drop metadata.
2. **Access Evaluation**: The API verifies that:
   - The drop exists and status is `ACTIVE`.
   - The current time is before `expires_at`.
   - The download counter has not reached `max_downloads`.
   - The access token matches.
3. **Passcode Challenge**: If a passcode is configured, the client must submit the passcode via header or request payload to unlock metadata and download endpoints.
4. **Download**: When the recipient initiates file download, the API streams the byte stream directly from the storage provider to the HTTP response, incrementing the download counter.
5. **Terminal State Check**: If `max_downloads` is reached after the transfer, the drop status transitions to `EXPIRED`.

---

## 3. Manual Revocation Workflow

### Steps:
1. **Request**: The sender submits a revocation request (`DELETE /api/v1/drops/{id}`) providing the management key received during creation.
2. **Authentication**: The API verifies the management key against the stored hash.
3. **Status Update**: The drop status is set to `REVOKED`.
4. **Immediate Invalidation**: Any subsequent download attempts immediately receive `404 Not Found` or `410 Gone`.
5. **Cleanup Queue**: The backing files are flagged for physical deletion in the next storage cleanup cycle (or deleted synchronously if configured).

---

## 4. Background Expiration & Cleanup Workflow

```mermaid
flowchart TD
    A["Scheduled Cleanup Trigger (e.g., every 15 min)"] --> B["Find drops where status = 'ACTIVE' and expires_at <= NOW()"]
    B --> C["Update status to 'EXPIRED'"]
    C --> D["Collect all drops with status in ('EXPIRED', 'REVOKED') where storage_deleted = false"]
    D --> E["Delete physical files from Storage Provider"]
    E --> F["Mark storage_deleted = true in Database"]
    F --> G["Log cleanup metrics (count of files & bytes reclaimed)"]
```

### Steps:
1. **Trigger**: A background scheduler fires at configured intervals.
2. **Identification**: The scheduler marks drops whose `expires_at` timestamp has passed as `EXPIRED`.
3. **Purge Targets**: Queries all records marked `EXPIRED` or `REVOKED` whose physical files remain on storage.
4. **Physical Removal**: Calls the storage provider interface to delete binary files.
5. **Audit & Completion**: Sets `storage_deleted = true` on the database records and records metrics for storage capacity reclaimed.

