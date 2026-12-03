# Invoice QR prefilling — 03/12/2026

Request: “phần quét qr với giá tiền cập nhật chạy thẳng giá tiền khi quét và nội dung lên điện thoại”.

Branch `feat/contextual-ai`; base/HEAD `0d36ccb2c43d6c425ee6bd3c3e44b414d491569a`. Existing contextual AI, statistics, runtime and local work preserved. No commit/push/merge/deploy, migration or retained financial mutation performed. Local backend rebuilt/restarted only.

## Implementation and acceptance

- Invoice-owned uploaded source remains unchanged. Locally decode supported NAPAS/VND account-transfer QR, retain recipient byte-for-byte, set current outstanding and stable full `SR` invoice reference, rebuild CRC and PNG with pinned ZXing 3.5.3. No external QR generation/lookup request.
- Authorized invoice ledger supplies amount/revision in a repeatable-read snapshot. Fake tenant-uploaded reserved filenames remain excluded. Unsupported/unreadable QR retains explicit manual entry. Draft/void/settled invoices have no payable QR.
- Extend the existing GET/POST invoice QR response; GET uses no-store. Frontend uses an authenticated JSON PNG data URI, scopes cache by account/invoice/revision/amount/state, refreshes every 30 seconds while visible and hides loading/error/mismatched or delayed old results. Refresh control reloads invoice if source revisions disagree.
- Scanning/copying/viewing never creates proof/receipt or confirms payment. Normal explicit reconciliation remains separate.
- API amendment: [rental platform contract](../../design/api/rental-platform-api.md#invoice-receiving-qr--owner-request-17112026-dynamic-prefilling-03122026).

## Verification on final application source

| Check | Result |
| --- | --- |
| Backend `JAVA_HOME=/usr/lib/jvm/java-21-temurin-jdk ./mvnw verify` | PASS: 216 discovered, 213 passed, 3 opt-in live AI tests skipped, no failures/errors. PostgreSQL Testcontainers journeys included. |
| QR codec/service unit tests (included above) | PASS: independent CRC test vector, PNG encode/decode round trip, exact recipient/amount/reference, malformed/duplicate/CRC/currency/unsupported/tip rejection, unauthorized context denied before media, unpayable invoices and manual fallback. |
| PostgreSQL invoice journey (included above) | PASS: owner/tenant/foreign access, tenant lookalike ignored, actual partial receipt 400 from 1000 changes generated PNG to 600; decode image and check reference. QR read creates no additional receipt/payment. |
| Frontend `npm run test:run` | PASS: 99 tests, 23 files; QR upload failure preserves file; exact revision/amount binding and delayed response isolation tested. |
| Frontend `npm run build` | PASS: TypeScript + Vite production build. |
| Frontend `npm run lint` | PASS: zero errors, one pre-existing warning in `MeterReadingModal.tsx:43`. |
| `npm run test:e2e -- invoice-payment-qr.spec.ts` | PASS: 2 journeys, both roles; 1440/390px; debt update refreshes QR; no business writes. API/recipient fixtures are synthetic and isolated from retained backend. |
| Rendered result | Inspected desktop and mobile screenshots; mobile sidebar animation must finish before captures. No QR-region horizontal clipping. |
| `git diff --check` | PASS. |

Logs: `/tmp/smartrent-qr-{verify,tests,build,lint,e2e}.log`.
Screenshots (synthetic recipients): [tenant mobile](screenshots/invoice-qr-prefill/TENANT-390-invoice-qr.png), [landlord desktop](screenshots/invoice-qr-prefill/LANDLORD-1440-invoice-qr.png).

Initial E2E run found missing fixture responses (`/api/media`, owner report and tenant profile); fixture coverage corrected. A second visual check caught screenshots taken during the sidebar transition; tests now wait for navigation to close and assert the QR region is within the viewport. No product layout change was needed.

## Local runtime and limits

- Current backend JAR rebuilt and launched through `scripts/start-real-ai.py` after gracefully stopping the verified project Java PID; `/actuator/health` returned UP.
- Read-only retained-data login returned LANDLORD. Real data mode and approved Gemini model/enablement preserved; no AI generation requested for this task.
- Read-only current owner invoices: 2 READY (amount/revision matched ledger), 1 NONE (no source uploaded). No banking details, image payloads or tenant PII logged in evidence.
- Phone banking-app scan: NOT RUN. Automated decode verifies the QR data, not behavior of each bank's mobile app. Check recipient, amount and reference before transferring. Saved screenshots cannot be revoked; rescan current code after ledger changes. Unsupported QR requires manual input or a supported owner upload.

## Publication verification — 03/12/2026

The owner explicitly authorized task-separated commits and push on `feat/contextual-ai`.
Merge and deploy remain outside that authorization. Current checks rerun before
publication: backend offline verify PASS (216 discovered, 213 passed, 3 opt-in live
checks skipped), frontend 99 tests PASS, build PASS, lint zero errors plus the existing
warning, and all 8 contextual-AI/QR E2E journeys PASS.

The first fresh backend run reproduced a QR-image decoding failure in the integration
test's generic multi-format reader for a random invoice reference. Use explicit QR
and TRY_HARDER hints in that verification reader, and add 32 deterministic invoice
references/QR mask round trips. Targeted regression and full backend verify then
passed. Production encoding, recipient, monetary logic and runtime were unchanged by
this test correction. No live provider or physical banking-app check was run here.

Logs: `/tmp/smartrent-publish-{backend,tests,build,lint,e2e}.log` and
`/tmp/smartrent-publish-qr-regression.log`. Original working-file fingerprints were
saved outside Git; only the two documented QR tests, a trailing blank-line cleanup and this evidence changed while
preparing publication. Local credentials, uploads, runtime configuration and generated
build output remain ignored; staged text was scanned before each task commit.
