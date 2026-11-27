# NexDrop Final Auth, Cleanup, Branding Roadmap

## Phase 1 — Password-request workflow
- Add request persistence, public generic submit behavior, platform-only review/resolution, and minimal admin/platform UI.
- Reuse the current expiring single-use reset-token issuance.
- Add focused integration coverage for anonymous submission, generic response, platform authorization, approve/reject, and reset issuance.

## Phase 2 — Login, demo cleanup, and logo consistency
- Verify and tighten Platform Owner login without changing its auth contract.
- Move required account fixtures to test-only support and remove demo login/seed/presentation artifacts.
- Correct stretched logo instances and audit asset references before any deletion.

## Phase 3 — Documentation and repository cleanup
- Update README, STATE, and final report to match implementation.
- Remove only reference-proven obsolete files and document each deletion.

## Phase 4 — Verification and handoff
- Run focused and complete Maven tests, configured MySQL checks, frontend checks, E2E scripts, startup and route/asset checks.
- Inspect requested screenshots and full diff/status; do not stage, commit, or push.
