# Internal operations API — approved 17/11/2026

Companion to [approved plan](../../docs/internal-operations-plan.md) and existing resource contracts. All protected endpoints require JWT, role and current resource relationship. IDs and submission keys are UUID; JSON uses snake_case; dates ISO local calendar dates and instants ISO UTC; existing `{error:{code,message,...}}` envelope is retained. Other owners/tenants receive denial without resource disclosure. No public registration or generic chat is enabled.

## Contextual coordination

`type` is `contract`, `invoice` or `maintenance_request`. Common prefix `/api/cases/{type}/{id}`.

| Method/path | Input | Result/behavior |
|---|---|---|
| GET prefix | `page=1&page_size=50` (bounded by existing PageResponse) | `revision`, `messages`, `appointments`, `other_user_id`; optional thread `id`. An unused thread has revision 0 and empty arrays. |
| POST `/messages` | `submission_key`, `body` (1–4000), `revision` | Updated thread. Same actor/key/body replays without another message; different body conflicts. |
| POST `/read` | `revision` | Mark the exact current thread version read. Own writes also advance the author's read revision. |
| POST `/appointments` | `submission_key`, `starts_at`, `ends_at`, `note` (1–1000), `revision` | Future start, end after start. New proposal replaces pending proposals while retaining history. Same payload/key replays even after its start time. |
| POST `/appointments/{appointment}/response` | `state`: `ACCEPTED` or `DECLINED`, `revision` | Only the other party responds. Identical response replay is safe; replaced/contradictory/stale response conflicts. To counterpropose, submit a new appointment. |
| POST `/ai-preview` | `purpose`: `EXPLAIN`, `SUMMARY`, `DRAFT_REPLY`; `question` (1–2000) | Synthetic or explicitly approved real-data runtime; ownership-authorized context, no business write or inter-party send. See AI section. |

Messages return `id,author_id,body,created_at`, newest first. The UI requests older pages; storage retains history. Appointment display is the latest 100 entries. Existing `/api/media` APIs now authorize and attach images to each of these source types; `/api/media/{id}/content` checks the same relationship. Provider context excludes image bytes and credentials. Notifications link back to the source case.

`GET /api/work-inbox?page=1&page_size=20` returns `items,page,page_size,total`. Each item has `key,source_type,source_id,title,next_actor,due_date,url`; entries are calculated from authorized business state, pending proofs, renewal/checkout, appointments and unread threads. AI does not create this list. Internal traversal is bounded at 100,000 resources per type and reports `INBOX_LIMIT` rather than silently truncating.

## Maintenance confirmation

Existing `PATCH /api/maintenance-requests/{id}/status` accepts `status,cancellation_reason,completion_note,revision,submission_key`. New UI always sends version and key. Legacy receive/cancel compatibility remains. New confirmation transitions require the exact `workflow_revision`:

- Owner `PENDING → PROCESSING → AWAITING_CONFIRMATION`; reporting done requires completion_note.
- Tenant `AWAITING_CONFIRMATION → COMPLETED`, or back to `PROCESSING` with reason in completion_note.
- The tenant can reopen `COMPLETED → PROCESSING` with reason. History preserves the prior completion outcome and separate action note.
- Owner reject/cancel requires cancellation_reason. No automatic completion.

`GET /{id}/history` displays the most recent 100 events in chronological order; full history stays stored. Durable command receipts make a successful earlier command safe to retry after later workflow transitions. Reminders catch up after downtime: 24h to tenant, 48h to owner, with separate dedup keys. Reference time is the last awaiting-confirmation history event.

## Contract operations

Prefix `/api/contracts/{id}/operations`. GET returns `renewal,checkout,checkout_history,deposit_transfers` (nullable current objects). Renewal includes `previous_id,successor_id,revision,transfer_amount,successor_rent,successor_deposit,transferred_amount,top_up_amount,refund_amount,tenant_confirmed_at,applied_at`. Checkout history retains superseded and disputed proposals.

