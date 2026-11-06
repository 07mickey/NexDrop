# Limitations & Assumptions

This document maintains a transparent record of known technical limitations, external dependencies, unverified assumptions, MVP exclusions, and known risks for the NexDrop project.

---

## 1. Known Technical Limitations

- **Single-Node In-Memory Streaming**: Initial local file streaming is bound to single-node disk throughput. Resuming interrupted downloads is not supported in the MVP.
- **Maximum File Size Ceiling**: Drops are subject to a hard cap (proposed 250 MB total per drop) to prevent excessive memory and disk pressure on initial server hardware.
- **Synchronous Upload Processing**: Large file uploads tie up an HTTP worker thread for the duration of the transfer until chunked or asynchronous presigned URLs are introduced.

---

## 2. External Dependencies

- **Database Engine**: Relies on a running PostgreSQL instance for production (or embedded H2 for local development).
- **Blob Storage Service**: Requires either a persistent local directory with sufficient read/write permissions or an S3-compatible cloud object store (AWS S3, Cloudflare R2, MinIO).
- **Java Runtime**: Requires JDK 21+ on the host system or container image.

---

## 3. Unverified Assumptions

> [!NOTE]
> The following items are working assumptions and must not be treated as confirmed facts until validated by user testing and benchmarking.

- *Assumption 1*: Senders predominantly share drops containing between 1 and 5 files totaling under 100 MB.
- *Assumption 2*: A 24-hour default retention window meets the needs of 90% of transfer use cases.
- *Assumption 3*: Senders will reliably retain the management key in their browser session or confirmation screen to perform manual revocations if needed.
- *Assumption 4*: Network bandwidth and server IOPS will comfortably support concurrent uploads without needing chunked transfer for files under 250 MB.

---

## 4. MVP Exclusions

The following capabilities are deliberately excluded from the MVP scope:
- User registration, login, and multi-tenant organization accounts (transfers are unauthenticated / link-token based for MVP).
- Client-side end-to-end encryption (E2EE) within the browser.
- Chunked, resumable file uploads (e.g., TUS protocol).
- In-browser file previewing or media streaming (audio/video player).
- Paid tiers, storage quotas per user, and billing integrations.
- Email or SMS dispatch of drop links (link delivery is left to the sender).

---

## 5. Known Risks

- **Malicious Content Distribution**: Senders could attempt to use NexDrop to distribute phishing payloads or malware. Mitigated partially by download headers and short TTLs, but automated antivirus scanning (e.g., ClamAV) remains a post-MVP roadmap item.
- **Abusive Storage Consumption**: Anonymous drop creation exposes storage endpoints to Denial of Service (filling storage). Mitigated by per-drop size caps and scheduled cleanup, but IP-based rate limiting will be mandatory before public internet exposure.
- **Link Interception**: If a sender shares a link without setting a passcode over an insecure communication channel, any eavesdropper can retrieve the files.

