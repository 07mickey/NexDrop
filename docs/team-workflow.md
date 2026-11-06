# Team Workflow & Engineering Practices

This document defines how engineering team members collaborate, manage code branches, review pull requests, and maintain documentation for **NexDrop — Smart Apartment Parcel Management and Scheduled Doorstep Delivery System**.

---

## 1. Branching & Commit Conventions

### Branch Naming
Work is organized in short-lived feature branches cut from `main`:
- `feat/<short-description>`: New functional capabilities (e.g., `feat/courier-otp-delegation`).
- `fix/<short-description>`: Bug fixes and security patches (e.g., `fix/slot-overbooking-race-condition`).
- `docs/<short-description>`: Documentation changes and ADR updates (e.g., `docs/api-update`).
- `chore/<short-description>`: Build tooling, Maven dependency upgrades, or CI adjustments.

### Commit Messages
Follow Conventional Commits:
- `feat(parcel): implement physical intake endpoint with condition and photo upload`
- `feat(delegation): add AES-256 courier OTP encryption and one-time read logic`
- `fix(delivery): enforce atomic slot reservation query to prevent capacity breaches`
- `docs(adr): record decision on MySQL relational database`

---

## 2. Pull Request & Review Process

Every change must go through a peer code review before merging into `main`:
1. **Automated Checks**: Maven build (`mvn clean test`) must pass without warnings or test failures.
2. **Peer Review**: At least one peer review approval is required.
3. **Core Invariant Check**: Reviewers must verify that courier OTP viewing is **never** used as proof of delivery, and that physical intake and handover OTPs are correctly enforced.
4. **Documentation Alignment**: If a pull request modifies an API endpoint, data model, security constraint, or architectural decision, the corresponding documentation in `docs/` must be updated within the same PR.

---

## 3. Definition of Done (DoD)

A task or feature in [todo.md](todo.md) may only transition to `COMPLETED` when all of the following conditions are met:

- [ ] Code strictly follows [coding-standards.md](coding-standards.md) (package structure, naming, exception hierarchy).
- [ ] Maven build succeeds cleanly (`mvn clean compile`).
- [ ] Unit tests cover domain logic and security routines (target: $\ge 80\%$ service coverage).
- [ ] Integration tests verify API contracts and transactional boundaries.
- [ ] **Domain Invariant Verified**: Courier OTP viewing does **not** change parcel status to received or delivered.
- [ ] **Encryption Verified**: Delegated courier OTPs are verified to be encrypted with AES-256 at rest and restricted to one-time viewing.
- [ ] **Concurrency Verified**: Slot capacity limit tests confirm no overbooking under concurrent requests.
- [ ] Documentation updated across `docs/` (e.g., [api-contract.md](api-contract.md), [requirements.md](requirements.md), [changelog.md](changelog.md)).
- [ ] Verified through automated test execution or documented Postman verification.

---

## 4. Documentation Maintenance Protocol

To prevent documentation from drifting from implementation:
- **Sprint / Review Audits**: Regularly audit [todo.md](todo.md) and [limitations.md](limitations.md).
- **Architecture Changes**: Require a new or updated Architecture Decision Record in [decisions.md](decisions.md) marked `PROPOSED` or `ACCEPTED`.
- **Lessons Learned**: When bugs, regressions, or operational issues occur, record a retrospective entry in [lessons.md](lessons.md).
