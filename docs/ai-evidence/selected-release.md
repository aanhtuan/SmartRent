# Selected release — 10/12/2026

## Scope and authorization

Base: `main` / `28517ad83533cc72b5937b78d67ee108b28af485`. Task branch: `fix/repair-release`.
The owner approved option 1: publish and merge C06, C07, C08, C10, C13 and C15 with required dependencies. The original dirty checkout stays on `feat/technician-pilot`; extraction and all tests use a separate worktree. No deployment, retained database write, credential change, force-push or branch deletion is part of this task.

| Group | Delivered behavior | Verification coverage |
|---|---|---|
| C06 | Withdraw proposed/disputed checkout while preserving history; renewed contract requires both signatures before deposit-transfer consent; explicit handover eligibility/errors | Backend scoped/retry/race journeys; checkout, renewal and handover component tests |
| C07 | Inline deposit instructions/QR and tenant transfer report; landlord explicitly records received money | Deposit service and API tests, component tests, real rental browser journeys |
| C08 | Technician result includes immutable amount/receiving QR; landlord review, tenant acceptance, then landlord records a manual bank transfer | Three-role authorization, old acceptance cycles, concurrent/replayed confirmations, immutable receipt grants, private QR checks; real HTTP/browser journey |
| C10 | Normalize an empty latest meter response to null; allow initial readings while real fetch errors stay blocked | API unit tests and browser scenarios |
| C13 | Tenant repair tab, overview with collapsed details, retained disclosure input, larger desktop quick-view dialog | Mobile/desktop mocked journeys, real repair flows |
| C15 | Resolve legacy media by generated key within configured upload root; reject traversal/symlink | Media storage tests and existing QR/repair access journeys |

Required dependencies include the technician backend/UI (C03/C05), repair scheduling components used by the compact case (C12), Vietnam business-date/collection helpers, notification session lifecycle and disposable verification support. No statistics UI, Gemini behavior/model/retry changes, Docker packaging, agent hooks or tenant account-management endpoints/UI are included. Frontend dependency versions remain those of main. Tomcat alone advances from 10.1.61 to 10.1.62 after the extracted-tree synthetic run reproduced request-recycling errors and a graceful-shutdown timeout. The failed run log is retained locally, and an abrupt-disconnect regression is included.

V32/V34 implement technician/payment storage. V33 is included byte-for-byte to preserve the migration history already used by the owner's local runtime. Its schema is dormant here; account-management implementation is excluded. V1–V31 remain byte-identical. Do not rename or edit already applied migrations.

## Acceptance and review

Financial state remains server-controlled. Tenant reports and QR scans do not record receipts. Payment follows the exact approved report/acceptance cycle; reopening cannot enable payment of an obsolete quote. Payment uses the public Maintenance boundary. Technician HTTP access fails closed; collection/detail/media calls remain relationship-scoped. Persisted notification writes are transactional and UI signals follow commit.

Only synthetic accounts/data are used for this verification. PostgreSQL Testcontainers, runtime ports, media and restored databases are disposable. No provider calls are made. The synthetic source fingerprint and revision must match before browser writes. Login limits remain unchanged; each live spec gets its own server/database. Restore compares every table and existing media; repair suites additionally require nonempty report/media evidence.

## Checks

Environment: Java 21, Node 22.23.1, Docker Desktop PostgreSQL 17 Testcontainers, Chromium. Commands run on the selected checkout, not the original mixed working tree.

| Check | Result |
|---|---|
| `cd backend && ./mvnw -o --batch-mode --no-transfer-progress verify` with Java 21 / Docker socket | PASS: 244 total, 241 passed, 3 live-AI opt-in skipped, zero failures/errors |
| `cd frontend && npm ci` | PASS, main lockfile unchanged |
| `npm run test:run` | PASS: 176 tests in 33 files |
| `npm run lint`, `npm run typecheck`, `npm run build` | PASS |
| `npm run test:e2e` | PASS: 20 mocked Chromium journeys |
| `python3 scripts/verify-synthetic.py` with Java 21 / Docker socket | PASS: 6 real HTTP/PostgreSQL Chromium journeys across 4 separate disposable runtimes; all four restores passed, including repair evidence/media in both repair suites |
| Credential-pattern review and migration hash comparison | PASS: no findings; V1–V31 unchanged, V32–V34 match original sources |
| Original mixed-checkout preservation | PASS before publication: all 206 reviewed files retain their extraction-time SHA256 |

Local logs are ignored under `.local/`; screenshots are generated under frontend test-results directories and contain synthetic data only. Desktop popup/compact overview screenshots were visually inspected. Earlier failed extraction checks are retained locally: a missing ambient deposit mock and missing runtime identity fields were repaired; the Tomcat 10.1.61 synthetic run passed its three business journeys and restore but failed recycling/shutdown checks. This failure was not reported as acceptance PASS.

## AI usage and refinement

Context: existing mixed local changes and the owner's selected six groups. Prompt: publish/merge option 1 while preserving excluded changes. Output: selective extraction in a separate worktree; required dependencies retained and unrelated hunks removed. Human review: owner approved option 1 after the group inventory. Refinement: add only the deposit API mock needed by the new inline panel and source identity fields needed by disposable verification; keep Gemini configuration/behavior unchanged. Final commits/PR are linked by Git history.

## Limits and handoff

Publication is not deployment or production acceptance. Retained-data E2E, real bank transfer, live Gemini, physical-device/network and user field acceptance are not run by this release task. SSE delivery remains best effort; passing runs do not guarantee every abrupt network-disconnect behavior. Remaining original local changes are preserved for separate review.
