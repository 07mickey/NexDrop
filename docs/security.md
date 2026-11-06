# Security Policy & Guidelines

This document details the security principles, risk mitigations, authentication mechanisms, and data protection rules governing NexDrop.

---

## 1. Threat Model & Mitigations

| Threat | Impact | Mitigation Strategy |
| :--- | :--- | :--- |
| **Link Guessing & ID Enumeration (IDOR)** | Unauthorized file access by random URL scanning | Use cryptographically secure random access tokens (UUIDv4 or 128+ bit tokens) required in all lookup endpoints. |
| **Malicious File Uploads (Web Shells / Executables)** | Server compromise or recipient malware execution | Strip and sanitize file names; store binaries under random opaque keys; reject dangerous extensions (`.exe`, `.sh`, `.bat`, `.jsp`); serve downloads with `nosniff` and `Content-Disposition: attachment`. |
| **Storage Exhaustion (Denial of Service)** | Server disk or cloud quota depletion | Enforce strict per-drop size limits (default 250 MB); reject oversized uploads immediately; mandate maximum TTL (e.g., 7 days); execute background cleanup tasks every 15 min. |
| **Brute-Force Passcode Guessing** | Cracking protected links | Enforce rate limiting (e.g., max 5 failed attempts per minute per IP or drop token) with progressive delays. |
| **Information Leakage via Logs** | Exposure of private tokens or credentials | Filter and sanitize logging patterns; exclude `X-Drop-Passcode`, `X-Management-Key`, and query tokens from application logs. |

---

## 2. Token & Key Entropy

- **Access Tokens**: Must be generated using `java.security.SecureRandom`. Tokens must possess at least 128 bits of entropy (e.g., 32 hexadecimal characters or Base64URL equivalent).
- **Management Keys**: Provided to the sender for manual revocation. Generated with `SecureRandom` and stored in the database **only as a salted cryptographic hash** (BCrypt or Argon2id).
- **Passcodes**: Passcodes set by users must never be stored in plain text. Stored as salted cryptographic hashes.

---

## 3. Upload Validation Rules

Before storing any uploaded file stream:
1. **Filename Sanitization**:
   - Strip directory traversal sequences (`../`, `..\`).
   - Remove null bytes and non-printable characters.
   - Retain safe characters (`[a-zA-Z0-9._-]`), truncating length to 255 characters.
2. **File Size Enforcement**:
   - Limit individual file and aggregate drop payload sizes at both the HTTP server level (e.g., `spring.servlet.multipart.max-file-size`) and streaming inspection level.
3. **MIME Type and Magic Number Detection `[PROPOSED / TBD]`**:
   - Rely on content inspection (e.g., Apache Tika or Java NIO probeContentType) rather than relying solely on the client-supplied `Content-Type` header.

---

## 4. Download & Serving Defenses

When serving files to recipients:
- **Attachment Enforcement**: Always send `Content-Disposition: attachment; filename="<sanitized_name>"`.
- **Content Type Sniffing Prevention**: Always include `X-Content-Type-Options: nosniff`.
- **Cache Control**: Ensure non-reusable or sensitive drops are served with `Cache-Control: no-store, no-cache, must-revalidate, private` to prevent caching on shared intermediate proxies.
- **Path Traversal Isolation**: When using local filesystem storage, the application must verify that the canonical path of the target file resides strictly within the designated storage root directory.

---

## 5. Security Audit Logging

All security-sensitive events must emit structured audit logs:
- `DROP_CREATED`: Drop ID, total file count, total byte size, configured TTL.
- `DROP_ACCESSED`: Drop ID, success/failure indicator.
- `PASSCODE_FAILED`: Drop ID, failure count, client IP hash.
- `DROP_REVOKED`: Drop ID, revocation origin.
- `DROP_CLEANED`: Drop ID, reclaimed byte count.

> [!WARNING]
> Under no circumstances may raw access tokens, management keys, or user passcodes be written into audit logs or log files.

