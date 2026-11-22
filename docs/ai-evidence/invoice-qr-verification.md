# Invoice receiving QR — 17/11/2026

Task: the tenant had no transfer instructions. The owner then supplied a QR image and asked to use only the code. Crop and retain the original QR, without inventing the obscured account number or decoding/recreating payment details. This task does not call AI.

Branch: `codex/invoice-transfer-information`, base `1bb81bf`. The checkout already contained unrelated uncommitted work; a snapshot of affected files and the preceding runtime JAR are retained in ignored `.local/backups/`. No commit, push, merge, database reset or schema migration was performed.

Implementation: invoice detail has a receiving-QR section with owner upload, tenant read-only access, current debt and copyable suggested transfer note. The backend authorizes the invoice before selecting an owner-uploaded image. Tenant uploads with an identical filename cannot change the receiving QR. Existing Media service handles image storage and protected download. New PNG/JPEG input is limited to 2 MB and bounded dimensions. Missing QR, failed loading, retry and failed-upload input preservation have distinct states. Payment confirmation remains the existing manual owner action.

Checks:

- PASS — Maven package with PostgreSQL Testcontainers: `BackendJourneyTests#invoiceReceivingQrIsOwnerSuppliedScopedAndDoesNotConfirmMoney+internalPartialLedgerIsScopedAndPreservesActualDebt`, 2 tests, 0 failures/errors. Includes foreign-owner/tenant/anonymous denial, unpublished-invoice denial, tenant upload denial, reserved-filename spoofing and unchanged money after QR operations.
- PASS — Vitest `invoice-payment-qr.test.tsx`, 4 tests: empty tenant state, current balance/reference and copy without proof submission, owner upload failure/retry, recoverable read error.
- PASS — frontend build and ESLint with zero errors. Removed three unused bindings from the pre-existing retained-scenario test because they blocked TypeScript; no scenario behavior changed or rerun.
- PASS — migration bytes in the old/new runtime JAR match; local backend restarted with existing configuration and database. Health is UP.
- Design detector: one warning in a mocked test image without a real source; the production component obtains an authorized Blob URL. Actual visual verification is recorded separately.

Runtime browser evidence and limits are stored in ignored `.local/operations-evidence/invoice-qr-verification.json` and `.local/logs/invoice-qr-live-browser.log`. Phone scan/payment execution is not run. No real bank transaction is initiated.

PASS — live Playwright with the existing local backend/database: owner uploads the exact crop to the two outstanding invoices; Hoàng and Hà see their own QR on a 390px viewport, tenant upload controls are absent, downloaded bytes match the crop, and total/paid/outstanding/revision/receipts remain unchanged. Desktop owner and both phone views have saved screenshots. No HTTP mocks were used. The earlier browser-harness navigation failure was corrected by using in-app links because tokens are held only in memory.
