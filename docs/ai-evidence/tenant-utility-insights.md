# Tenant utility insights — implementation and verification

Date: 29 November 2026 (Asia/Ho_Chi_Minh).
Task: TENANT-UTILITY-INSIGHTS-2026-11-29, implemented locally; live-provider quality gate remains open.
Branch: `codex/tenant-utility-insights`.
Base: `0974ef4d747f941214e5c4198414aa093b15c5bb`.
Contract: [Tenant utility insights API](../../design/api/tenant-utility-insights-api.md).

## Authorization and accepted behavior

The owner explicitly requested implementation of the approved plan in this chat: tenant personal analysis, 50% threshold, automatic durable in-app notification at invoice issue, and Gemini explanation on click. No personal budget feature, public marketplace, automatic financial action, provider/model change, push/merge or deployment is included. Current AGENTS.md permits authorized real-data context through the backend; this verification used synthetic fixtures exclusively.

The starting checkout contained 42 modified tracked files from Java warning cleanup. Their pre-feature diff was saved locally and reconstructed for comparison. Thirty-seven files remain byte-identical to that snapshot; five were extended for this feature (InvoiceService, JpaUtilityAdapter, BackendJourneyTests and the two migration expectation tests). All original lines are retained, except the two deliberate expected-current-migration updates from 29 to 30. No pre-existing correction was discarded. No prior migration or retained database was changed.

## Implemented result

- Dashboard utility card; mobile tenant detail page with contract/period selection, separate kWh/m³/cost charts, rate changes, rent/other fees, data-quality messages and invoice links.
- Backend owns quantities, valid observation intervals, three-period weighted daily baseline and exact inclusive 50% decision. Missing/void/draft periods, partial tenancy, zero baseline and invalid dates are handled explicitly. A display value rounding to 50% does not turn a below-threshold value into an alert.
- Authorized bounded public Payment/Utility query services feed Analytics. Analytics never depends on Assistant; the AI endpoint belongs to Assistant. Controllers never read repositories. Provider calls occur after the snapshot transaction closes.
- Synchronous invoice-issued event persists one deduplicated utility notice in the issuing transaction; rollback removes both issue and alert. SSE signals only newly stored alerts after commit. Backdated issue evaluates that invoice's own period. V30 extends the current notification type constraint and reuses its existing unique dedup key.
- Validated structured AI advice has bounded text/list fields and authorized period references. Incomplete source data forces the missing-information flag. No IDs, personal text, contact information, receipts or transaction references are sent in this use case.
- Static checks and all statistics remain usable if Gemini fails. Maintenance navigation opens an editable, authorized draft; neither navigation nor AI preview submits a request. The landlord UI now accepts the actual observation date and describes the existing calendar-day rent rule correctly.

## Fresh verification

| Check | Result | Evidence |
| --- | --- | --- |
| `JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./mvnw clean verify` in backend | PASS | 197 discovered; 195 passed, 2 explicit live-provider tests skipped; 0 failures/errors. Build completed 23:19:18 +07. Full log `/tmp/smartrent-utility-backend-final.log`. |
| `npm run typecheck` | PASS | Final TypeScript source, including lazy page and typed API. |
| `npm run lint` | PASS with existing warning | 0 errors; existing `MeterReadingModal.tsx:43` hook dependency warning remains. |
| `npm run test:run` | PASS | 65 tests across 19 files, including 6 new tenant insights behavior tests. |
| `npm run build` | PASS | Vite build and TypeScript; new detail page is a separate lazy chunk. |
| `npx playwright test --config playwright.utility.config.ts` | PASS | One real HTTP two-role journey, against a freshly compiled backend and separate PostgreSQL Testcontainer; no HTTP mocks. Final run 9.3s (10.9s overall). |
| `git diff --check` plus untracked text whitespace scan | PASS | Tracked diff and new source/docs checked separately. |
| Existing-work preservation | PASS | All 42 pre-existing changed files compared with the reconstructed pre-feature snapshot. |
| One opt-in live Gemini utility-advice call | FAIL: provider HTTP 503 | `gemma-4-26b-a4b-it` via existing configured credentials; synthetic numeric context, one attempt, no retries/fallback. No valid answer received, so explanation quality is NOT verified. `/tmp/smartrent-utility-live.log`. |

