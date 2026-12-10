# Technician pilot API — approved task, 08/12/2026

> Addendum 10/12/2026: [repair costs and manual payment](repair-payments-api.md) extends RESULT with amount/QR, binds tenant acceptance to the approved report, and adds scoped technician financial summaries after job closure. Assigned work must use report review before handover. This supersedes the narrower report shape and absence of financial history below; ordinary job/media access still ends on closure.

This addendum implements the Product Owner's approved three-role pilot plan. It extends the internal system, preserves the existing maintenance state machine and manual landlord workflow, and does not reopen public registration or a marketplace. All routes require JWT and server-side role/resource checks. JSON is snake_case; IDs/keys are UUID; timestamps UTC. Page envelopes remain `items,page,page_size`, maximum page_size 100.

| Actor | Method and path | Input / response |
|---|---|---|
| Landlord | GET `/api/technicians` | Own roster; page/page_size, default20. Includes disabled technicians. |
| Landlord | POST `/api/technicians/provision` | `email,password,full_name,phone_number?`; 201 technician. Identity creates TECHNICIAN, Maintenance records one managing landlord. Password 12–1024 characters; never returned or logged. Duplicate normalized email409. |
| Landlord | POST `/api/technicians/{id}/disable` | `revision`; deactivates Identity and roster, ends current assignments transactionally. Repeating the immediately preceding disable is safe. Existing bearer tokens subsequently receive401; SSE disconnects after commit. |
| Landlord | GET `/api/maintenance-requests/{id}/assignment` | Current assignment or JSON `null`; no tenant access. |
| Landlord | POST `/api/maintenance-requests/{id}/assignment` | `technician_id,instructions,revision,submission_key`; 200 assignment. PROCESSING only, own active technician. Replaces old assignment atomically and retains history. |
| Landlord | POST `/api/maintenance-requests/{id}/assignment/revoke` | `revision,submission_key`; 204. Ends current assignment and increments workflow_revision. |
| Technician | GET `/api/technician-jobs` | Only current assignments in PROCESSING or AWAITING_CONFIRMATION; page envelope. |
| Technician | GET `/api/technician-jobs/{id}` | Minimal job: id, room_code, property_name, address, original_description, priority, status, workflow_revision, assignment. No tenant profile, contract, debt or AI context. |
| Technician | GET `/api/technician-jobs/{id}/work-reports` | Reports belonging to the current assignment only, paginated. |
| Technician | POST `/api/technician-jobs/{id}/work-reports` | `kind` PROGRESS/RESULT, `description` 1–2000, `media_ids?` max10 distinct own uploaded images for this request, `revision,submission_key`; 201 report. Remains PROCESSING. |
| Landlord | GET `/api/maintenance-requests/{id}/work-reports` | Full immutable report/review history for own request, paginated. |
| Landlord | POST `/api/maintenance-requests/{id}/work-reports/{report}/review` | `decision` APPROVED/REJECTED, `reason` 1–1000, `revision,submission_key`; 200 report. Only unreviewed RESULT on current assignment while PROCESSING. |

Technician shape: `id,user_id,landlord_id,full_name,phone_number,is_active,revision,created_at`. Assignment: `id,request_id,technician_id,instructions,assigned_by,created_at,ended_at`. Report: `id,assignment_id,author_id,kind,description,created_at,decision,review_reason,reviewed_at,media_ids`.

Approval appends an existing maintenance work-log entry using the technician's name and original report description, then moves the request to AWAITING_CONFIRMATION in the same transaction. Rejection leaves PROCESSING and records a reason. Neither technician submission nor landlord approval completes the request. The existing related tenant confirms COMPLETED or requests PROCESSING with a reason. Completion/cancellation/rejection by tenant ends assignment; reopening requires explicit reassignment. Old reports cannot be approved after reassignment.

Assignment/report/review commands serialize by managing landlord and use the existing room/workflow lock plus expected revision. Actor/key receipts are stored with the mutation: same key/payload replays, changed payload409, competing distinct commands at one revision yield one success and one409. A transport retry must retain the original key AND expected revision; after definitive409 the UI refetches and can submit a fresh command. Retries do not bypass current authorization.

Technician media is limited to currently assigned MAINTENANCE targets and image uploads. Target, uploader and immutable report linkage are checked server-side, including downloads. Report-bound images cannot be deleted even by landlord. Tenant cannot list/download technician images until an associated report is APPROVED. Landlord can inspect submitted/draft images; other technicians can only see approved evidence or their own uploads, within their current job. Revoked/closed/reassigned jobs return404 on detail, reports and image downloads.

A fail-closed technician HTTP allowlist permits only own identity/profile/password, runtime capabilities, jobs/reports, notifications and scoped media. Every other business/AI endpoint receives403. Identity reloads active account state for every bearer request. UI routing/menu/cache are supplementary controls, not authorization.

Notifications use the existing durable BEFORE_COMMIT writer and AFTER_COMMIT signals, source `maintenance_request`. TECHNICIAN_ASSIGNED, TECHNICIAN_UNASSIGNED, TECHNICIAN_REPORT, TECHNICIAN_REPORT_APPROVED and TECHNICIAN_REPORT_REJECTED are additive types. Reload reads durable notifications; SSE remains best effort.

Migration V32 expands the users role and notification type checks; adds Maintenance-owned technician, assignment, report, review, media-link and command-receipt tables. Partial unique index allows at most one active assignment/request. Reports/reviews/media links/receipts have SELECT+INSERT app grants only. V1–V31 remain unchanged. Existing repair work logs and tenant history remain intact.
