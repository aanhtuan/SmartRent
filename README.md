# SmartRent

**Internal rental management for landlords, tenants, and maintenance technicians.**

SmartRent brings room records, leases, utility bills, payments, and repairs into one Vietnamese-language web app. Landlords manage rental operations, tenants follow their own rental records, and technicians report work on assigned jobs.

[What you can do](#what-you-can-do) · [Run locally](#run-locally) · [Screenshot gallery](#screenshot-gallery) · [Verification](#verification)

<a href="docs/assets/screenshots/02-landlord-overview.webp"><img src="docs/assets/screenshots/02-landlord-overview.webp" width="700" alt="SmartRent landlord dashboard showing tasks, room status, collections, and outstanding balances"></a>

*Landlord dashboard with sample data.*

## What you can do

| Role | Main workflows |
| --- | --- |
| **Landlord** | Manage properties, rooms, and tenant profiles; prepare leases and handle deposits, renewals, and move-out; record utility readings, issue invoices, and reconcile received payments; assign repairs and review work. |
| **Tenant** | View leases, invoices, and utility usage; submit transfer details; report issues with photos, coordinate repair appointments, and confirm the result or request further work. |
| **Technician** | View assigned jobs, submit repair reports with photos and costs, and track payments recorded by the landlord. |

**Repair workflow:** tenant reports an issue → landlord assigns it → technician submits a report → landlord reviews the work → tenant confirms the result. The landlord then records any eligible repair payment made outside SmartRent. Invoice and deposit QR codes assist bank transfers; the landlord confirms received funds.

**Optional Gemini assistance** suggests how to classify a repair request, explains billing details, or drafts text for review. The backend checks access and sends only the relevant context. Users confirm submissions and payments; manual workflows remain available when AI is unavailable.

SmartRent is designed for existing rental operations. Accounts are provided internally; there is no public registration or rental marketplace.

## Run locally

Use **Java 21**, **Node.js 22 with npm**, and **Docker Compose**. On `main`, Compose runs PostgreSQL; Spring Boot and Vite run separately.

1. Follow the [backend setup guide](backend/README.md#local-database-and-normal-application-startup) to configure `.env` and JWT keys, start PostgreSQL, and launch the API on port `8080`. Back up an existing database before applying migrations.
2. Open a second terminal at the repository root and start the web app:

   ```sh
   cd frontend
   npm ci
   npm run dev
   ```
3. Open [http://127.0.0.1:5173](http://127.0.0.1:5173). On a fresh development database, use the [opt-in test account setup](backend/README.md#explicit-devtest-account-provisioning--b01c6-04). No Gemini key is needed for the core workflows.

## Screenshot gallery

Expand a role and click a preview to see it full size. Screenshots use sample data and illustrative QR codes. Simulated AI results are labeled. Screens marked *Local preview* show work outside the current `main` release.

<details>
<summary>Sign-in and Account</summary>

| Screen | Preview |
| --- | :---: |
| **Internal Sign-in** — One sign-in screen for landlords, tenants, and maintenance technicians. | <a href="docs/assets/screenshots/01-sign-in.webp"><img src="docs/assets/screenshots/01-sign-in.webp" width="440" alt="Internal Sign-in"></a> |
| **Account Profile** — View your profile and open the password change form. | <a href="docs/assets/screenshots/35-account-profile.webp"><img src="docs/assets/screenshots/35-account-profile.webp" width="440" alt="Account Profile"></a> |

</details>

<details>
<summary>Landlord Workspace</summary>

| Screen | Preview |
| --- | :---: |
| **Operations Overview** — See tasks, room status, collections, and outstanding balances at a glance. | <a href="docs/assets/screenshots/02-landlord-overview.webp"><img src="docs/assets/screenshots/02-landlord-overview.webp" width="440" alt="Operations Overview"></a> |
| **Management Analytics** — Compare monthly collections, occupancy, and outstanding balances by room. *Local preview.* | <a href="docs/assets/screenshots/03-landlord-statistics.webp"><img src="docs/assets/screenshots/03-landlord-statistics.webp" width="440" alt="Management Analytics"></a> |
| **Property List** — Manage rental properties, addresses, and operating status. | <a href="docs/assets/screenshots/04-landlord-properties.webp"><img src="docs/assets/screenshots/04-landlord-properties.webp" width="440" alt="Property List"></a> |
| **Property Details** — See the rooms in a property, including rent, floor area, and maximum occupancy. | <a href="docs/assets/screenshots/05-landlord-property-detail.webp"><img src="docs/assets/screenshots/05-landlord-property-detail.webp" width="440" alt="Property Details"></a> |
| **Room Management** — Filter by property and room status, then jump to a lease or record meter readings. | <a href="docs/assets/screenshots/06-landlord-rooms.webp"><img src="docs/assets/screenshots/06-landlord-rooms.webp" width="440" alt="Room Management"></a> |
| **Tenant Account Management** — Find tenant profiles, create accounts, lock access, and reset passwords. *Local preview.* | <a href="docs/assets/screenshots/07-landlord-tenants.webp"><img src="docs/assets/screenshots/07-landlord-tenants.webp" width="440" alt="Tenant Accounts"></a> |
| **Lease List** — Filter leases by status, review rent and deposits, and open lease documents. | <a href="docs/assets/screenshots/08-landlord-contracts.webp"><img src="docs/assets/screenshots/08-landlord-contracts.webp" width="440" alt="Lease List"></a> |
| **Lease Document** — Review lease terms and signatures, then print or save the document as a PDF. | <a href="docs/assets/screenshots/09-landlord-contract-document.webp"><img src="docs/assets/screenshots/09-landlord-contract-document.webp" width="440" alt="Lease Document"></a> |
| **Deposits and Handover** — Track the deposit, request confirmation from both parties, and proceed with handover. | <a href="docs/assets/screenshots/17-landlord-contract-lifecycle.webp"><img src="docs/assets/screenshots/17-landlord-contract-lifecycle.webp" width="440" alt="Deposits and Handover"></a> |
| **Renewal and Move-out** — Create a follow-on lease or propose a move-out statement with deposit refunds and deductions. | <a href="docs/assets/screenshots/37-landlord-checkout.webp"><img src="docs/assets/screenshots/37-landlord-checkout.webp" width="440" alt="Renewal and Move-out"></a> |
| **Utility Meter Readings** — Record readings by room and billing period, then generate draft invoices. | <a href="docs/assets/screenshots/10-landlord-utilities.webp"><img src="docs/assets/screenshots/10-landlord-utilities.webp" width="440" alt="Utility Meter Readings"></a> |
| **Invoices and Outstanding Balances** — Track due dates, collections, and unpaid amounts by charge. | <a href="docs/assets/screenshots/11-landlord-invoices.webp"><img src="docs/assets/screenshots/11-landlord-invoices.webp" width="440" alt="Invoices and Outstanding Balances"></a> |
| **Invoice Reconciliation** — Record payments received and allocate them to rent, utilities, or service charges. | <a href="docs/assets/screenshots/36-landlord-invoice-reconciliation.webp"><img src="docs/assets/screenshots/36-landlord-invoice-reconciliation.webp" width="440" alt="Invoice Reconciliation"></a> |
| **Maintenance Requests** — Filter requests by status, review their priority, and accept new requests. | <a href="docs/assets/screenshots/12-landlord-maintenance.webp"><img src="docs/assets/screenshots/12-landlord-maintenance.webp" width="440" alt="Maintenance Requests"></a> |
| **Technician Management** — Create technician accounts, view the roster, and lock access when needed. | <a href="docs/assets/screenshots/13-landlord-technicians.webp"><img src="docs/assets/screenshots/13-landlord-technicians.webp" width="440" alt="Technician Management"></a> |
| **Assignments and Reports** — Assign or reassign a job and include instructions for the technician. | <a href="docs/assets/screenshots/15-landlord-repair-assignment.webp"><img src="docs/assets/screenshots/15-landlord-repair-assignment.webp" width="440" alt="Assignments and Reports"></a> |
| **Repair Payment Records** — Review the tenant's confirmation, repair cost, and sample QR code before recording a transfer. | <a href="docs/assets/screenshots/31-landlord-repair-payment.webp"><img src="docs/assets/screenshots/31-landlord-repair-payment.webp" width="440" alt="Repair Payment Records"></a> |
| **Landlord Notifications** — Open leases or maintenance requests directly from a notification. | <a href="docs/assets/screenshots/14-landlord-notifications.webp"><img src="docs/assets/screenshots/14-landlord-notifications.webp" width="440" alt="Landlord Notifications"></a> |
| **AI Work Summary** — See which records need attention and open the source records. *Simulated AI output.* | <a href="docs/assets/screenshots/16-landlord-work-inbox-ai.webp"><img src="docs/assets/screenshots/16-landlord-work-inbox-ai.webp" width="440" alt="AI Work Summary"></a> |

</details>

<details>
<summary>Tenant Workspace</summary>

| Screen | Preview |
| --- | :---: |
| **Tenant Overview** — See tasks, your current room, invoices, and this month's utility usage. | <a href="docs/assets/screenshots/18-tenant-overview.webp"><img src="docs/assets/screenshots/18-tenant-overview.webp" width="440" alt="Tenant Overview"></a> |
| **My Leases** — Review lease dates, status, and rental history. | <a href="docs/assets/screenshots/19-tenant-contracts.webp"><img src="docs/assets/screenshots/19-tenant-contracts.webp" width="440" alt="My Leases"></a> |
| **My Invoices** — Browse invoices by period and see how much is still due. | <a href="docs/assets/screenshots/20-tenant-invoices.webp"><img src="docs/assets/screenshots/20-tenant-invoices.webp" width="440" alt="My Invoices"></a> |
| **Invoice Details and QR Code** — Review itemized charges, the outstanding balance, and a sample bank transfer QR code. | <a href="docs/assets/screenshots/21-tenant-invoice-qr.webp"><img src="docs/assets/screenshots/21-tenant-invoice-qr.webp" width="440" alt="Invoice Details and QR Code"></a> |
| **AI Assistant for Invoices** — Get an invoice explanation and move a draft reply into the message editor for review. *Simulated AI output.* | <a href="docs/assets/screenshots/33-tenant-context-ai.webp"><img src="docs/assets/screenshots/33-tenant-context-ai.webp" width="440" alt="AI Assistant for Invoices"></a> |
| **Utility Analytics** — See the cost breakdown, compare billing periods, and track usage. | <a href="docs/assets/screenshots/22-tenant-utilities.webp"><img src="docs/assets/screenshots/22-tenant-utilities.webp" width="440" alt="Utility Analytics"></a> |
| **Utility Troubleshooting** — Follow basic checks even when the AI service is unavailable. | <a href="docs/assets/screenshots/34-tenant-utility-fallback.webp"><img src="docs/assets/screenshots/34-tenant-utility-fallback.webp" width="440" alt="Utility Troubleshooting"></a> |
| **My Maintenance Requests** — Review previous requests or open the form to report a new issue. | <a href="docs/assets/screenshots/23-tenant-maintenance.webp"><img src="docs/assets/screenshots/23-tenant-maintenance.webp" width="440" alt="My Maintenance Requests"></a> |
| **AI-assisted Issue Reporting** — Preview the suggested category, priority, and follow-up questions before submitting. *Simulated AI output.* | <a href="docs/assets/screenshots/24-tenant-maintenance-ai.webp"><img src="docs/assets/screenshots/24-tenant-maintenance-ai.webp" width="440" alt="AI-assisted Issue Reporting"></a> |
| **Repair Appointments and Messages** — Review the agreed repair appointment and messages exchanged in the request. | <a href="docs/assets/screenshots/26-tenant-repair-coordination.webp"><img src="docs/assets/screenshots/26-tenant-repair-coordination.webp" width="440" alt="Repair Appointments and Messages"></a> |
| **Repair Confirmation** — Review the outcome and work log, leave feedback, and confirm the repair or request more work. | <a href="docs/assets/screenshots/27-tenant-repair-acceptance.webp"><img src="docs/assets/screenshots/27-tenant-repair-acceptance.webp" width="440" alt="Repair Confirmation"></a> |
| **Tenant Notifications** — Receive invoice notices and alerts when utility usage rises sharply. | <a href="docs/assets/screenshots/25-tenant-notifications.webp"><img src="docs/assets/screenshots/25-tenant-notifications.webp" width="440" alt="Tenant Notifications"></a> |

</details>

<details>
<summary>Technician Workspace</summary>

| Screen | Preview |
| --- | :---: |
| **My Jobs** — View assigned jobs, including the property and room that need service. | <a href="docs/assets/screenshots/28-technician-jobs-desktop.webp"><img src="docs/assets/screenshots/28-technician-jobs-desktop.webp" width="440" alt="My Jobs"></a> |
| **Repair Report** — Describe the work, attach photos, enter the cost, and provide a sample QR code. | <a href="docs/assets/screenshots/29-technician-report-desktop.webp"><img src="docs/assets/screenshots/29-technician-report-desktop.webp" width="440" alt="Repair Report"></a> |
| **Costs and Payments** — Track reported costs, payment status, and the transfer reference recorded by the landlord. | <a href="docs/assets/screenshots/30-technician-payment-history-desktop.webp"><img src="docs/assets/screenshots/30-technician-payment-history-desktop.webp" width="440" alt="Costs and Payments"></a> |
| **Technician Notifications** — Follow new assignments, feedback on reports, and payment updates. | <a href="docs/assets/screenshots/32-technician-notifications-desktop.webp"><img src="docs/assets/screenshots/32-technician-notifications-desktop.webp" width="440" alt="Technician Notifications"></a> |

</details>

## Architecture and stack

| Layer | Technology |
| --- | --- |
| Web app | React, TypeScript, Vite, Tailwind CSS |
| API | Java 21, Spring Boot 3, Spring Security, JWT |
| Data | PostgreSQL, Spring Data JPA, Flyway |
| AI | Gemini API through a backend adapter |
| Verification | JUnit, Mockito, Testcontainers, Vitest, Playwright, GitHub Actions |

The React app uses a REST API backed by a single modular Spring Boot application. The backend enforces role and record access, owns database writes, and mediates all Gemini calls.

## Verification

The internal workflows are implemented on `main`. The [selected release report](docs/ai-evidence/selected-release.md) records backend and frontend suites plus six browser journeys against disposable PostgreSQL, with four verified database restores. Those results use synthetic data; production deployment, live bank transfers, and live Gemini were outside that verification.

| Check | Run locally |
| --- | --- |
| Backend tests and PostgreSQL integration | In `backend/`: `./mvnw --batch-mode --no-transfer-progress verify` |
| Frontend checks | In `frontend/` after `npm ci`: `npm run lint && npm run test:run && npm run build` |
| Browser and database recovery | From the repository root: `python3 scripts/verify-synthetic.py`; see the [acceptance workflow](.github/workflows/synthetic-acceptance.yml) for prerequisites. |

See [GitHub Actions](https://github.com/aanhtuan/SmartRent/actions) for hosted runs.

## Documentation

| Topic | Guide |
| --- | --- |
| Local setup | [Backend](backend/README.md) · [Frontend](frontend/README.md) |
| Rental and repair workflows | [Internal operations](docs/internal-operations-plan.md) · [Technician guide](docs/technician-pilot-guide.md) |
| Design and API | [Architecture](docs/chapter-05-software-architecture/01-architecture-design.md) · [API contracts](design/api/README.md) · [Database design](design/database/README.md) |
| Project and contribution | [Roadmap](docs/project-roadmap.md) · [Repository instructions](AGENTS.md) · [Development workflow](docs/agent-workflow.md) |
| CS2028 project evidence | [Implementation backlog](docs/chapter-06-ai-programming/implementation-backlog.md) · [Verification and AI evidence](docs/ai-evidence/README.md) |

No project-wide license is currently declared.
