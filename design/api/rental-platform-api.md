# Rental platform revision (RP2-20261117)

> **Phạm vi hiện hành — 17/11/2026:** [Hệ thống nội bộ](../../docs/internal-baseline.md) theo yêu cầu mới của chủ dự án. Không đăng ký công khai, marketplace hoặc AI trong MVP. Các phần mở rộng trái phạm vi bên dưới được giữ làm lịch sử.

Authority: the user's supplied 13-section specification and explicit approval on 2026-11-17. This extension does not renumber FR-01–FR-10 or imply approval of unrelated proposed policies. All protected routes use Bearer identity, server-side relationship/ownership, the existing error envelope, UUIDs, snake_case JSON and pages 1-based with page_size 1–100. Out-of-scope IDs return 404; role denials 403; invalid input 400; stale/duplicate conflict 409; invalid business state 422.

## Public catalogue and prospective customers

- `GET /api/public/rooms`: anonymous read, `q`, `min_price`, `max_price`, `min_area`, `room_type`, `amenity`, `page`, `page_size`. Title/address/property search is literal substring matching. Only explicitly published, administratively available rooms with a known price and active property appear; unexpired draft/pending/confirmed/active reservations exclude the room. Images are existing allowlisted local demo paths. No identity, profile, contract or invoice data is returned.
- `GET /api/public/rooms/{id}`: same eligibility and public DTO allowlist.
- `GET/PUT /api/rooms/{id}/listing`: owner only. PUT fields `published,title,deposit_amount,room_type,amenities,rules,contact,max_occupants,electricity_rate,water_rate,revision`. Initial revision 0; successful update increments it. Publication is independent from occupancy. No automatic publication from importing rooms or accepting an enquiry.
- `POST /api/rental-enquiries`: TENANT account, including before any contract/profile. Fields `room_id,kind,message,submission_key`, plus `proposed_at` for VIEWING or `desired_start,occupants` for RENTAL. Server chooses applicant and owner, validates current public eligibility under the room lock, and deduplicates the submission key. A different payload with the same key conflicts.
- `GET /api/rental-enquiries[/{id}]`: owner of room property or submitting user only. Detail includes event history; collection paginated.
- `PATCH /api/rental-enquiries/{id}`: `revision,status,response,proposed_at?`. Owner may confirm/cancel pending viewing, complete/no-show/cancel confirmed viewing, request information/accept/reject pending rental. Reason/response required for owner decisions. Applicant can only cancel a pending/needs-information enquiry. Acceptance does not create a profile, contract or room entitlement.

## Contract activation

`POST /api/contracts` now returns DRAFT. Client `status`, if supplied, must be DRAFT; clients cannot request ACTIVE. Financial terms are stored on the draft. Overlap checks include draft/pending/confirmed/active reservations under the existing room lock.

`POST /api/contracts/{id}/lifecycle` accepts `{action}`:

1. `REQUEST_CONFIRMATION`: owner, draft with monthly_rent/deposit_amount specified → PENDING_CONFIRMATION.
2. Existing `POST /api/contracts/{id}/sign {signature}`: only related parties, pending state; each party signs. Both signatures → CONFIRMED. Changing an existing party signature conflicts. This records an in-app acknowledgement; it is not a claim about a legally certified electronic signature.
3. Record deposit using existing inventory API. Zero agreed deposit explicitly needs no receipt; otherwise HELD amount must meet the agreement.
4. `CONFIRM_HANDOVER`: each party acknowledges separately on/after start date, within contract dates and after sufficient deposit.
5. `ACTIVATE`: owner; both signatures, both handover acknowledgements, sufficient HELD deposit, current dates, active room/property and no overlap required. Repeated activation of an already activated contract is safe.
6. `CANCEL`: owner, before handover; cannot abandon held positive deposit. Released dates become available only according to existing room state/publication.

Existing contracts are marked `legacy_activation=true` without inventing signatures, receipt dates or handover facts. New confirmed contracts cannot use date PATCH to silently change signed terms. Versioned amendments, occupants and end-of-lease settlement still require the remaining implementation described in the plan.

## Itemised invoice ledger

New routes coexist with retained historical `/api/payments` records. A contract/period cannot be created in both systems; neither system fabricates old line breakdowns or actual receipt dates.

