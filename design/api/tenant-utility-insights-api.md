# Tenant utility insights — approved task, 29 November 2026

This additive task implements the owner's approved chat plan. It extends the read-only Assistant (FR-09/F-02) and monthly utility/invoice journey without renumbering existing requirements or changing billing/payment rules. Current AGENTS.md and the latest real-data AI decision supersede historical AI exclusions.

## HTTP contract

All requests require JWT authentication. Only TENANT may use these endpoints, and ContractAccess must verify the caller is the tenant attached to the requested contract. Cross-tenant requests return 404; landlord requests return 403. Unknown privileged JSON fields are rejected by existing Jackson configuration. UUID identifiers, snake_case DTOs and the existing error envelope apply.

- `GET /api/contracts/{contractId}/utility-insights?months=12`: integer `months` is 1–12. Returns `contract_id`, `threshold_percent: 50`, `baseline_periods: 3`, `months` newest first, within the requested calendar window ending at the latest issued invoice. Empty history returns an empty list. Draft and void invoices are excluded.
- Each month returns `invoice_id`, `billing_period`, `electricity`, `water`, `rent_amount`, `fixed_fees_amount`, `total_amount`, `adjusted`. Amounts use the current authorized invoice ledger including immutable adjustments; refunds/receipts do not change consumption. `fixed_fees_amount` includes non-rent/non-electricity/non-water invoice items, including other adjustments; UI labels this as other fees.
- Each utility metric returns `quantity`, `unit_rate` (meter snapshot), `amount` (invoice ledger), `measured_from` (previous observation, exclusive), `measured_through` (current observation, inclusive), `measurement_days`, `daily_average`, `baseline_daily_average`, `change_percent`, `rate_change_percent`, `status`. Unknown quantities/intervals/comparisons are null, never fabricated zeroes.
- Status is `HIGH_USAGE`, `NORMAL`, `ZERO_BASELINE`, `INSUFFICIENT_HISTORY`, `PARTIAL_PERIOD`, `MISSING_READING`, `MISSING_INTERVAL`, `INVALID_READING` or `INVALID_INTERVAL`.
- `POST /api/contracts/{contractId}/utility-insights/ai-preview` accepts `{ "billing_period": "YYYY-MM-01" }`. The selected month must be an issued month available in the default 12-month view. This request creates no financial, maintenance or notification state.
- Success returns `summary` (1–1000 chars), `possible_causes`, `checks`, `saving_tips` (each 0–5 nonblank strings, max 300 chars), `evidence_periods` (1–4 authorized periods including selected period), `requires_more_information` (boolean). Invalid output maps to 502 `AI_INVALID`; unavailable/timeout to 503 `AI_UNAVAILABLE`; caller limit to 429. Existing data-egress denial is preserved. The backend forces `requires_more_information=true` when either metric has incomplete/invalid history, even if the provider omits that qualification.

## Computation and notification rules

Consumption is new minus old meter readings, within the same contract. Only consecutive billing periods with continuous readings, positive observation-day differences and dates within tenancy and not in the future are eligible. Partial tenancy months are excluded. The first observation supplies no assumed start date. Each of the three immediately prior periods must have an issued invoice and a valid interval; no skipping void/missing/invalid months to manufacture a baseline.

Baseline daily use is total quantity divided by total observation days across those three periods. Compare exact cross-products for the inclusive 50% boundary; round only display values. Zero baseline yields no percentage or high-usage claim. Rate movement is informational and never triggers a usage alert. Adjusted bill amounts are shown as adjustments, not reinterpreted as measured use. Missing months remain absent with their actual labels, not interpolated.

`InvoiceIssued` is handled synchronously inside the authorized issue transaction, evaluated at that invoice's own period. The public Notification use case writes one `UTILITY_USAGE_ALERT` for the invoice if either utility is high. Existing unique dedup keys use `utility-usage-v1:{recipient}:{invoice}`. The write rolls back with the business transaction; SSE is emitted only after commit and only for a newly inserted alert. Older invoices are analyzed on read without notification backfill. V30 only adds the notification type; V1–V29 remain untouched.

The Assistant sends only numeric metric snapshots, policy and authorized period references. It sends no user IDs, contact details, descriptions, receipts, proofs or transaction references. It runs after read transactions close. Gemini remains `gemma-4-26b-a4b-it`, REST v1beta, 10s deadline, shared 5/min caller limit, no retries/provider fallback. Output is untrusted advice; monthly data cannot confirm a leak or claim real-time detection.

## Tenant experience and fallback

Dashboard summary and `/tenant/utility-insights` show quantities, money and comparison status. Electricity, water and combined utility costs have separate charts; rent and other fees remain separate. Account-scoped queries clear with existing logout handling and invalidate on invoice SSE events. AI runs only on an explicit click, and suggestions reset when period/contract/source facts change. Loading, empty, access/error and insufficient-history states are explicit.

Owner-approved presentation update, 3 December 2026: the page also shows a monthly
invoice report modeled on the owner's reference image. The owner selected the
whole invoice: rent, electricity, water and other fees. Existing ledger amounts
feed the total, category doughnut and six-month column chart; these are billed
costs, not confirmed payments. Month navigation and chart columns select the same
authorized period and clear previous AI advice. Cost change compares only the
immediately preceding calendar month's issued invoice, separately from the
three-period consumption alert. Missing or non-positive previous totals have no
percentage comparison. Missing months have no invented zero amounts. The six-month
window ends at the latest issued period available in the response, and its total
labels how many months actually have invoices. Negative adjustments remain in
amounts and totals; negative categories or inconsistent totals suppress doughnut
shares rather than manufacture a distribution. The original consumption charts,
data-quality messages and explicit AI/manual fallback remain below the report.

Notification links resolve the authorized invoice before selecting its contract/period. Voided or unavailable periods show no invented statistics. Maintenance links pass an editable draft, validate its room against the caller's active contracts, and require the existing explicit submit action. Static checks remain available during provider failure; users should contact their landlord for further inspection rather than attempt electrical repairs.
