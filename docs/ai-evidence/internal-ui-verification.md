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

## 2026-12-05 — MoMo palette refinement

- Authorization: owner requested a lighter, clear pink appearance, then supplied
  https://momopartners.m-n.associates/mau-sac/bang-mau-momo/ and requested its palette.
  Read the published page in the browser; exact pinks: `#FFEFF4`, `#FEC8DC`,
  `#FF9DBE`, `#F95396`, `#A50064`. SmartRent naming and layout are retained.
- Branch/base: `feat/momo-color-palette`, based on main
  `e4083d4712f3e6ab6036ddb98a0234fed7ca2a26`; origin/main matched before branching.
  Pre-existing untracked `.codex/` from the authorized skill update is preserved.
- Tool: Impeccable 4.13.2, colorize guidance. Owner feedback changed the earlier
  dark magenta proposal into white surfaces and light pink action fills. Dark
  pink is reserved for links, icons and focus. Light actions use black text;
  corrected the login/register building icon after inspecting the first render.
- Changes: shared theme, focus/caret/selection, buttons, solid selected controls,
  auth brand icons, assistant message foregrounds and invoice category colors.
  PRODUCT.md and DESIGN.md record the selected palette. No business logic,
  API, provider, schema or retained data changes.
- Verification: `npm run test:run` from frontend PASS (99 tests / 23 files);
  `npm run build` PASS after final edits; `npm run lint` PASS exit 0 with one
  pre-existing hooks dependency warning in MeterReadingModal.tsx:43.
  `npm run test:e2e -- tests/e2e/contextual-ai.spec.ts` PASS after final build
  (6 Chromium tests, synthetic APIs/provider). Covers both roles, explicit sends,
  error/manual fallback and widths 1440/768/390/320. Not a live AI quality result.
- Additional legacy suite attempted: combined auth-journey/contextual-ai run had
  7 passes and 2 failures. auth-journey.spec.ts still expects public `/tim-phong`
  as the home redirect and a `Chủ trọ mẫu` button. Current home redirects to login,
  and the supplied-account login has no demo-account button, including at the
  base revision. Tests were not rewritten to change unrelated product behavior.
- Selected text contrast, calculated with WCAG relative luminance: black on
  light action / hover / pressed fills 14.51 / 10.82 / 6.71:1; dark pink on white
  7.54:1; muted text on white 5.37:1; green success on pale green 5.57:1. The
  initial teal-on-teal choice measured 4.49:1 and was replaced with the official
  green pair before the final build. This is not a full accessibility audit.
- Impeccable detector: `detect --json --changed` returned `[]`; `git diff --check`
  PASS. Inspected real login captures at 1440x1000 and 390x844 and synthetic
  AI result captures. Evidence: ignored `.local/momo-palette/` and
  `frontend/test-results/`; screenshots contain no real account data.
- Runtime: started source Vite at http://127.0.0.1:5173; backend lifecycle was
  not changed. No commit, push, merge or deployment performed for this task.

### 2026-12-05 — Owner-selected “Hồng sen nhẹ” revision

The owner subsequently supplied the earlier “Hồng sen nhẹ” image and explicitly
preferred that treatment over the light pink action fills. This supersedes the
palette selection above. Implemented its exact primary `#A50064`, hover `#870052`,
selection `#FFF0F7`, canvas `#FCFAFB`, ink `#251B23`, border `#EADDE5`; white cards
and white action text. Pressed actions use `#700044`. Status foregrounds/backgrounds
also follow the selected image. Wordmark and AI panel headings use dark pink;
body text, amounts and AI-generated prose remain dark. Existing layout, controls,
authorization and business logic are preserved. PRODUCT.md and DESIGN.md updated.

Fresh checks after this revision: frontend build PASS; Vitest 99/99 PASS; lint
exit 0 with the same existing MeterReadingModal.tsx warning; contextual-ai E2E
6/6 PASS with synthetic APIs/provider; Impeccable detector returned `[]`;
`git diff --check` PASS. Selected text contrast: white on primary 7.54:1,
hover 9.76:1, pressed 11.85:1; muted on white 5.46:1; status pairs 4.90–5.21:1.
No new tests were added for this color-only refinement. The legacy auth suite
failures recorded above remain outside scope and were not rerun.

Visual refinement caught stale Tailwind colors in the already-running Vite
process despite correct production CSS. Restarted only that task-started frontend
process, then asserted the rendered primary action background `rgb(165, 0, 100)`
and white foreground. Recaptured dashboard and invoice AI desktop/mobile with
synthetic fixtures: `.local/hong-sen-reference/`. Inspected those final captures;
no page errors or mobile horizontal overflow. Backend/data lifecycle unchanged.
Branch remains `feat/momo-color-palette`; no commit/push/merge/deploy performed.

