# Requirements

This document outlines the functional and non-functional requirements for the NexDrop project.

> [!NOTE]
> **Status Legend:**
> - `[VERIFIED]` Implemented, tested, and confirmed operational.
> - `[PLANNED]` Agreed target capability for upcoming development.
> - `[PROPOSED / TBD]` Under review; values or rules not yet finalized.

---

## 1. Feature Status Summary

Currently, **0 features are implemented or verified**. All items listed below represent planned capabilities or proposed targets.

| Capability Area | Target Phase | Implementation Status |
| :--- | :--- | :--- |
| File Upload & Drop Creation | MVP | `[PLANNED]` |
| Link Generation & Access Controls | MVP | `[PLANNED]` |
| File Retrieval & Download | MVP | `[PLANNED]` |
| Automatic Expiration & Deletion | MVP | `[PLANNED]` |
| Manual Drop Revocation | MVP | `[PLANNED]` |
| Passcode Protection | MVP | `[PLANNED]` |
| Storage Provider Abstraction | MVP | `[PLANNED]` |
| User Accounts & Authentication | Phase 2 | `[PROPOSED / TBD]` |
| Chunked / Resumable Uploads | Phase 2 | `[PROPOSED / TBD]` |

---

## 2. Functional Requirements (FR)

### FR-01: Drop Creation & File Upload
- `[PLANNED]` Senders can create a drop by submitting metadata (optional title, optional notes) and attaching one or more files.
- `[PROPOSED / TBD]` Maximum payload size per drop for MVP: proposed 250 MB (configurable via application configuration).
- `[PLANNED]` The system must generate a unique, cryptographically secure identifier (Drop ID) and an unguessable access token upon drop creation.

### FR-02: Expiration and Access Policy
- `[PLANNED]` Every drop must have a definite expiration timestamp (TTL).
- `[PROPOSED / TBD]` Default TTL: 24 hours. Minimum TTL: 10 minutes. Maximum TTL: 7 days.
- `[PLANNED]` Senders can optionally specify a maximum download count (e.g., 1 download for single-use drops). Once the download count reaches the limit, the drop is immediately marked as expired.
- `[PLANNED]` Senders can optionally protect a drop with a passcode.

### FR-03: Drop Retrieval & Download
- `[PLANNED]` Recipients with the valid drop link and token can inspect drop metadata (file names, sizes, expiration countdown) without immediately downloading file payloads.
- `[PLANNED]` If a passcode is set, drop contents remain inaccessible until the correct passcode is supplied.
- `[PLANNED]` Senders and recipients can download individual files or all files in a single archive (e.g., zip bundle) `[PROPOSED / TBD]`.
- `[PLANNED]` If a drop has reached its expiry time or maximum download limit, subsequent download requests must return HTTP 410 (Gone) or 404 (Not Found).

### FR-04: Manual Revocation
- `[PLANNED]` The drop creator (holding an administrative deletion key or owner session) can revoke the drop at any time prior to scheduled expiration.
- `[PLANNED]` Revocation must immediately invalidate the access link and mark associated storage objects for deletion.

### FR-05: Storage Cleanup & Retention
- `[PLANNED]` A background automated process must periodically discover expired or revoked drops and purge their associated files from storage.
- `[PROPOSED / TBD]` Cleanup frequency: every 15 minutes.

---

## 3. Non-Functional Requirements (NFR)

### NFR-01: Security
- `[PLANNED]` Access tokens must have at least 128 bits of entropy (e.g., UUIDv4 or high-entropy Base64URL string).
- `[PLANNED]` Passcodes must be stored only as salted cryptographic hashes (e.g., Argon2id or BCrypt).
- `[PLANNED]` Uploaded files must be validated for allowed byte sizes and prohibited extensions before storage.
- `[PLANNED]` Download endpoints must serve user files with restrictive security headers (`Content-Disposition: attachment`, `X-Content-Type-Options: nosniff`) to prevent in-browser script execution.

### NFR-02: Performance & Scalability
- `[PROPOSED / TBD]` Download latency: Time to first byte (TTFB) should be under 200 ms for drops under 50 MB on standard broadband.
- `[PLANNED]` File streaming: Upload and download operations must stream byte data directly through buffers rather than loading entire multi-megabyte files into server JVM heap memory.

### NFR-03: Reliability & Data Integrity
- `[PLANNED]` Checksums (SHA-256) must be calculated on upload to verify file integrity during storage and retrieval.
- `[PLANNED]` Database updates and storage actions must avoid orphaned physical files if an upload is interrupted or fails mid-transfer.

### NFR-04: Observability
- `[PLANNED]` Structured logging must record upload, download, expiration, and error events with correlation IDs.
- `[PLANNED]` No sensitive information (such as raw passcodes or plain access tokens) may ever be emitted into application logs.

