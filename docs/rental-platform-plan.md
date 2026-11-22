# Rental platform business revision — 2026-11-17

> **Phạm vi hiện hành — 17/11/2026:** [Hệ thống nội bộ](internal-baseline.md) theo yêu cầu mới của chủ dự án. Không đăng ký công khai, marketplace hoặc AI trong MVP. Các phần mở rộng trái phạm vi bên dưới được giữ làm lịch sử.

Base: codex/fix-main-startup, 1bb81bf83d897f0b7d315b4a25bba6be964989c4. Existing dirty operations changes retained.

Authority: user's 13-section supplied specification and explicit “oke làm đi”. Existing FR identifiers remain unchanged. This revision extends the earlier internal-only baseline with a public catalogue and prospective-tenant workflow, replaces the full-payment-only policy with item allocations, and requires activation gates for new contracts. Historical records must remain recognisable as legacy records.

Approved policies: both parties confirm + full agreed deposit + handover + start date for activation; landlord chooses allocations and their sum must equal the receipt; first/last partial months use agreed manual amounts with an adjustment reason. No invented automatic proration or reminder schedule.

Execution and acceptance:
1. Public allowlisted catalogue; explicit owner publication; private/occupied/inactive rooms excluded. Authenticated prospective requests, appointment proposals, cancellation, owner decisions, optimistic revision and repeat submission key. Acceptance is not activation.
2. Itemised invoices with frozen issued lines; independent issuance/payment/overdue states; dated confirmed receipts and exact allocations; repeat submission keys, receipt reversal audit, owner and tenant denial checks. Proof never pays an invoice.
3. Contract confirmation/deposit/handover gates; occupant and terms snapshots, lifecycle and checkout safeguards.
4. Meter continuity, care/feedback and renewal/checkout workflows and scoped reports.

Verification: PostgreSQL Testcontainers for migration/constraints/concurrency and API isolation; Vitest and Playwright for UI; real local API smoke after backup and forward migration. No Git publication, live bank/payment provider or live Gemini call authorised. No database reset.

Status is recorded in business-operations.md; this plan is not evidence that all four stages are complete.

Verified delivery: stages 1–2 and the activation-gate portion of stage 3 are implemented; rate snapshots/continuity from stage 4 are implemented. Remaining items are explicitly listed in business-operations.md. Full specification completion remains open.
