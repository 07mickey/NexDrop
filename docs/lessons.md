# Lessons Learned

This document serves as an engineering post-mortem and knowledge log. Whenever an important mistake, architectural misstep, or significant operational lesson is uncovered, it must be documented here using the required structure.

---

### Entry 001: Documentation-First Project Inception
- **Date**: 2026-11-06
- **Context**: Bootstrapping the initial repository structure for the NexDrop Java project.
- **What happened**: Greenfield projects frequently begin by generating boilerplate application code, controllers, and database models before establishing domain boundaries, security rules, or API contracts. This historically leads to architectural drift, rework, and unverified assumptions being mistaken for settled decisions.
- **What we learned**: Establishing a permanent, structured documentation system upfront creates clear guardrails, distinguishes planned versus implemented work, and aligns technical choices before a single line of backend logic is committed.
- **Rule introduced**: No backend features, database schemas, or frontend clients may be committed until requirements, security constraints, and API contracts are agreed upon and documented. Tasks in `todo.md` may only transition to `COMPLETED` following automated and manual verification.
- **Related files or modules**: All documentation in `docs/*`, particularly `docs/todo.md`, `docs/decisions.md`, and `docs/requirements.md`.

