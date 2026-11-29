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
