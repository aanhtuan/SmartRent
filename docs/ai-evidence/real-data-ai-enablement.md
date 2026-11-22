# Real-data AI enablement and retained-data trial — 17/11/2026

Authority: owner explicitly requested “bật”, then “t cần thật và đọc được db”, superseding synthetic-only egress. Subsequently the owner requested populating ordinary-looking trial data and exercising business workflows; all new account credentials must be recorded in ACCOUNT.md. No billing, Git publication, merge or deployment was authorized.

Checkout remains main, base1bb81bf83d897f0b7d315b4a25bba6be964989c4, with pre-existing local changes preserved. Changes: explicit real-data approval policy and accurate capability flags; HTTP security admits approved real-data case/maintenance previews while preserving resource checks; provider/gateway/context policy guard; minimized allowlisted context excludes receipt/proof/reference/PII fields; UI wording reflects real records. Source/config/JAR backed up. No migration changes;29 migration bytes matched the previous JAR before restart.

Runtime8080 now uses `.local/runtime/smartrent-real-ai-backend.jar`, data_mode real, both provider and real-data approval flags true. `.env` and private runtime configuration are chmod0600/ignored; key stays backend-only. Dev-account provisioning remains disabled. Both original accounts still authenticate. Runtime health200, anonymous protected401. Restart instructions: [runbook](../internal-operations-runbook.md).

## Fresh verification

| Check | Result |
|---|---|
| Targeted Maven verify, JDK21, isolated final-source build | PASS56tests,0 failures/errors; includes PostgreSQL real-mode approved AI access, foreign owner/tenant denial before provider, default-denied real mode, minimization, source grounding and provider contract/failure checks. Fake provider for reproducibility. |
| Frontend build / Vitest | PASS build;55tests/17files. |
| Lint / diff |0 lint errors, one existing MeterReadingModal dependency warning; diff whitespace check PASS. |
| Retained two-role browser rental lifecycle | PASS1/1,17.8s test time; real Spring+PostgreSQL, no HTTP mocks. Preserves records. |
| Prepared-state business/API checks | PASS16 checks, including exact money, dispute gates, unsigned renewal consent denial, foreign-tenant context denial, repeated submission and stale revision. |
| Prepared-state browser smoke | PASS owner1440px and two tenants390px; AI preview controls, maintenance acceptance controls, no horizontal overflow. Screenshots inspected. |
| Live classification | HTTP200,3,637ms, selected model returned structured output. Some missing-information text was awkward/malformed linguistically; this is connectivity/schema evidence, not language-quality acceptance. |
| Live DB-backed contract preview | AVAILABLE,3,474ms including source reads, one validated citation, actual source version digest. Source facts match DB, preview did not send messages. |
| Live DB-backed invoice preview | UNAVAILABLE,754ms including source reads, provider503. Source financial facts remain available; no messages/business changes. No automatic retry/fallback. |

The first sandbox unit attempt could not attach Mockito; the successful56-test run used authorized host execution. An initial new integration test used the wrong Spring configuration annotation; corrected to TestConfiguration before successful verify. Temporary browser-check scripts needed mobile menu/unique locator fixes; the final prepared UI check passed. These were test harness corrections, not hidden product passes.

## Retained dataset

Before writes, backed up the retained database:139,886byte readable custom archive, SHA256 a51ec5927fdea249a08fa1767192081e293f09bf720bf71edda1234b0d973f3e. No reset/restore/delete. Creation used public authenticated APIs, never table edits. Names contain no demo prefix.

Added Nhà trọ An Bình,6rooms,3tenant accounts (credentials appended immediately to ignored0600 ACCOUNT.md),5contracts including one completed and two awaiting signatures,3invoices,3maintenance histories,6room assets, conversations, appointments and durable notifications. Existing accounts preserved. Test signatures are synthetic strokes and money references are workflow fixtures; no external banking actions occurred.

The browser journey completed the room104 lease with partial payments, rejected proof, revisioned correction/refund and disputed then agreed checkout. Other records remain actionable: room101 partial invoice outstanding2,182,000VND, room102 unpaid invoice1,974,333VND and disputed checkout, maintenance awaiting tenant acceptance, successor renewal awaiting signature, room103 pending move-in. [Trial guide](../business-trial-guide.md) maps accounts to tasks without exposing passwords.

No full100-case live model evaluation or production readiness claim. Provider503 remains intermittent; model quality has known awkward text. Transfer completion in the retained browser data was not run because the prior term has not ended; fake-provider PostgreSQL tests cover its implementation. Earlier three synthetic browser journeys and171-test evidence remain historical, separate from the current targeted56-test run. No commit/push/merge/deploy.
