# NexDrop Final Auth, Cleanup, and Branding Scope

**Status: FINALIZED**

## Objective
Complete the Platform Owner login experience, add a secure Society Admin password-request workflow handled by the Platform Owner, remove user-facing demo accounts and demo-only artifacts while preserving automated test fixtures, correct inconsistent logos, and perform reference-based repository cleanup.

## Requirements
- Reuse existing platform authentication and one-time admin password-reset flows. Do not expose/reset passwords directly, bypass authentication, or claim email/SMS delivery.
- Admin requests return a generic response and reveal no account-existence information. The owner can review, reject with rationale, or issue the existing expiring single-use reset invitation.
- Keep demo data strictly in test-only fixtures needed by automated tests. Remove demo credentials, login affordances, seed scripts, walkthrough/demo-only code and documentation.
- Use existing canonical brand assets with correct proportions across site pages.
- Delete only items proven to have no runtime, test, or documentation dependency; preserve migrations and test scripts.
- Add workflow and platform login coverage, update project documentation, run requested backend, MySQL, frontend, browser/E2E, and startup checks, inspect screenshots and final diff/status.
- Preserve existing working-tree changes. Do not stage, commit, or push.
