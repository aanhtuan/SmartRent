# Contextual AI — implementation and verification

Date: 3 December 2026. Branch: `feat/contextual-ai`; base: `0d36ccb2c43d6c425ee6bd3c3e44b414d491569a`.
Task: the owner's explicitly approved four-stage contextual AI implementation plan.
Authorization covers local implementation and verification, including synthetic AI
evaluation. It does not include push, merge, deployment, credential/model changes
or retained-data migrations.

## Context → implementation → review

The owner selected all four feature groups, entry points within each business
screen, and editable drafts with explicit sending. Inspection found the general
Assistant controller retired, contextual replies rendered from fixed intents,
invoice-ledger and utility snapshots available through public use cases, and a
shared WorkInbox derived from business state. The implementation extends those
paths without restoring the general Assistant or adding persistence.

The starting dirty files (including the invoice-spending report, runtime startup
fix, branch-naming instructions and Gemini availability notes) were preserved in
`/tmp/smartrent-contextual-ai-7oi9huxp` before creating the requested task branch.
Existing changes are not claimed as new contextual-AI work.

Implementation delivers shared ledger facts, checked fact references and source
citations; contextual explanation/draft fields; maintenance preview lifecycle
protection; a landlord-only top-twenty summary of the whole authorized inbox; and
contract/successor clause sources with proposal/application distinctions. The UI
keeps the original input and requires explicit send through the existing business
API. No Flyway migration or provider/model switch was added.

Review refinement caught and corrected an integration-test allocation that selected
the OTHER item by array position rather than the RENT item. The application correctly
kept excess collected amounts per item instead of offsetting another item's debt.
Tests now select the intended category and verify the ledger's actual rules.
Source review also added correct prior-invoice links and successor-contract quote
IDs, conservative rejection of confirmation text, and invalidation of slow previews.
Two further regression checks reproduced a result returning after switching away
and back, and a missing inbox version for changes beyond the first twenty. Both
were observed failing before their fixes. Scope changes now discard saved previews;
the paginated inbox carries a digest of its whole scoped source. Contract rent,
deposit and inclusive calendar-duration differences are computed by the backend,
with missing inputs left absent.
Invoice context also exposes exact preceding-month utility snapshots and backend
quantity/rate/measurement-day differences without changing the alert policy.
An authorized `ai-source` digest read covers the complete context, so updates to a
previous invoice or successor contract also invalidate previews. It never calls
the provider; the panel polls every fifteen seconds and waits for the initial
source version. Source-read failure hides the advice while preserving manual work.

## Acceptance coverage

| Area | Evidence |
|---|---|
| Invoice facts, missing month, zero prior total, negative adjustments | ContextualAiFactsTests and PostgreSQL RealDataAiAccessTests |
| Both authorized parties, cross-landlord/tenant denial before provider | RealDataAiAccessTests, ContextAssistantTests |
| Structured schema, invented refs/quotes, numeric claims, bounded provider calls | GeminiAdapterContractTests, ContextAssistantTests, ContextualAiFactsTests |
| Inbox complete counts vs top twenty; role denial; provider fallback | WorkInboxAssistantTests plus PostgreSQL HTTP integration |
| Contract successor sources and redaction boundaries | ContextAssistantTests |
| No eager AI call, explicit copy, input preservation, stale response, expiry/cooldown | contextual-ai.test.tsx |
| Both-role browser flows and maintenance apply without create | contextual-ai.spec.ts (explicit synthetic HTTP/provider fixtures) |

## Quality gate and limitations

A corpus of **100 synthetic evaluation candidates** is included: 25 invoice,
25 maintenance classification, 25 inbox and 25 contract cases. They contain candidate
expected outcomes and are marked `AGENT_REVIEWED_PENDING_OWNER_SEMANTIC_REVIEW`.
They are not represented as owner-reviewed labels or as 100 successful live cases.

One opt-in synthetic contextual smoke request was run through the pinned adapter
and gateway. It timed out at the existing ten-second deadline. The runner recorded
`PROVIDER_UNAVAILABLE` and stopped, without retries or model fallback. The sanitized
[smoke result](contextual-ai-live-smoke.json) contains no credentials or tenant data.
This run does not establish live semantic quality or classification accuracy.
The 90% classification target remains unverified.

To run the evaluation after provider recovery, configure credentials outside Git
and use JDK 21 in `backend`:

```sh
SMARTRENT_CONTEXTUAL_LIVE_EVAL=1 ./mvnw -Dtest=ContextualAiLiveEvaluationTests test
```

The default is the full 100-case run, paced through the existing caller limit.
`SMARTRENT_CONTEXTUAL_EVAL_LIMIT=1` selects a smoke case. Every case is attempted once;
provider or structural failure stops the run. Synthetic output is written to
`/tmp/smartrent-contextual-live-evaluation.json` for human review. Structural success
is deliberately labelled pending owner review, not semantic acceptance. No confidence
threshold or automatic business action is introduced.

