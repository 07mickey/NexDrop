# Limitations & Assumptions

This document maintains a transparent record of known technical limitations, external dependencies, unverified assumptions, MVP exclusions, and known risks for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Known Technical Limitations

- **Manual Tracking Entry**: In the MVP, residents manually input tracking numbers and courier details. Automated scraping or email inbox parsing is not supported.
- **Local Photo Storage Constraints**: Parcel intake photographs are initially stored on a local filesystem directory. A distributed asset storage solution will be required as photo volume grows.
- **Single-Zone Slot Scheduling**: The MVP assigns delivery runners to building-wide slots without dynamic floor-by-floor route optimization.

---

## 2. External Dependencies

- **Database Engine**: Requires a running MySQL 8.0+ database instance with InnoDB support for transactional locking.
- **Notification Gateway `[TBD]`**: Depends on an external Push / SMS provider (e.g., Firebase Cloud Messaging, Twilio) for real-time resident alerts.
- **Java Runtime**: Requires JDK 21+ on the server host or deployment environment.

---

## 3. Unverified Assumptions

> [!NOTE]
> The following items are working assumptions and must not be treated as confirmed facts until validated through field testing with apartment residents and staff.

- *Assumption 1*: Couriers from major e-commerce platforms (Amazon, Flipkart, etc.) will routinely accept reception-delegated OTPs and leave packages at apartment gates when company policy permits.
- *Assumption 2*: Residents will register expected parcels at least 2–4 hours prior to physical delivery.
- *Assumption 3*: A 1-hour evening delivery slot with a 20-parcel limit matches the physical delivery capacity of a single internal apartment runner.
- *Assumption 4*: High-volume parcel arrival peaks occur primarily between 11:00 AM and 4:00 PM, allowing evening delivery runs to batch most daily parcels.

---

## 4. MVP Exclusions

The following capabilities are deliberately excluded from the initial MVP scope:
- Automated integration with smart electronic physical parcel locker hardware.
- Third-party courier webhook integrations (automated tracking sync via Amazon or FedEx APIs).
- Automated barcode OCR parsing from photos (staff manually verifies barcode if barcode scanner is unavailable).
- Handling Cash on Delivery (COD) cash collection or card swipe at reception.
- Dynamic route optimization for apartment runners across multiple towers.

---

## 5. Known Risks

- **Courier Refusal of Delegated OTP**: Certain couriers have strict policies requiring physical customer signatures or face-to-face OTP entry. In such cases, reception cannot accept the delivery, and the resident must be summoned.
- **Incorrect Tracking Registration**: If a resident enters an incorrect tracking number, automatic matching during reception barcode scan will fail, requiring staff to perform manual unit lookups.
- **Slot Exhaustion During Festive Seasons**: High e-commerce parcel volume (e.g., holiday sales) could exceed slot capacities, requiring temporary slot capacity expansion or resident self-pickup incentives.
- **Misplaced Packages in Holding Area**: Incorrect physical shelf tagging by reception staff could delay internal runners during doorstep dispatch.