Backend coverage includes exact/below/above threshold, varying month lengths, rate-only increase, missing interval/history, partial tenancy, zero baseline, invalid observations, draft/void isolation, financial adjustments without changed consumption, wrong tenant and landlord denial, atomic rollback, duplicate notices, structured provider parsing, unauthorized evidence references, minimized context, provider failure and caller rate limits. Existing adapter checks also cover transport deadlines and bounded responses.

The browser journey provisions synthetic fixtures and seeds only the comparison history through API. The affected current reading, observation date, invoice creation and issue use UI. A mobile tenant sees exactly one persisted warning, opens the linked contract/period, checks usage charts, invokes the disabled-provider fallback, and opens a maintenance draft without creating a request. Invoice total and paid amount remain unchanged; re-reading notifications through HTTP confirms a single stored notice.

## Visual evidence

Synthetic data only; no real tenant information or credentials appear in these images.

- [Tenant mobile summary](screenshots/tenant-utility-insights/mobile.png)
- [AI fallback and usage chart](screenshots/tenant-utility-insights/ai-fallback.png)
- [Landlord issued invoice](screenshots/tenant-utility-insights/landlord-invoice.png)

## AI development evidence and handoff

Context → the approved tenant-insights plan and existing utility/invoice/notification/AI boundaries were inspected. Prompt → implement the exact 50%/three-period policy, tenant isolation, durable issue-time alert and explicit AI preview while preserving 42 dirty files. AI output → the feature diff and API contract in this branch. Review/refinement → separated Analytics/Assistant controller dependencies, excluded unmeasured/partial history, used exact threshold arithmetic, corrected near-boundary display, added actual observation dates and preserved manual fallback. Verification → fresh commands and observed results above. Human review → the owner approved the plan; final implementation has not yet received a separate human code review. No historical approval or quality measurement is inferred.

The normal running retained-data backend was not restarted and V30 was not applied to it. The opt-in browser harness used `smartrent_utility_synthetic` and isolated media/config paths; its test runtime is stopped after acceptance. Local implementation and deterministic verification are complete. Live Vietnamese explanation quality remains unverified after the actual HTTP 503 result. Commit/push/merge, production migration and deployment were not performed.

## Publication authorization

After the implementation checks above, the owner explicitly authorized pushing and merging into `main`: “giờ cứ push rồi merge dô main trước rồi tính tiếp”. The publication includes the preserved Java warning cleanup and this feature. Deployment, production migration and credential changes remain outside scope. The fresh pre-publication fetch confirmed `origin/main` at the recorded base; Git whitespace and publication-path credential-signature scans passed. GitHub PR and merge results are recorded in the task handoff.

## Local runtime repair — 3 December 2026

Task: fix the tenant statistics load failure shown in the owner's screenshot.
Branch `fix/utility-insights-runtime`, base `0d36ccb2c43d6c425ee6bd3c3e44b414d491569a`.
The existing untracked Gemini availability report was preserved.

The frontend and source included the feature, but the local launcher still ran
the 17 November `.local/runtime/smartrent-real-ai-backend.jar`. Inspection of that
archive found neither UtilityInsightsController nor V30. Authenticated requests
for two tenants' own contracts returned HTTP 404. This was a stale runtime, not a
permission or provider failure.

Added `scripts/start-real-ai.py`: reject an occupied backend port, package the
current checkout offline with its configured JDK21, fail on build error, then run
the resulting target JAR with the existing private runtime configuration. The
ignored old launcher now delegates to it; the runbook uses the tracked launcher.
The old runtime JAR remains available. No credentials, model, seed settings or
business rules were changed.

Verification on this revision:

- `JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./mvnw -o verify`: PASS, 197 tests,
  195 passed and 2 explicit provider checks skipped; no failures/errors.
