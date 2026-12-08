# Repair work log integration — 2026-12-08

## Task, source and authorization

- Task: integrate Le-Cong-Duc's missing repair-work log and Chapter 6 guides,
  using conventional commit messages without rewriting contributor branches.
- Base: `main` at `30ac0cdf8d790a556827c0be97e09f712d83f13e`.
- Source: `lsu-chinh-sua` at `b7eb639e81fcd095a4a468597ec37f1b6e79834b`;
  its Chapter 6 material is also on `lcduc` at
  `fc13e4fe7657de9fc3dda1ff504e7e6f6dec4680`.
- Task branch: `feat/maintenance-work-logs`.
- The owner authorized selective integration, commit-message normalization and
  merge in this chat. Existing contributor branches and their original messages
  are retained; integration commits credit Le-Cong-Duc as author.
- Pre-existing untracked `.codex/` is excluded and preserved.

## Acceptance and integration decisions

| Acceptance criterion | Implementation / evidence |
|---|---|
| Managing landlord appends performer and work description | `POST /api/maintenance-requests/{id}/work-logs`; service derives recorder from authenticated actor. |
| Managing landlord and reporting tenant read paginated entries | `GET /{id}/work-logs`; reuse request visibility, including reporting tenant access after contract expiry. |
| Tenant cannot append; other landlords/tenants cannot read outside scope | HTTP tests cover 403/404, including unrelated tenant reads and other-landlord writes. |
| Blank/overlong values, excessive page size and recorder assignment are rejected | HTTP/service validation tests; strict DTO field allowlist. |
| Reading/appending logs leaves status workflow/history intact | Existing confirmation UI retained; HTTP history snapshot unchanged after log creation. |
| Preserve old schema and retained data | New `V31__maintenance_work_logs.sql`; all 30 existing migration files byte-identical to base. Database tests use disposable PostgreSQL containers. |
| Logs cannot be edited/deleted through the app datasource | App role receives SELECT/INSERT only; migration privilege test and failed SQL UPDATE check. |
| Landlord and tenant UIs handle request failures and narrow displays | Four Playwright scenarios at 1440px/390px, with mocked API; retry a failed load/save and preserve failed input. |

Git's squash merge reported conflicts in `MigrationUpgradeTests.java`,
`MaintenanceList.tsx` and `TenantMaintenance.tsx`. Resolution keeps the current
main confirmation flow, status timeline and AI preview UI, adding the work-log
controls. Components are keyed by request ID to reset form/page state when
switching requests. Both schema-version assertions now expect 31.

The feature is independent of AI and introduces no dependency. The unrelated
`b7eb639` lockfile changes were excluded. Chapter 6 documentation is imported as
teaching material; its debugging/preview examples and demo entry points were
updated to describe the current implementation. Documentation does not prove a
past provider run or a completed human review.

## Verification

| Check | Result |
|---|---|
| `JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./mvnw --batch-mode --no-transfer-progress verify` in backend | PASS: 221 tests, zero failures/errors, 3 skipped opt-in live-provider checks; JAR packaged. |
| `npm run typecheck` | PASS. |
| `npm run lint` | PASS with one pre-existing hooks warning in `MeterReadingModal.tsx`; zero errors. |
| `npm run test:run` | PASS: 101 tests across 24 files. |
| `npm run build` | PASS. |
| `npx eslint tests/e2e/maintenance-work-logs.spec.ts` | PASS. |
| `npm run test:e2e -- maintenance-work-logs.spec.ts` | PASS: 4 Chromium scenarios. Uses explicitly mocked APIs; no retained backend traffic. |
| Visual inspection | Landlord/tenant 390px dialog screenshots inspected; new work-log controls and read-only entries fit the dialog. |
| Diff review | No unresolved merge entries; existing migration bytes and frontend lockfile preserved; no new root/backend npm lockfiles; changed Markdown links resolve. |

The first backend run exposed an additional schema-version assertion in
`IdentityDatabaseTests` expecting 30; updated it to 31 and reran the full backend
verification successfully. The first browser fixture omitted the dashboard's
invoice-report read; supplied that explicit mock and reran all four scenarios.

## AI-assisted work record

- Context: inspect source commits against current main; distinguish repair work
  entries from the existing status-transition timeline.
- Owner request: select missing contributions, integrate them and normalize the
  integration commit messages. No additional agent or live Gemini evaluation.
- AI output: selective squash integration, three conflict resolutions, V31
  migration, current-screen bindings, additional negative authorization/history
  assertions, synthetic browser scenarios and updated documentation.
- Review/refinement: preserve current workflow; exclude lockfile churn; correct
  schema-version assertions and browser fixtures from observed test failures.
- Final checks are the command results above. This record is not an independent
  human sign-off or proof of production behavior.

## Handoff and limits

- Push/merge authorized; no authorization inferred for force-pushing the source
  branches, production migration, deployment or live provider calls.
- Running retained services and database volumes were not restarted or migrated.
  V31 must be applied through the normal approved operational startup procedure
  before those services can use the new endpoints.
- A browser talking to the retained backend was NOT RUN. Backend HTTP/database
  tests and browser UI fixtures are distinct verification layers.
- Live Gemini checks skipped; no claim about current provider availability.
- Remaining feature decisions: none introduced by this integration. Check the
  final GitHub Actions run separately for remote CI status.