### 2026-12-05 — MoMo typefaces requested by owner

- Request/source: owner supplied
  https://momopartners.m-n.associates/phong-chu/phong-chu-momo/ and asked to use
  its fonts. Read the published guide: Trust Sans for long/small content, Trust
  Display for headings. The branded download is a request form; no form or
  personal information was submitted. Used public Google Fonts OFL releases.
- Branch/base unchanged: `feat/momo-color-palette` /
  `e4083d4712f3e6ab6036ddb98a0234fed7ca2a26`. Preserved the prior palette edits
  and pre-existing `.codex/`. No backend, schema, credentials or business changes.
- Impeccable typeset: assessed body/control/data roles, h1/h2 headings and small
  subheadings. Preserved the existing rem scale, prose measure and spacing.
  Mechanical type scan before/after returned `[]`; source assessment separately
  caught unavailable Display weights and old negative heading tracking.
- Implementation: self-host full Vietnamese Trust Sans variable 200–800 and
  Trust Display Regular 400, combined 256352 font bytes. Included both original
  SIL OFL notices and source/hash README under `frontend/public/fonts/momo/`.
  Replaced the external Google stylesheet with local preloads and swap loading.
  Body/controls/small headings use Sans; h1/h2 and wordmark use Display. Removed
  heading weight/tracking utilities that would request false Display bold.
  Contract/receipt print headings retain Sans. Updated PRODUCT.md and DESIGN.md.
- Fresh checks on final application code: `npm run build` PASS;
  `npm run test:run` PASS 99/99 tests in 23 files; `npm run lint` exit 0, with
  the same existing MeterReadingModal.tsx:43 warning. Chromium contextual-ai
  E2E PASS 6/6 using synthetic APIs/provider, both roles, manual sends, fallback
  and narrow screens. No new committed tests for this font-only refinement.
- Source runtime initially retained the old Tailwind config and failed to resolve
  font-display. Restarted only the frontend Vite process started for this task;
  the source app now renders the new fonts at http://127.0.0.1:5173.
- Render evidence: ignored `.local/momo-typography/` contains reproducible capture
  and delivery scripts, dashboard desktop, invoice AI desktop/mobile and 200%
  CSS-zoom captures, plus real unauthenticated login and font-blocked fallback.
  Inspected final captures. No horizontal overflow at 320/390/768/1440 widths or
  the CSS-zoom probe, no page errors in the synthetic journey. This is Chromium
  evidence, not native Firefox or browser-native zoom certification.
- Chromium platform-font inspection confirms the actual bundled Sans at
  400/600/700 and Display at 400 render all 90 Vietnamese U+1EA0–U+1EF9 letters,
  Đ/đ, shaped vowels, digits and đồng without fallback. Confirmed heading family,
  weight 400, normal tracking and both font resource byte sizes. No Google Fonts
  requests. Blocking both font files leaves the login controls visible, focusable
  and usable at 390px; no real login was submitted.
- Font limitations discovered by rendering: tabular-nums does not yield equal
  digit widths in these original fonts (24px digits measured 10–17px). Preserved
  the requested brand shapes and existing right alignment; corrected design
  documentation rather than claim equal-width digits. Superscript ²/³ uses the
  normal system sans fallback; these two glyphs are absent from the originals.
  Full print pagination, non-Chromium browsers, backend and live AI were not run.
  The unrelated legacy auth E2E failures recorded above remain out of scope.
- No commit, push, merge or deployment for this task.

### 2026-12-05 — Pre-merge verification and explicit publication approval

The owner then requested: “commit lên và push merge vô main”. This authorizes
committing, pushing the task branch and merging into main. No deployment is
included. Fetched origin and verified the task base and origin/main were both
`e4083d4712f3e6ab6036ddb98a0234fed7ca2a26` (0/0 divergence).

Separated palette and typography for review without overwriting the working
files. Palette commit: `bff2183` (`feat(ui): apply owner-selected MoMo pink palette`).
Its staged snapshot was independently exported and `npm run build` passed. The
remaining typography commit contains the self-hosted fonts, licenses, heading
roles and their documentation. Local `.codex/hooks.json` and ignored runtime,
test artifacts and screenshots are excluded from both commits.

Fresh final-state frontend checks before publication: `npm run build` PASS;
`npm run test:run` PASS 99/99 in 23 files; `npm run lint` exit 0 with the existing
MeterReadingModal.tsx:43 warning; `npm run test:e2e -- tests/e2e/contextual-ai.spec.ts`
PASS 6/6 using synthetic API/provider fixtures. Staged whitespace and limited
added-text credential-pattern checks passed. Backend, live AI and the unrelated
legacy auth E2E suite were not rerun. The next publication steps are remote
conflict/ref verification, branch push and an explicitly approved merge to main.