- `npm run test:run -- src/tests/unit/utility-insights.test.tsx`: PASS, 6 tests.
- `python3 -m py_compile scripts/start-real-ai.py`: PASS. Both launcher entry
  points refuse to start while the backend port is occupied. The tracked launcher
  successfully packaged and started the current backend.
- Retained local runtime: health 200; three own-contract statistics reads 200,
  including empty issued history; anonymous 401, other tenant 404, landlord 403,
  invalid month limit 400. Real data mode and enabled AI configuration preserved.
- Browser: signed in with the affected local tenant and opened statistics through
  navigation; the month selector, electricity/water values and all three charts
  rendered. No provider call was made. Live AI quality was not retested.
- Local Flyway advanced V29 to V30. Counts before and after remained 5 users,
  5 contracts, 3 invoices and 81 notifications; no business records were added.
- Operational exception: the maintenance command waited for the old PID to
  disappear, but it was a zombie after graceful shutdown. Its backup step stopped,
  while the following shell command still started the new backend. Consequently
  the verified database backup was taken **after** V30, not before it. This was
  disclosed to the owner. The post-upgrade dump in ignored `.local/backups/` was
  checked with `pg_restore --list` and SHA-256. V30 only expands the allowed
  notification types; prior migrations were not edited.

The owner requested the fix; final human code review is pending. No commit, push,
merge or production deployment was performed in this repair.

## Invoice report presentation — 3 December 2026

The owner supplied a mobile bill-report reference and explicitly selected the
whole invoice (rent, electricity, water, other fees). This follow-up keeps the
runtime-repair branch/base and preserves its existing changes and untracked report.
The frontend now adds month navigation, a billed-cost summary, exact previous-month
comparison, four-category doughnut/legend, and six-month selectable column chart.
The API contract records the presentation update; endpoints, backend policies,
database, dependencies and AI provider configuration were unchanged in this step.

Refinement and review: missing calendar months remain unknown; the six-month total
reports invoice coverage; zero/negative previous totals have no fabricated percent;
negative adjustments remain in amounts and totals and suppress invalid shares.
The UI distinguishes billed amounts from received payments and cost changes from
consumption alerts. The old consumption views, maintenance navigation and explicit
AI fallback remain. A duplicate accessible label found by the existing tests was
corrected; currency assertions normalize non-breaking spaces in formatted VND.

Fresh checks on the final UI revision:

- `npm run build`: PASS, including TypeScript. The report stays in the existing
  lazy utility-page chunk; no chart library or other dependency was added.
- `npm run test:run`: PASS, 71 tests across 20 files. Six new financial-display
  tests cover four-category totals, exact previous-month comparison, missing
  periods, zero baseline, negative category adjustment, six-calendar-month scope,
  chart selection and year-boundary navigation. Existing six utility tests pass,
  including advice reset, no automatic provider call and manual fallback.
- `npm run lint`: PASS with 0 errors and the existing MeterReadingModal hook
  dependency warning. `git diff --check`: PASS. Impeccable detector: no findings.
- Live browser on the affected tenant: four categories and the only existing
  issued month render; opening monthly detail shows missing months explicitly;
  clicking the available chart column updates the selected period in the URL.
  Mobile and desktop layouts were inspected, main content had no horizontal
  overflow, and captured browser error logs were empty. Temporary viewport changes
  were reset. Screenshot is local-only at `/tmp/smartrent-invoice-report-desktop.png`.
- Browser limitations: retained data has only one issued period, so switching
  between different issued months is verified by deterministic component tests;
  no retained history was fabricated. Dedicated Playwright CLI E2E and backend
  suites were not rerun for this frontend-only change. No live provider call.

Context: owner's image and existing authorized monthly API. Prompt: match that
report structure using all invoice categories. Output: the report component,
page integration, six tests and contract update. Human review: owner confirmed
category scope; final visual/code acceptance remains pending. No commit/push,
merge or production deployment was performed.
