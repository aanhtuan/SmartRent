# Internal SmartRent interface and workflow completion

Task: apply the user-selected Impeccable skill to the existing six-workflow internal
application. User confirmed desktop-first landlord operations with usable mobile UI.
Base HEAD `1bb81bf83d897f0b7d315b4a25bba6be964989c4`, branch `codex/internal-baseline`.
Preserve pre-existing work; local business data stays empty. Test mutations only in
isolated PostgreSQL/Testcontainers or browser fixtures. No publication/deployment.

## Acceptance and sequence

- [x] Install pinned project skill, read README/context/playbooks, capture existing UI.
- [x] Document confirmed product and incumbent visual system. Keep React/Vite/Java stack.
- [x] Normalize semantic tokens, form readability, focus, modal keyboard behavior and layout.
- [x] Organize navigation and room overview around landlord tasks, searchable rooms and actionable empty states.
- [x] Replace disconnected meter entry with a monthly room/contract workspace, history and saved readings.
- [x] Create itemized invoice drafts from authorized stored meter/rate snapshots; no inferred pro-rating or duplicate periods.
- [x] Make ledger, partial receipts, proof review and invoice history consistent, responsive and clearly labeled.
- [x] Review tenant/account/contract/maintenance/notification paths against the supplied requirements; record and resolve actual gaps without reviving excluded features.
- [x] Verify normal/error/denied paths, desktop/mobile renders and keyboard behavior. Run Impeccable detector once on final UI, then fix confirmed findings.
- [x] Run affected JUnit/Testcontainers, Vitest, build/lint and Playwright. Recheck retained local data is empty. Record evidence and residual limitations precisely.

References: docs/internal-requirements.md, docs/internal-baseline.md,
docs/simple-house-reference.md, relevant design/api contracts and current manifests.
Only public cross-module application use cases may bridge utility and payment.
Existing Flyway migrations are immutable. New schema needs a new migration and tests.

## Resumed verification and handoff

Implementation/checklist above completed for this local iteration. Fresh commands,
results, limitations and the final review are recorded in
[internal-ui-verification](ai-evidence/internal-ui-verification.md).
Human acceptance, deployment and data population remain outside completion here.
No commit, push or merge performed. The inherited branch/base are unchanged.
