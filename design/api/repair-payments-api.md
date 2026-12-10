# Repair costs and manual payment — approved task, 10/12/2026

The owner requested technician completion with an amount and receiving QR, tenant feedback,
then landlord verification and payment. The owner selected bank transfer followed by manual
recording in SmartRent. This extends the [technician pilot](technician-api.md), preserves its
preliminary report review and tenant acceptance, and adds the final financial step.

## Report and acceptance

`POST /api/technician-jobs/{id}/work-reports` extends RESULT with required `repair_amount`
(integer VND, 0–999999999999). Positive cost requires `payment_qr_media_id`; zero cost has no
QR. PROGRESS rejects both fields. QR is a distinct own uploaded MAINTENANCE image on this
request, separate from the maximum ten repair evidence images. It cannot be reused as repair
evidence or vice versa. Blank costs, fractions, overflows, other uploaders/targets and duplicate
evidence fail without saving a report or advancing revision. Report responses add nullable
`repair_amount,payment_qr_media_id`; legacy reports remain unchanged with NULL values.

Costs, reports and QR links are immutable after submission. A rejected result is supplemented
through a new result report. QR metadata/content stays private to the managing landlord and
the uploader within their existing media authorization; a tenant never receives payment QR.
Report-linked QR files cannot be deleted. Technician job/media access still ends with assignment
closure; financial summaries below do not reopen that access.

An active technician assignment must pass through report review before tenant handover.
The landlord's manual AWAITING_CONFIRMATION status command returns 422 `REVIEW_REQUIRED`
while an assignment is active. Landlord report approval writes a work log and an approval link
to the exact AWAITING_CONFIRMATION history event. Tenant completion/rejection still uses the
existing status command and can include `completion_note` as feedback. No payment is created
by report approval, a QR, a tenant click, or an AI response.

## Payment API

All routes require JWT. UUIDs, snake_case, ISO UTC and existing bounded pagination apply.

| Actor | Method and resource | Behavior |
|---|---|---|
| Managing landlord | GET `/api/maintenance-requests/{id}/repair-payments` | Quote/payment history, newest first; `page,page_size` default1/20, max100. Other landlord404, tenant/technician403. |
| Active technician | GET `/api/technician-repair-payments` | Own quoted costs and payment receipts, including ended assignments; paginated. No tenant feedback, QR, room, address, tenant profile or other job/financial data. Other roles403. |
| Managing landlord | POST `/api/maintenance-requests/{id}/repair-payments/{report}/confirm` | `revision,submission_key,transfer_reference,note?,confirmed:true`; 200 view. `transfer_reference`1–200, note max1000. Amount/payer/recipient derive from authorized server data. |

View: `report_id,request_id,amount,payment_qr_media_id,work_description,created_at,status,revision,
tenant_feedback,receipt`. Feedback is `{status,note,created_at}`. Receipt is
`{amount,transfer_reference,note,paid_at}`. Private fields in technician views are null and revision0.

| Status | Meaning |
|---|---|
| AWAITING_REVIEW | Current result awaits landlord's preliminary review. |
| AWAITING_TENANT | Approved result awaits tenant acceptance. |
| READY_TO_PAY | Tenant completed the exact acceptance cycle associated with this report. |
| NO_CHARGE | Same acceptance conditions, zero amount. No payment receipt/action. |
| REJECTED | Landlord requested a new or supplemented report. |
| SUPERSEDED | Reassigned, revoked, cancelled, reopened, or belongs to a different acceptance cycle. |
| PAID | Immutable landlord-confirmed transfer receipt exists, retained even after reopening. |

Only READY_TO_PAY can create a receipt. Pending/rejected/reopened/later-cycle results return422
`REPAIR_NOT_PAYABLE`; stale workflow revision409. One receipt/report and unique actor/key prevent
duplicates. Same key and payload replay the original receipt, including after a subsequent reopen;
changed payload/key reuse409. A second key on an already paid report409 `ALREADY_PAID`. Authorization
is rechecked for every retry. Owner → property/room → workflow locks serialize against report review,
tenant decisions and competing confirmations. Read views use repeatable-read snapshots.

Payment owns receipts; its application service reads eligibility only through public Maintenance
`RepairSettlementAccess`. It never reads or mutates Maintenance repositories/tables. Durable
`REPAIR_PAYMENT_RECORDED` notices to landlord and technician commit with the receipt; SSE follows commit.
Technician notice opens `/technician/jobs?view=payments`, which remains usable after job closure.

V34 adds nullable immutable quote fields, the approval-cycle FK and Payment-owned
`repair_payment_receipts` with SELECT/INSERT application grants. V1–V33 are unchanged.
This is manual recording of a human's bank transfer, not a bank gateway or bank-confirmed settlement.
It does not charge tenants, change rent/deposit/debt, send money or create fees on legacy reports.
