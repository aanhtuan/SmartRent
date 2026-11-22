# Internal operations delivery — 22/11/2026

Owner authorization: commit the completed work, push the task branch, and merge into `main`.
Task branch: `codex/invoice-transfer-information`. Base: `1bb81bf83d897f0b7d315b4a25bba6be964989c4`.
`origin/main` was fetched and matched this base before delivery. The checkout includes the accumulated internal-operations work, beyond the final QR change.

Scope: internal landlord/tenant workflows, itemised invoices and actual receipt reconciliation, case discussions/appointments, bilateral maintenance/checkout, successor contracts/deposit transfers, contextual Gemini with explicit real-data approval, invoice-scoped owner QR, UI, tests and the corresponding contracts/runbooks. PostgreSQL remains Flyway-managed; no previously committed migration was edited. Public registration and marketplace stay disabled. Trial records, account credentials, provider keys and uploaded images remain local.

Fresh checks on 22/11/2026:

- PASS: backend `./mvnw --offline --batch-mode --no-transfer-progress -Dmaven.repo.local=<local-cache> verify` with Java 21 and PostgreSQL Testcontainers. 179 tests discovered; 178 passed, 1 explicitly opt-in live-provider check skipped; 0 failures/errors.
- PASS: frontend `npm run test:run`, 59 tests in 18 files.
- PASS: frontend `npm run build` (strict TypeScript and Vite production bundle).
- PASS with warning: `npm run lint`, 0 errors; 1 existing dependency warning in `MeterReadingModal.tsx`.
- PASS: `git diff --check` and publication candidate scan for configured secrets and credential patterns. No secret values are stored in this report.
- Review: privileged/foreign-resource authorization, disabled public routes, durable business notifications, protected receiving-QR storage, explicit AI opt-in, migration preservation and local-only artifacts were checked against the current instructions. Frontend visibility is not used as server authorization.

Limits: Playwright business journeys and real Gemini calls were not rerun for this publication-only action. Their earlier dated results remain in the linked operational evidence; they are not presented as fresh checks. This Git delivery does not deploy the application or migrate a production database. No automatic provider retry, model substitution or paid service was enabled.

Local logs: ignored `.local/logs/premerge-backend-verify.log` and `.local/logs/premerge-frontend-{build,tests,lint}.log`. Account/password notes remain in ignored `ACCOUNT.md`. Installed personal design tools/capture scripts remain local and are excluded from the publication.
