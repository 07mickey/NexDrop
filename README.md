# NexDrop

NexDrop is a secure, efficient file-sharing and file-drop platform built on Java. It provides reliable, time-limited, and access-controlled file transfers between senders and recipients.

> [!IMPORTANT]
> **Project State:** Project Inception / Documentation Baseline.  
> No application code, backend services, or frontend clients have been implemented yet. All technical specifications and architectural choices are currently **PROPOSED** or **TBD** pending stakeholder review.

---

## Documentation Navigation

This repository follows a structured, documentation-first engineering standard. All contributors must consult and update these documents as the project evolves.

| Document | Responsibility & Purpose |
| :--- | :--- |
| [**Project Context**](docs/project-context.md) | High-level vision, target users, business objectives, and scope boundaries. |
| [**Requirements**](docs/requirements.md) | Functional and non-functional requirements, distinguishing planned vs verified capabilities. |
| [**Workflows**](docs/workflows.md) | Step-by-step end-to-end lifecycle and operational workflows. |
| [**Glossary**](docs/glossary.md) | Standard domain terminology, definitions, concrete examples, and significance. |
| [**Coding Standards**](docs/coding-standards.md) | Java package structure, naming conventions, DTO patterns, exception handling, and code layout. |
| [**Architecture**](docs/architecture.md) | High-level system design, layer responsibilities, storage abstractions, and tech stack proposals. |
| [**Database Design**](docs/database-design.md) | Proposed relational schema, table structures, relationships, indexing, and lifecycle states. |
| [**API Contract**](docs/api-contract.md) | Proposed REST endpoints, payload schemas, query parameters, and HTTP response codes. |
| [**Security**](docs/security.md) | Security policies, upload validation, access controls, token entropy, and defense-in-depth rules. |
| [**Testing**](docs/testing.md) | Quality assurance strategy, unit/integration testing expectations, and verification gates. |
| [**Limitations**](docs/limitations.md) | Known technical limitations, unverified assumptions, external dependencies, and MVP exclusions. |
| [**Lessons**](docs/lessons.md) | Retrospective record of architectural and operational lessons learned. |
| [**Todo**](docs/todo.md) | Execution task tracking across `NOW`, `NEXT`, `BLOCKED`, and `COMPLETED`. |
| [**Decisions (ADRs)**](docs/decisions.md) | Architecture Decision Records capturing context, alternatives, and status (`PROPOSED` / `ACCEPTED`). |
| [**Changelog**](docs/changelog.md) | Chronological log of notable additions, modifications, and updates. |
| [**Setup**](docs/setup.md) | Prerequisites, local development guidelines, and environment configuration instructions. |
| [**Team Workflow**](docs/team-workflow.md) | Branching guidelines, review expectations, documentation maintenance rules, and Definition of Done. |

---

## Contributing and Documentation Rules

1. **Verify Before Marking Done**: Never mark a task completed in [todo.md](docs/todo.md) without automated or manual verification.
2. **Explicit Status**: Mark unconfirmed decisions or specifications as `PROPOSED` or `TBD`.
3. **No Drift**: When code changes affect an agreed API, data model, or workflow, update the corresponding documentation in the same change set.

