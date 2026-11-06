# Glossary

This document defines core domain terms and concepts used across the NexDrop project. Every term includes its definition, a concrete example, and an explanation of why the distinction matters for system architecture and development.

---

### Drop
- **Definition**: A temporary container encapsulating one or more files uploaded together by a sender, governed by an expiration policy and access controls.
- **Example**: A folder containing `financial_report.pdf` and `summary.xlsx` uploaded together with a 48-hour expiration window.
- **Why it matters**: The Drop is the central domain entity and unit of access control, retention, and lifecycle tracking.

### Sender
- **Definition**: The individual or external system that uploads files and creates a drop.
- **Example**: An engineer uploading log archives to share with an external support specialist.
- **Why it matters**: Senders configure policies (TTL, download caps, passcodes) and hold revocation privileges.

### Recipient
- **Definition**: The user or client consuming the drop by accessing the link and downloading its contents.
- **Example**: A client visiting `https://nexdrop.internal/d/a1b2-c3d4-e5f6?token=x9Z7k...` to download an asset pack.
- **Why it matters**: Recipients must experience low friction while respecting access limits and security guardrails.

### Access Token
- **Definition**: A high-entropy, cryptographically random secret string appended to a drop URL required to view or download drop files.
- **Example**: `d7f8a9e1c3b54a2896f019b763ec2041`
- **Why it matters**: Prevents unauthorized users from guessing or enumerating drop IDs (IDOR protection).

### Management Key
- **Definition**: A separate secret key issued only to the sender upon drop creation, enabling early manual revocation without requiring a registered user account.
- **Example**: `mk_8f7b2c1409ae4872b388`
- **Why it matters**: Allows anonymous senders to cancel or revoke access to their drops immediately if shared in error, without granting recipients revocation power.

### Time-To-Live (TTL)
- **Definition**: The total duration from creation after which a drop becomes inaccessible and eligible for permanent physical deletion.
- **Example**: A TTL of `PT24H` (24 hours).
- **Why it matters**: Enforces the temporary nature of transfers, limiting security exposure windows and preventing runaway storage accumulation.

### Max Downloads Limit
- **Definition**: A policy threshold that restricts how many times files in a drop can be downloaded before the drop automatically expires.
- **Example**: Setting `max_downloads = 1` for a single-use confidential document.
- **Why it matters**: Limits distribution risk for highly sensitive documents; once downloaded by the intended party, the link dies immediately.

### Passcode
- **Definition**: An optional secret phrase or PIN specified by the sender that recipients must provide to unlock drop metadata and downloads.
- **Example**: A 6-digit numeric PIN (`849201`) or a passphrase (`correct-horse-battery`).
- **Why it matters**: Provides a second factor of authentication when sharing links over untrusted channels (e.g., link sent via email, passcode shared via SMS).

### Storage Provider
- **Definition**: The abstraction layer and concrete driver responsible for storing and retrieving raw binary file streams.
- **Example**: `LocalStorageProvider` (for local development) or `S3StorageProvider` (for AWS S3 or MinIO).
- **Why it matters**: Decouples application logic from the underlying storage infrastructure, enabling zero-code changes between local dev, testing, and production.

### Storage Reclamation / Cleanup
- **Definition**: The automated background process that purges binary files from the storage provider after a drop expires or is revoked.
- **Example**: A scheduled Spring `@Scheduled` task executing every 15 minutes that deletes orphaned objects.
- **Why it matters**: Prevents disk or cloud bucket bloat and ensures compliance with data deletion commitments.

