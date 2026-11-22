# Internal baseline — execution evidence 2026-11-17

Historical scope-reset report. For the subsequent UI/workflow implementation and
current V25 runtime checks, see [internal-ui-verification](internal-ui-verification.md).

## Context, authorization and branch

User reported scope drift and requested returning to the supplied internal-rental
requirements, removing local data while stabilizing. Subsequent instruction asked
for operational reference from https://phanmemnhatro.com/; findings are recorded in
`../simple-house-reference.md`, with proposals distinguished from implemented work.

Base: `1bb81bf83d897f0b7d315b4a25bba6be964989c4`; starting branch
`codex/fix-main-startup`; current branch `codex/internal-baseline` at the same HEAD.
The checkout already had extensive tracked/untracked changes. A source archive,
binary working-tree diff and database backups were captured before changes.
No reset of Git history, commit, push, merge, deployment or production migration.
One agent wrote this checkout; no delegated review is claimed.

## Output and refinement

- Removed public registration/catalogue/enquiries/Assistant routes and demo login helpers.
- Denied marketplace, intake-code, registration/reset-token and AI HTTP operations
  in Spring Security, including authenticated callers. Retired marketplace and Assistant
  controllers from component scanning; their source remains for historical reference.
- Added landlord-issued TENANT account/profile onboarding through public identity
  and tenant use cases, with a shared transaction and DTO allowlist.
- Unified visible billing on the itemized ledger; old billing UI routes redirect.
  Utility reading remains reachable separately. Dashboard totals use the itemized ledger.
- Made tenant maintenance submission manual and removed AI preview/classify controls.
- Stopped backend; dumped DB again; truncated business tables and deleted other users
  transactionally. Kept one technical owner and 21 Flyway history entries.
- Archived uploads and ignored demo/import/access data outside the running checkout.
  Disabled development reseeding/assignments and live Gemini in local runtime/config.
- Recorded the supplied requirements and current authority in roadmap/decision/backlog
  entry points. Prior decisions remain historical, with no fabricated policy sign-offs.

Initial frontend tests still expected sample-login buttons and AI preview; updated
those tests to the new behavior. Removed retired public-intake HTTP journey cases;
preserved internal billing/security/business cases. Initial browser run used an exact
label without the required-field marker; corrected the selector and reran successfully.
Human acceptance of the final implementation is pending; do not invent review approval.

## Fresh verification

| Check | Result |
|---|---|
| `JAVA_HOME=<existing JDK21> backend/mvnw -f backend/pom.xml test` | PASS: 141 tests, 0 failures/errors/skips; real PostgreSQL Testcontainers, migrations and affected business/security journeys |
| `JAVA_HOME=<existing JDK21> backend/mvnw -f backend/pom.xml -DskipTests package` | PASS; runnable jar built |
| `npm run build --prefix frontend` | PASS: TypeScript and Vite production build |
| `npm run test:run --prefix frontend` | PASS: 51 tests in 16 files |
| `npm run lint --prefix frontend` | PASS exit 0; 1 existing hook-dependency warning in `MeterReadingModal.tsx`, 0 errors |
| `npx playwright test internal-baseline.spec.ts` | PASS: 2 Chromium tests; real Vite/backend owner login and empty screens, no mocked API |
| Backend restart / Flyway | PASS: schema 21 validated, no new migration, `/actuator/health` UP |
| Retained owner authentication | PASS with existing private credential; token/password not recorded here |
| Empty APIs | PASS: properties, tenant profiles, contracts, invoices, maintenance, notifications returned empty lists |
| Database state | PASS: 0 business rows, 1 technical owner, 21 migration records |
| `git diff --check` | PASS |
| Backup inspection | PASS: source archive created; custom PostgreSQL dump readable with `pg_restore --list`; restore drill NOT RUN |

Browser command used `PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173`; a private local
runner supplied `INTERNAL_OWNER_PASSWORD` from existing process credentials without
printing it. No sample business data was created in the retained local database.
Logs are in `/tmp/smartrent-internal-{backend-full,frontend-build,vitest,lint,playwright}.log`;
runtime log is `.local/logs/internal-backend.log`. Logs are local, not publication artifacts.

## Limits and next steps

This verifies scope reduction and the empty local baseline, not every requirement
in the supplied specification. Roommates/representative access, simplified contract
lifecycle, automated meter-to-invoice creation and notification timing need further
contract review and focused acceptance work; see `../internal-baseline.md`.
Full historical Playwright suite NOT RUN; several old specs still describe retired
public registration/catalogue/AI journeys and need separate consolidation.
Live AI, hosted CI, production readiness and deployment NOT RUN.
Data remains empty until explicit user acceptance and instruction to populate it.
