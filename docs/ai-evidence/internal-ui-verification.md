# Internal UI and workflow completion — 2026-11-17

## Scope and authorization

Continuation of the user-supplied SmartRent transcript. Authorized work: apply the
installed project Impeccable skill, finish the six internal workflows, prioritize
landlord desktop use with usable mobile screens, and preserve an empty local business
database. The user selected payment reminders seven days before, on and after due date.

Checkout `/home/atuna/SmartRent`, branch `codex/internal-baseline`, unchanged base/HEAD
`1bb81bf83d897f0b7d315b4a25bba6be964989c4`. Extensive existing uncommitted work was
preserved. This continuation primarily fixes receipt form state, adds browser and
settlement tests, isolates journey-test media, documents the design and current APIs,
and verifies/restarts the existing local application. It does not claim all inherited
changes originated in this continuation. No other agent wrote this checkout.
No commit, push, merge, hosted CI, production migration or deployment was performed.

## Implemented behavior and review

The resumed implementation covers room overview, landlord provisioning, contract
residents/capacity/payment-day/terms, monthly utility snapshots → invoice drafts,
itemized receipts, manual maintenance/history/authorized media and internal reminders.
The current API additions and remaining boundaries are listed in
[internal baseline](../internal-baseline.md).

Review found that confirmed partial receipts left earlier allocations in component
state. A second receipt could resend a fully paid item. `InvoiceDetails` now clears
allocations and rotates the receipt key only after the write succeeds. A failed write
preserves values and its key, allowing an unchanged retry without another receipt.
Browser scenarios demonstrate rent paid first, then water, leaving only 350,000 VND
of electricity outstanding. Backend tests separately prove idempotency, authorization,
overpayment rejection, ledger updates and receipt reversal with actual PostgreSQL.

Added a settlement journey: tenants/unrelated owners cannot terminate; unpaid invoices
block termination; clearing debt still blocks while an agreed/held deposit remains;
resolving the deposit allows termination. Denied transitions leave the contract active.
Journey media now uses a JUnit temporary directory rather than the checkout upload
folder. Three identifiable synthetic three-byte image fixtures from earlier test runs
were archived into the new backup, preserving unrelated files.

Security/architecture review covered public/AI endpoint denial, authenticated ownership
on media/history/residents/invoices, DTO fields, public utility/payment integration,
existing migration preservation, and test isolation. No new provider, role, stack or
lifecycle enum was introduced in this continuation. This is an in-thread review;
no independent review or product sign-off is claimed.

## Fresh checks

All commands ran in this checkout with the existing dependencies and JDK 21 at
`.local/toolchains/jdk-21.0.12.1+1`. Backend tests use PostgreSQL 17.11 Testcontainers.

| Command/check | Final result |
|---|---|
| `JAVA_HOME=<existing JDK21> backend/mvnw -q -f backend/pom.xml test` | PASS: 146 tests, 0 failures/errors/skips |
| Same Maven command with `-Dtest=BackendJourneyTests test` after adding temporary media isolation | PASS: all 21 journey tests; final aggregate remains 146 tests |
| Same Maven command with `-DskipTests package` | PASS; jar rebuilt and used by local restart (subsequent backend edits are test-only) |
| `npm run build --prefix frontend` | PASS: TypeScript/Vite production build after receipt fix |
| `npm run test:run --prefix frontend` | PASS: 51 tests in 16 files |
| `npm run lint --prefix frontend` | PASS exit 0: no errors; one existing dependency warning in retired `MeterReadingModal.tsx` |
| From frontend: `npx playwright test internal-ui.spec.ts visual-qa.spec.ts` | PASS: 5 Chromium tests; synthetic API fixtures, isolated from local DB |
| From frontend: `npx playwright test internal-baseline.spec.ts` with private credential runner and `PLAYWRIGHT_BASE_URL=http://127.0.0.1:5173` | PASS: 2 tests, real backend authentication and empty internal screens |
| `.agents/skills/impeccable/scripts/impeccable detect --json --changed` | PASS: `[]`, no mechanical findings; run once |
| `git diff --check` | PASS |
| Backend health after restart | PASS: `/actuator/health` returns `{"status":"UP"}` |
| Local DB inspection, all public business tables | PASS: all empty; one user; 25 successful migrations, maximum version 25 |

The 5 fixture browser tests cover desktop 1440px, tablet 768px and phone 390px empty
workflows/navigation; populated monthly utility/invoice/receipt scenarios at desktop
and phone; error/retry input retention; focus containment, Escape and focus return;
absence of page errors and document overflow. Empty screens cover dashboard, rooms,
properties, tenants, contracts, utilities, ledger, maintenance and notifications.
Inspected rendered desktop dashboard/utilities/contracts, phone dashboard/tenant/receipt
and tablet utilities captures. The detector result does not replace visual inspection.

## Iterations and runtime

Initial browser fixtures used an exact required-field label that omitted its required
marker and an outdated room heading. Corrected the test selectors/expected current
heading and reran successfully. The first real browser attempt used preview origin
4173, which the existing local CORS configuration rejects. Reran against authorized
Vite origin 5173 without widening CORS. Generated login failure artifacts were removed;
credentials/tokens are not part of this report.

Before applying local V22–V25, created a custom PostgreSQL dump and verified its table
of contents with `pg_restore --list`. Backup directory:
`/home/atuna/SmartRent-backups/ui-resume-20261117-164949/` (0700).
Retained the original earlier reset/source backups. Restore drill NOT RUN.
Restarted the backend with its existing private runtime settings, with development
accounts/assignments and Gemini disabled. Flyway applied exactly four new migrations.
Business data was not populated or reset again.

Logs: `/tmp/smartrent-resume-{backend,journeys-final,settlement,package,build,vitest,lint,browser,real-browser}.log`.
Detector: `/tmp/smartrent-resume-design-detect.json`.
Visual evidence: ignored `.local/design-after/` and `frontend/test-results/`.
Design conventions: [DESIGN.md](../../DESIGN.md).

## Remaining limits

Human acceptance is pending. This iteration does not establish hosted/production
readiness or full historical E2E coverage. Older marketplace/registration/AI specs
remain outside the selected suite. Browser populated workflows use fixtures; actual
business/security/database semantics are tested by JUnit/Testcontainers. The real
local browser checks use empty data and the retained owner only. No populated real
local tenant browser journey was run. Browser coverage is Chromium only; full assistive
technology/contrast certification was not performed. Roommates are recorded residents,
not independently provisioned users. Existing contract confirmation/handover enums and
policy gates remain intact. Scheduler/events provide internal notifications without a
durable delivery guarantee. Live AI and external messaging were not run.
