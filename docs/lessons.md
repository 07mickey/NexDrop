# Lessons Learned

This document serves as an engineering post-mortem and knowledge log. Whenever an important mistake, architectural misstep, or significant operational lesson is uncovered, it must be documented here using the required structure.

---

### Entry 001: Verification of Actual Product Domain Before Scaffolding
- **Date**: 2026-11-06
- **Context**: Bootstrapping the initial repository documentation for NexDrop.
- **What happened**: The initial documentation template defaulted to an unrelated file-sharing application rather than the actual project: **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.
- **What we learned**: Domain context must be verified against primary product problem statements (undisturbed resident work and secure parcel custody) before establishing technical requirements or database designs.
- **Rule introduced**: Audit all documentation against product truth. All specifications must center on apartment parcel logistics, courier OTP delegation, reception intake, and doorstep delivery runs.
- **Related files or modules**: All files in `docs/*`, particularly `docs/project-context.md`, `docs/requirements.md`, and `docs/workflows.md`.

---

### Entry 002: Courier OTP Viewing Invariant
- **Date**: 2026-11-06
- **Context**: Designing the delegated courier OTP access flow.
- **What happened**: Initial design discussions risked treating courier OTP retrieval by reception staff as equivalent to successful parcel delivery.
- **What we learned**: In real-world apartment logistics, couriers may receive an OTP and still fail to hand over the physical box or hand over a damaged item. Treating OTP access as delivery proof creates severe custody dispute risks.
- **Rule introduced**: Viewing or accessing a courier OTP must **never** be recorded as proof of delivery. Proof of delivery requires physical parcel arrival, condition verification, and reception staff confirmation. Doorstep delivery requires a separate NexDrop handover OTP.
- **Related files or modules**: `docs/workflows.md`, `docs/requirements.md`, `docs/security.md`, `docs/database-design.md`.
