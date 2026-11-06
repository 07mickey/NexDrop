# Team Workflow & Engineering Practices

This document defines how engineering team members collaborate, manage code branches, review pull requests, and maintain documentation for NexDrop.

---

## 1. Branching & Commit Conventions

### Branch Naming
Work should be organized in short-lived feature branches cut from `main`:
- `feat/<short-description>`: New functional capabilities (e.g., `feat/local-storage-provider`).
- `fix/<short-description>`: Bug fixes and security patches (e.g., `fix/counter-race-condition`).
- `docs/<short-description>`: Documentation changes and ADR additions (e.g., `docs/api-update`).
- `chore/<short-description>`: Build tooling, dependency upgrades, or CI adjustments.

### Commit Messages
Follow Conventional Commits:
- `feat(storage): implement local filesystem storage provider`
- `fix(controller): return 410 instead of 404 for expired drops`
- `docs(adr): record decision on postgresql migration tool`

---

## 2. Pull Request & Review Process

Every change must go through a code review before merging into `main`:
1. **Automated Checks**: Build and all automated tests must pass cleanly.
2. **Peer Review**: At least one peer approval is required.
3. **Documentation Alignment**: If a pull request modifies an API endpoint, data model, security constraint, or architectural decision, the corresponding documentation in `docs/` must be updated within the same PR.
4. **No Drift**: Reviewers must verify that changes do not introduce undocumented technical debt or unrecorded assumptions.

---

## 3. Definition of Done (DoD)

A task or feature in [todo.md](todo.md) may only transition to `COMPLETED` when all of the following conditions are met:

- [ ] Code strictly follows [coding-standards.md](coding-standards.md).
- [ ] Unit tests cover core business and domain logic (target: $\ge 80\%$ service coverage).
- [ ] Integration tests verify API contracts and edge conditions (e.g., expired TTL, wrong passcode).
- [ ] No compilation warnings or unresolved lint errors.
- [ ] Security rules from [security.md](security.md) are honored (e.g., sanitized filenames, attachment headers, safe logging).
- [ ] Documentation updated across `docs/` (e.g., [api-contract.md](api-contract.md), [requirements.md](requirements.md), [changelog.md](changelog.md)).
- [ ] Verified through automated test execution or documented manual testing.

---

## 4. Documentation Maintenance Protocol

To prevent documentation from becoming stale:
- **Weekly / Sprint Review**: Audit [todo.md](todo.md) and [limitations.md](limitations.md).
- **Architecture Changes**: Require a new or updated Architecture Decision Record in [decisions.md](decisions.md) marked `PROPOSED` or `ACCEPTED`.
- **Lessons**: When bugs or regressions occur, log a retrospective entry in [lessons.md](lessons.md) detailing what happened and what rule was introduced.

