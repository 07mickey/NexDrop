# Project Context

## Overview

**NexDrop** is a Smart Apartment Parcel Management and Scheduled Doorstep Delivery System designed for modern residential communities and gated apartment complexes.

NexDrop bridges the gap between external e-commerce courier deliveries, central apartment reception / security gates, and residents' busy personal schedules.

---

## 1. Core Problem Statement

Modern apartment residents encounter two major daily disruptions regarding package deliveries:

1. **Unnecessary Work Disturbance**:
   - Residents working from home or attending meetings are repeatedly interrupted by unexpected doorbell rings, intercom calls from security gates, and unscheduled delivery driver calls.
   - Delivery couriers arrive at unpredictable times throughout the day, demanding immediate physical attention or OTP verification.

2. **Parcel Anxiety and Delivery Risks**:
   - Packages left unattended outside apartment doors risk theft, tampering, or weather damage.
   - Misplaced packages at busy reception lobbies create confusion and lost delivery claims.
   - Residents worry about whether high-value items, fragile parcels, or urgent deliveries have arrived safely while they are away or occupied.

---

## 2. Core Value Proposition & System Objectives

NexDrop coordinates a trusted, end-to-end chain of custody:

1. **Pre-Alerted Expected Deliveries**: Residents register incoming shipments in advance, including delivery constraints and courier details.
2. **Authorized Reception Intake**: Reception staff securely accepts packages on the resident's behalf, verifying condition, capturing proof-of-intake photos, and logging custody.
3. **Controlled Courier OTP Delegation**: When couriers permit reception acceptance, residents can safely delegate courier delivery OTPs under strict encryption and one-time access auditing.
4. **Scheduled Doorstep Delivery**: Residents schedule doorstep delivery batches during convenient evening or weekend windows when they are free.
5. **Verified Internal Handover**: Authorized internal apartment staff (runners) deliver parcels directly to the resident's doorstep using a secure, dedicated NexDrop handover OTP.

---

## 3. User Personas & Roles

### 1. Resident
- Lives in an apartment unit within the residential community.
- Registers expected parcels, specifies delivery restrictions (e.g., standard vs. customer-only).
- Delegates courier OTPs when permitted and monitors package status via real-time notifications.
- Selects convenient delivery slots for doorstep handover or opts for self-pickup from reception.
- Provides the final NexDrop handover OTP at their door to complete delivery.

### 2. Reception / Gate Staff
- Front-desk or security personnel stationed at the central apartment parcel hub.
- Accepts incoming parcels from couriers (Amazon, Flipkart, FedEx, DHL, Blue Dart, etc.).
- Accesses resident-delegated courier OTPs on a strict one-time basis to release couriers (only when courier permits third-party drop).
- Logs parcel intake, records package condition (intact, damaged, torn, open), captures intake photographs, and scans tracking barcodes.
- Places packages into secure holding bins/racks.

### 3. Apartment Delivery Staff (Runner)
- Existing authorized internal building staff or facility runners.
- Reviews scheduled delivery slot manifest for their assigned wing/floor.
- Retrieves parcels from reception storage and transports them to the resident's doorstep during the scheduled window.
- Verifies the resident's NexDrop handover OTP before physically handing over parcels.

### 4. Community / Facility Administrator
- Manages apartment units, resident occupancies, and authorized staff accounts.
- Configures delivery slot windows, hourly capacity limits, and retention/holding policies.
- Audits access logs, OTP decryptions, intake records, and delivery history for dispute resolution.

---

## 4. Scope Boundaries

### In Scope for MVP
- Resident registration of expected incoming parcels (tracking number, courier, vendor, description).
- Reception parcel intake workflow: barcode scanning, parcel photo upload, condition logging, and holding location assignment.
- Delegated courier OTP management: encrypted storage, one-time viewing authorization, access logging, and instant resident notification.
- Real-time resident notification events (parcel received, photo available, OTP accessed, out for delivery).
- Delivery restriction enforcement (flagging Open-Box and Customer-Only deliveries that reception cannot accept).
- Delivery slot scheduling: resident slot booking with slot capacity management and concurrent booking race-condition protection.
- Separate NexDrop handover OTP generation and validation for doorstep completion.
- Full custody lifecycle audit history.

### Out of Scope for MVP `[TBD / Post-MVP]`
- Integration with smart IoT physical parcel lockers.
- Third-party courier webhook auto-sync (direct API integration with Amazon/FedEx tracking APIs).
- Resident payment processing for return shipping or COD (Cash on Delivery).
- In-app resident chat with couriers.

---

## 5. Current Project Status

- **Phase**: Architecture Planning & Documentation Baseline.
- **Implementation Status**: 0% code implemented. Documentation baseline established.
- **Immediate Milestone**: Approve technical standards, finalize database and API contracts, and prepare Spring Boot Maven project scaffolding.