- `POST /api/invoices`: owner; `{contract_id,billing_period,due_date,items:[{category,description,amount,quantity?,unit_rate?}],adjustment_reason?}`. Period is first of month overlapping contract. 1–30 positive whole-VND items, total ≤9,999,999,999. Categories RENT/ELECTRICITY/WATER/INTERNET/PARKING/GARBAGE/OTHER/ADJUSTMENT. First/last partial contract months and adjustment lines require a recorded reason; no automatic proration. Initial DRAFT revision 0.
- `GET /api/invoices[/{id}]`: owner or contract tenant; tenant cannot see unpublished DRAFTs. Returns immutable line snapshots, line paid/outstanding, total/paid/outstanding, independent `issue_state`, `payment_state`, `overdue`, dated receipt and proof review histories, room/property labels.
- `POST /api/invoices/{id}/issue {revision}`: owner; DRAFT → ISSUED. No edit endpoint for issued lines.
- `POST /api/invoices/{id}/receipts`: owner after actual reconciliation; `{submission_key,amount,received_date,method,reference,allocations:[{item_id,amount}]}`. CASH/BANK_TRANSFER, no future receipt date, positive whole amounts. Unique item allocations must sum exactly to received money, target this invoice only and not exceed outstanding on any line. Serialised under contract/invoice locks; idempotent key with payload digest; invoice/method/reference deduplication. Merely seeing a QR code or reporting a transfer never records money.
- `POST /api/invoices/{id}/receipts/{receipt}/reverse {revision,reason}`: owner; preserves original receipt/allocations and records reversal time/reason, restores corresponding debt. No hard deletion.
- `POST /api/invoices/{id}/proofs {submission_key,note}`: contract tenant only; creates PENDING report and notifies owner, without altering paid amounts. This revision supports textual transfer references, **not image upload**.
- `POST /api/invoices/{id}/proofs/{proof}/review {state,response}`: owner, pending proof only; REVIEWED/REJECTED. Reviewing proof still does not create a receipt.
- `GET /api/invoices/report?month=YYYY-MM-01`: owner only; confirmed non-reversed receipts by **received_date** within that month, and all issued outstanding amounts grouped by category. Legacy totals are explicitly excluded because dates/breakdowns are unknown.
- Legacy `POST /api/webhooks/payment` returns 422 PAYMENT_PROVIDER_NOT_CONFIGURED; no simulated API call can confirm money. The corresponding simulation button is removed.

Invoice/enquiry notifications are persisted after successful business commit with FK-backed sources. Delivery remains best effort; no durable recovery or scheduled reminders are claimed.

## Invoice receiving QR — owner request 17/11/2026; dynamic prefilling 03/12/2026

The owner supplied a payment QR image and requested using only the cropped code. This is a receiving instruction, not a payment gateway or evidence of receiving money.

- `GET /api/invoices/{id}/payment-qr`: authorized invoice owner/tenant; `{qr:null,status:"NONE",transfer_qr:null}` when absent; otherwise retains `{qr:{id,file_name,created_at}}` and adds `status` plus nullable `transfer_qr`. Responses use `Cache-Control: no-store`. Tenant draft visibility and foreign-resource 404 follow invoice access. The image is fetched through authenticated `GET /api/media/{id}`.
- `POST /api/invoices/{id}/payment-qr`: owning landlord only, multipart field `file`; PNG/JPEG, at most 2 MB, image dimensions 128–4096 pixels. Stores an invoice-scoped receiving QR through the public Media service, retaining previous uploads. No schema migration is needed. Reserved stored filenames are `payment-qr.png`/`payment-qr.jpg`; selection also verifies uploader is the contract property's owner, so tenant attachments cannot replace the recipient QR.
- **03/12/2026 amendment authorized by the owner:** scanning should prefill the current amount and invoice reference on the phone. The original uploaded image remains stored unchanged. For a readable, CRC-valid NAPAS `A000000727` / `QRIBFTTA` account-transfer QR with VND/VN, generate a derived PNG locally (ZXing 3.5.3). Preserve the bank/recipient field exactly; replace initiation mode with dynamic `12`, amount tag `54` with ledger `outstanding`, and additional data `62` with purpose `08` containing `SR` plus the complete uppercase invoice UUID without hyphens. Recalculate CRC16/CCITT-FALSE. Reject duplicate/malformed TLV, competing recipient templates, tips and signed payloads. No external QR-generation service receives the image or banking details.
- `status:"READY"` includes `transfer_qr:{image_data_url,amount,reference,invoice_revision}`; `image_data_url` is an authenticated-response PNG data URI, never a provider URL. Read invoice and line totals in a repeatable-read snapshot. Amount is the current invoice ledger outstanding, including partial receipts/adjustments, not total billed or a legacy payment total.
- `status:"MANUAL"` with `transfer_qr:null` retains the original image when the QR is unreadable or unsupported; the UI explicitly instructs manual entry. `status:"NOT_PAYABLE"` with `transfer_qr:null` suppresses the QR for draft/void/zero-outstanding invoices. No recipient details are guessed. Backend authorization/media failures remain errors.
- Frontend caches by account, invoice, revision, outstanding and issue state; refreshes while visible every 30 seconds and on window focus. Hide previous/stale QR while loading, after errors, or when response revision/amount differs from the displayed invoice; offer invoice refresh. Verify recipient, amount and note in the banking app before sending. A previously saved screenshot cannot be revoked; scan the current code after changes.
- Upload/read/copy actions never create a proof, receipt, financial confirmation or bank transaction. Only existing owner reconciliation changes the debt. The latest owner QR is selected for this invoice; another invoice requires its own configuration.

## Meter protection

New readings retain their rates, service-fee snapshot and recorder. Identical period input returns the stored record; different input for an existing period conflicts. Next reading must advance the period and start at the previous recorded ending values. Changing tariff does not rewrite readings or invoice lines. Tenant tariff access is rejected; public listing rates use the separate public allowlist. Meter replacement, per-person/fixed water and meter photographs remain pending.