General chat, OCR/images, automatic reminders from model output, production/hosted
verification and release publication remain outside this task. The existing
MeterReadingModal lint warning is unrelated. Browser screenshots use synthetic
fixtures, not retained users or live Gemini output.

## Final checks and local handoff

Final backend verification completed on 3 December 2026 at 19:47 +07:

| Check | Result |
|---|---|
| JDK 21 `backend/./mvnw -o verify` | PASS: 209 discovered, 206 passed, 0 failures/errors, 3 skipped |
| PostgreSQL Testcontainers | PASS within verify, including RealDataAiAccessTests and business journeys |
| Frontend `npm run test:run` | PASS: 78 tests across 21 files |
| Frontend `npm run build` | PASS: TypeScript and Vite production build |
| Frontend `npm run lint` | PASS with 0 errors; 1 pre-existing MeterReadingModal hook warning |
| `npm run test:e2e -- tests/e2e/contextual-ai.spec.ts` | PASS: 3 Chromium journeys using synthetic HTTP/provider fixtures |
| Mobile 390 px overflow and screenshot inspection | PASS: panel wraps without horizontal overflow |
| `git diff --check` | PASS |
| Live Gemini contextual smoke | BLOCKED: ten-second timeout, no retry |
| Full 100-case live quality evaluation and owner semantic review | NOT RUN / pending; no accuracy claim |

The three skipped tests are opt-in provider checks:
ContextualAiLiveEvaluationTests, GeminiLiveAvailabilityTests and UtilityAdviceLiveTests.
They are not counted as passing live tests. The separately run contextual smoke is
recorded above. Logs are `/tmp/contextual-final-{backend,vitest,build,lint,e2e}.log`.

The final E2E screenshot capture waits for the mobile sidebar transition before
checking layout. An intermediate capture test failed because it attempted to click
the off-screen close button; the test was corrected to use Escape and await the
sidebar's final position. No business implementation change was needed for that
test failure.

Synthetic UI evidence: [tenant panel](screenshots/contextual-ai/tenant.png),
[landlord panel](screenshots/contextual-ai/landlord.png),
[tenant mobile](screenshots/contextual-ai/tenant-mobile.png),
[landlord mobile](screenshots/contextual-ai/landlord-mobile.png).

The verified SmartRent backend process was stopped gracefully and started from the
current built JAR using the existing `scripts/start-real-ai.py`. Final local PID:
307381. `/actuator/health` returned HTTP 200 and `UP`; unauthenticated capabilities
and inbox-preview calls returned HTTP 401. The runtime JAR includes the new inbox
controller. JAR SHA-256:
`e4cdb74ef40917ad42a0443ff03f0f9418c64faa9867cd2aa1a8e31473de862e`.
The existing real-data mode, approvals, provider/model and retained database were
kept. No migration was added. The current in-app browser is at `/login`, so an
authenticated retained-user UI journey was not attempted; both-role authenticated
flows were verified separately with controlled fixtures/integration tests.

All initial unrelated dirty files were byte-compared to the backup and match.
UtilityInsightsPage is the intentional exception: the preserved report now has the
contextual invoice panel. Branch remains `feat/contextual-ai`, based on the SHA
recorded above. No commit, push, merge or deployment was performed.

Handoff status: all four application increments are implemented and locally checked.
Live semantic acceptance remains blocked on provider availability and the owner's
review of the 100-case candidate corpus; controlled-provider results do not satisfy
that gate. The conservative generated-text filter may reject useful wording and
does not prove semantic correctness of every sentence surrounding a valid fact.


## Follow-up: service-unavailable screenshot, 3 December 2026

The user's contract panel displayed the same generic invalid-result message for
UNAVAILABLE, INVALID and RATE_LIMITED. Current runtime logs recorded provider HTTP
503 and a separate TimeoutException. Configuration was checked against the running
process without exposing credentials. One minimal synthetic generateContent request
using the pinned model returned HTTP 503 / UNAVAILABLE with a high-demand message
in 0.66 seconds. No schema, contract data or tenant data was needed to reproduce it.
See [sanitized provider probe](contextual-ai-provider-availability.json).

The contextual case and work-inbox panels now distinguish those public states.
Unavailable-service wording does not claim an invalid model response. Failed drafts
remain hidden, source facts and typed questions remain available, and retry still
requires a user click. No provider/model/timeout/credential or backend behavior changed.

Verification: frontend 81 tests PASS, build PASS, lint 0 errors with the existing
MeterReadingModal warning, and 4 controlled-fixture Chromium journeys PASS. The new
journey checks unavailable wording, retained input/facts, no failed draft, no extra
provider request and no business send. Logs: `/tmp/smartrent-ai-status-{tests,build,lint,e2e}.log`.
[Synthetic unavailable-state screenshot](screenshots/contextual-ai/provider-unavailable.png).
Gemini generation remains unavailable in the live probe; no live-success claim.

## Follow-up: tenant room and visible AI suggestions, 3 December 2026

