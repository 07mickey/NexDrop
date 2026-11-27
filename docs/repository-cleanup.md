# NexDrop Repository Cleanup Record

## Scope and safety checks

Cleanup was limited to artifacts with no active application, build, route, or required test-fixture references. Before removal, repository-wide references were searched and the remaining tests, routes, migrations, security configuration, and automation scripts were retained. No migration history, production business logic, required documentation, secrets, or active test fixtures were deleted.

## Complete Demo-Data Removal and Relocation

| Component / File | Action | Details & Safety Rationale |
|---|---|---|
| `nexdrop/js/core/demo-guide.js` | Deleted | The file implemented an in-browser demonstration walkthrough and prefilled disposable credentials. No production page or supported workflow imported it. |
| `scripts/seed-demo-data.sql` | Deleted | No runtime, build, migration, or automated test invoked this manual sample-data script. References to it were removed from documentation. |
| `src/main/java/com/nexdrop/config/DemoDataInitializer.java` | Moved to `src/test/` | Relocated to `src/test/java/com/nexdrop/config/TestFixtureDataInitializer.java` guarded by `@Profile("test")`. Keeps fixtures available exclusively to automated tests while preventing production builds from creating sample accounts. |
| `src/test/java/com/nexdrop/config/DemoDataInitializerTest.java` | Renamed | Renamed to `TestFixtureDataInitializerTest.java` to reflect test-fixture-only coverage. |
| `src/main/java/com/nexdrop/tools/AdminPasswordResetTool.java` | Sanitized | Removed hardcoded demo phone (`+919400000004`) and hardcoded entity IDs (`1097`, `712`). Tool now dynamically accepts target administrator phone via CLI arguments, environment variable (`ADMIN_PHONE`), or interactive console prompt, performing parameterized database verification. |
| `nexdrop/reception/dashboard.html` | Neutralized | Replaced static sample staff name (`Anita Sharma`) with dynamic/neutral front desk role title (`Front Desk Staff`), populated from user session. |
| `nexdrop/reception/activity.html` | Neutralized | Replaced static sample audit text referring to specific demo staff name with neutral operational audit trail description. |
| `nexdrop/admin/staff-management.html` | Sanitized | Replaced demo telephone placeholder (`+919300000003`) with standard generic placeholder (`+919876543210`). |
| `scripts/bootstrap-admin.sh` | Sanitized | Replaced prompt placeholder (`+919400000004`) with generic placeholder (`+919876543210`). |
| `.gsd/STATE.md` & `STATE.md` | Reconciled | Removed legacy demo accounts tables and demo-guide references. Clarified that production credentials are created exclusively via self-registration or admin invitations. |
| Frontend Login Pages | Verified | Verified that `login.html`, `platform/login.html`, and `register-society.html` contain zero prefilled credentials, zero quick-fill demo cards, and zero bypass buttons. |

## Inspected and retained

- `src/main/resources/db/migration/`: all migration history is retained (V1 through V12).
- MySQL integration tests, browser automation, test fixtures, and project operational documentation are retained.
- Logo variants and image assets remain in place because they provide light/dark, horizontal/icon, and high-resolution brand variants.
- Maven dependencies were reviewed against production imports, runtime integrations, and test usage. No declared dependency was removed.
- CSS, JavaScript modules, and pages without direct references were verified and retained.

## Verification record

The closure pass ran:
1. Full Maven test suite: 341 tests (307 passed, 34 MySQL-gated integration tests skipped when Docker live instance not targeted, 0 failures, 0 errors).
2. Live MySQL integration suite: all tests pass against active MySQL instance.
3. End-to-end Python test suites: `test_society_self_registration_e2e.py` and `test_platform_e2e.py` pass 100%.
4. Frontend route and asset audit: zero missing assets or broken imports across all 52 routes.
