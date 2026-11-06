# Project Context

## Overview

NexDrop is a secure file-transfer platform designed to make sharing files simple, temporary, and controlled. It allows users to "drop" one or more files into a secure container, configure access policies (such as expiry windows, maximum download limits, or passcodes), and generate a secure retrieval link for recipients.

## Problem Statement

Standard methods of sharing files (such as email attachments or permanent cloud storage links) carry distinct trade-offs:
- **Email attachments** face strict size limits, lack revocability, and leave permanent copies across multiple inboxes and email servers.
- **Permanent cloud drives** often remain accessible indefinitely when links are shared, creating data leakage risks and accumulating unmanaged storage costs.
- **Ad-hoc transfer tools** often lack transparent audit trails, robust link security, or custom retention controls needed by privacy-conscious users and organizations.

NexDrop addresses these issues by treating transfers as short-lived, access-controlled "drops" designed to expire automatically after their intended delivery.

## Target Audience & Personas

1. **Sender (Internal / External User)**
   - Needs to transmit one or more files securely to a recipient.
   - Requires quick upload, optional passphrase protection, clear expiration control, and the ability to manually revoke access at any time.

2. **Recipient (Anonymous or Authenticated Client)**
   - Needs an intuitive, friction-free way to download files via a unique link.
   - May need to enter a passphrase if required by the sender.

3. **System Administrator / Operator**
   - Monitors storage utilization and system health.
   - Configures system-wide guardrails (e.g., maximum file sizes, default and maximum retention windows).
   - Audits transfer events and manages storage cleanup tasks.

## Scope Boundaries

### In Scope for MVP
- Single and multi-file drop creation via a web API.
- Unique, high-entropy link generation for recipient access.
- Time-based expiration (configurable TTL with system maximum).
- Download counter limits (e.g., drop expires after $N$ downloads).
- Optional passcodes for download authentication.
- Scheduled cleanup of expired drops and backing files.
- Local filesystem storage adapter for local development.

### Out of Scope for MVP (TBD / Future Consideration)
- Real-time peer-to-peer file transfer (e.g., WebRTC).
- Native desktop or mobile applications.
- Collaborative in-browser file editing.
- End-to-end client-side encryption in browser (investigate post-MVP).
- Paid subscription tiers and billing gateways.

## Current Project Status

- **Phase:** Project Inception & Architecture Planning.
- **Implementation Status:** 0% code implemented. Baseline documentation established.
- **Immediate Milestone:** Review and finalize core technical decisions and API specifications before initializing the Java project scaffold.