Task: automatically display an existing tenant's room and explain the maintenance
AI's role. Branch `feat/contextual-ai`, base `0d36ccb2c43d6c425ee6bd3c3e44b414d491569a`.
The form loads all pages of authorized ACTIVE contracts, deduplicates room IDs,
and shows the single room read-only with its authorized room code. Multiple rooms
require an explicit choice; the utility-report draft can still preselect its
validated room. Account-scoped queries and pending/error/empty eligibility states
prevent submission with an unresolved room. Room-code failure falls back to the
known contract reference; backend authorization remains authoritative.

The AI section describes classification, priority, summary and follow-up questions.
These suggestions are visible before explicit apply. Apply changes only category
and priority; description and business creation remain under the user's control.
Editing input discards old/late previews, and unavailable AI preserves manual input.

Verification: `npm run test:run` PASS (86 tests), `npm run build` PASS,
`npm run lint` PASS with 0 errors and the existing MeterReadingModal warning;
`npm run test:e2e -- tests/e2e/contextual-ai.spec.ts` PASS (5 Chromium journeys).
The maintenance journeys verify automatic room display, explicit multiple-room
selection, visible suggestions, no write on preview/apply, and no horizontal dialog
overflow at 390 px. Unit tests cover tenancy lookup failure/empty state, late preview,
AI unavailability and manual submission with the resolved room ID. Runtime Vite on
5173 serves the updated component. Backend tests were not rerun: no backend change.
Logs: `/tmp/smartrent-maintenance-room-{tests,build,lint,e2e}.log`.
[Synthetic maintenance UI evidence](screenshots/contextual-ai/maintenance-room-ai.png).

No new live provider call was made. Controlled fixtures do not establish live
Gemini availability or classification quality. Existing local work/runtime/data
were preserved; no commit, push, merge or deployment was performed.

## Follow-up: readable AI output with Impeccable, 3 December 2026

The owner requested consistent, clear output across all AI result surfaces and
explicitly chose Impeccable alone when UI UX Pro Max was unavailable. No skill was
installed. Impeccable context, harden/operate guidance and craft floor were applied
to the existing SmartRent typography, colors and controls. The old PRODUCT.md AI
restriction is historical; the current user/AGENTS authorization remains authoritative.
Branch remains `feat/contextual-ai`, base `0d36ccb2c43d6c425ee6bd3c3e44b414d491569a`.

Changes: a shared bounded presentation vocabulary for paragraphs, headings,
emphasis, lists, tables and code; common loading and failure states; mobile action
stacking and wrapping; separated AI interpretation, missing details, next checks,
backend facts, original quotations and an explicitly applied draft. The case,
work-inbox, maintenance, utility advice and benchmark-result surfaces use the shared
renderer. Long tables scroll inside a keyboard-accessible region. Original source
quotes and backend facts remain escaped verbatim. Facts/reference disclosures keep
supporting detail available without mixing it into the main explanation.

Provider HTML is read into an inert template and converted to text structure;
provider elements, attributes, scripts, assets and navigable URLs never enter the
mounted tree. Model Markdown links become labels; only existing backend-checked
reference links are navigable. Draft insertion copies readable text without HTML or
Markdown decoration; it never sends a message. No dependencies, provider/prompt,
API contract, business rule or database changes were made for this refinement.

Verification on the final application source:

- `npm run test:run`: PASS, 95 tests in 23 files. Includes HTML/script/image handling,
  preserved source quotes/numbers, plain draft insertion, structured lists/tables,
  and inbox click-only/manual-fallback checks.
- `npm run build`: PASS.
- `npm run lint`: PASS, 0 errors; only the existing MeterReadingModal hook warning.
  A concurrent initial lint run encountered Playwright removing test-results;
  rerunning after E2E completed passed without configuration changes.
- `npm run test:e2e -- tests/e2e/contextual-ai.spec.ts`: PASS, 6 Chromium journeys.
  Stress content was checked at 1440, 768, 390 and 320 px; page/panel stayed within
  width, tables remained readable, model assets were not requested, scripts did
  not execute, and draft copy produced no business write.
- Impeccable `detect --json --changed`: PASS, no findings (`[]`).
- `git diff --check`: PASS. Current Vite on 5173 serves the new result sections.

The desktop/narrow/table screenshots were visually reviewed together. Body text
uses the existing font at 16px with 28px line height, a bounded reading measure and
existing contrast-safe ink colors. The app scrolls inside main; full-content
screenshots use a taller capture viewport after interaction/width checks to avoid
ancestor clipping. These captures do not claim all content fits a phone viewport.

Evidence: [desktop case](screenshots/ai-readability/case-desktop.png),
[320 px stress](screenshots/ai-readability/stress-320.png),
[768 px stress](screenshots/ai-readability/stress-768.png),
[1440 px stress](screenshots/ai-readability/stress-1440.png).
Logs: `/tmp/smartrent-ai-readability-{tests,build,lint,e2e}.log` and detector JSON.
The checks use controlled provider/API fixtures, not live Gemini or Firefox.
Backend verification was not rerun because backend source did not change for this
task. Existing dirty work, real runtime/data and branch were preserved. No commit,
push, merge or deployment was performed.