All POSTs below require `submission_key`. Reuse the same key and identical JSON values on network retry; a reused key with different command/data returns conflict. Commands are serialized on the room. Successful replay returns current state without reversing later actions. `revision` is the current operation version; the initial checkout revision is 0. No client owner/actor field is trusted.

| POST suffix | Role and body |
|---|---|
| `/renewal` | Owner: `end_date,monthly_rent,deposit_amount`. Successor starts previous end +1; existing payment day/terms copied into the editable draft. |
| `/renewal/confirm` | Tenant: `revision`. Successor must have both signatures/CONFIRMED state before consent to deposit transfer. |
| `/renewal/apply` | Owner: `revision,money_reference` (1–200). Old term ended, old final meters/bill/debt/refunds cleared, tenant consent and signed successor required. Actual top-up/refund reference retained. Transferred cọc is not an invoice receipt. |
| `/checkout` | Owner: `checkout_date,refund_amount,deduction_amount,note` (1–4000),`revision`. Amounts must sum to held deposit. Replacement increments revision and keeps former proposals. |
| `/checkout/respond` | Tenant: `revision,accept,response` (1–1000). Disagreement keeps DISPUTED. |
| `/checkout/complete` | Owner: `revision,money_reference` (1–200). Requires AGREED, date reached, final actual meters, issued/settled final invoice, no pending legacy payments/debt/refund due. Resolves cọc, closes residents, terminates contract in one transaction. |

Direct `/api/deposits/{id}/resolve` is blocked with `USE_BILATERAL_CHECKOUT` after authorization. Deposit collection must equal the agreed amount; successor uses the agreed transfer route.

## Rent and invoice history

`GET /api/invoices/rent-quote?contract_id={uuid}&period=YYYY-MM-01` returns the inclusive calendar-day quote. Full month equals monthly rent; partial month uses actual 28/29/30/31 day denominator with HALF_UP to whole VND. An agreed checkout date bounds the final period. Utility charges use actual reading snapshots; services retain agreed manual amounts.

Issued invoice items cannot be overwritten silently. Existing receipt/proof routes remain explicit human actions. Added owner routes:

- `POST /api/invoices/{id}/adjustments`: `item_id,submission_key,delta,reason,revision`. Signed whole-VND delta, nonblank reason, immutable history.
- `POST /api/invoices/{id}/refunds`: `item_id,submission_key,amount,refunded_date,reference,revision`. Actual positive refund against excess collected; no automatic assumption that a refund was paid.

Invoice view exposes adjustment/refund history and item balances. Same key/content is replay safe; concurrent/stale actions conflict. New financial writes after TERMINATED/CANCELLED are blocked; replay of already committed commands is still allowed.

## AI preview and egress

`GET /api/runtime-capabilities` reports `data_mode,ai_enabled,model`. Synthetic mode requires a separate actual database name ending `_synthetic`; the default is real and calls require explicit `SMARTRENT_AI_REAL_DATA_APPROVED=true`, otherwise `AI_REAL_DATA_NOT_APPROVED`. Provider also requires its enable flag and configured key. `data_mode` always reports the actual mode, independently of AI enablement.

Preview returns `state` (`AVAILABLE/UNAVAILABLE/INVALID/RATE_LIMITED`), `facts,suggestion,citations,source_type,source_id,source_version,context_is_partial,model,prompt_version,expires_at`. Model fixed to `gemma-4-26b-a4b-it`, REST v1beta; case prompt `case-v2`, classification `maintenance-v2`. Source version is a digest of the source and current conversation/context, not a business-write capability.

Backend creates financial facts and contract comparisons from authorized records. AI selects a validated reply intent, existing message IDs and verbatim source clauses. Quotes are marked `verified_financial_fact:false`: a party's statement is not a confirmed receipt. User reviews and explicitly copies/sends any proposal. Current context is the source plus latest 50 messages, explicitly partial. Provider call runs outside database transactions, with 10s deadline, zero automatic retries; 429 causes a 60s local cooldown. No model/provider/paid fallback. Manual inputs and all ordinary business routes remain usable when provider is unavailable.
