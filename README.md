# SmartRent

**Rental property management for landlords, tenants, and maintenance technicians.**

SmartRent is a Vietnamese-language web app for managing rental properties, from signing a lease and issuing the first bill to handling repairs and closing out a tenancy. Each role has a workspace for the records and tasks it is responsible for.

[Features](#features) · [Run locally](#run-locally) · [Screenshot gallery](#screenshot-gallery) · [Architecture](#architecture) · [Verification](#verification)

<a href="docs/assets/screenshots/02-landlord-overview.webp"><img src="docs/assets/screenshots/02-landlord-overview.webp" width="700" alt="SmartRent landlord dashboard showing tasks, room status, collections, and outstanding balances"></a>

*Landlord dashboard with sample data. Select the image to view it at full size.*

## Features

| Workspace | What you can do |
| --- | --- |
| **Landlord** | Manage properties, rooms, and tenant profiles. Prepare leases, track deposits, and handle renewals and move-out. Record meter readings, issue invoices, reconcile payments, and oversee repairs. |
| **Tenant** | Review leases, bills, and utility usage. Share transfer details, report issues with photos, coordinate repair appointments, and confirm whether the issue was resolved. |
| **Maintenance technician** | See assigned jobs, submit reports with photos and costs, and track repair payments recorded by the landlord. |

**Repairs.** A tenant reports an issue, the landlord assigns it, and the technician documents the work. The landlord reviews the report before the tenant accepts the repair or asks for further work. The history stays with the request.

**Payments.** Invoice and deposit QR codes provide bank transfer details. The landlord records funds received and any eligible transfers made to technicians. SmartRent tracks these payments; the bank moves the money.

**AI assistance.** Optional Gemini features suggest a repair category and priority, explain bills, and draft messages for review. The backend checks access to the relevant records before sharing context. Users review suggestions and can complete the same tasks manually when AI is unavailable.

SmartRent is an internal application for existing rental operations. Accounts are provided by the operator; public registration and rental listings are outside its scope.

## Run locally

You'll need **Java 21**, **Node.js 22 with npm**, and **Docker Compose**. On `main`, Docker Compose runs PostgreSQL. Run the Spring Boot API and Vite frontend in separate terminals.

1. **Configure the project.** Clone the repository. Follow the [backend setup guide](backend/README.md#local-database-and-normal-application-startup) to configure `.env` and generate local JWT keys. If you already have a database, follow the [backup instructions](backend/README.md#back-up-a-retained-database-before-applying-pending-migrations) before starting the API with pending migrations.
2. **Start PostgreSQL and the API.** From the repository root, start PostgreSQL. Then follow the backend guide to load the settings and launch the API on port `8080`.

   ```sh
   docker compose up -d --wait postgres
   ```

3. **Start the web app.** Open another terminal at the repository root:

   ```sh
   cd frontend
   npm ci
   npm run dev
   ```
4. **Sign in.** Open [http://127.0.0.1:5173](http://127.0.0.1:5173). If you're using a fresh development database, follow the [test account setup](backend/README.md#explicit-devtest-account-provisioning--b01c6-04). The main workflows run without a Gemini API key.

## Screenshot gallery

Expand a section to browse the screens, then select any image to view it at full size. The gallery uses sample data and illustrative QR codes. AI simulations and previews of features outside the current `main` release are labeled.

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

## Architecture

The React frontend calls a REST API served by a single Spring Boot application. Backend modules own their business rules and data access. The API checks both the user's role and their access to each record; Gemini requests go through a dedicated backend adapter.

| Area | Technology |
| --- | --- |
| Frontend | React, TypeScript, Vite, Tailwind CSS |
| Backend | Java 21, Spring Boot 3, Spring Security, JWT |
| Persistence | PostgreSQL, Spring Data JPA, Flyway |
| AI | Gemini API through a backend adapter |
| Testing | JUnit, Mockito, Testcontainers, Vitest, Playwright |
| Development and CI | Docker Compose, GitHub Actions |

See the [architecture guide](docs/chapter-05-software-architecture/01-architecture-design.md) for module boundaries and design decisions.

## Verification

The [release verification report](docs/ai-evidence/selected-release.md) records 241 passing backend tests, 176 frontend tests, and 20 browser scenarios with mocked APIs. It also documents six browser journeys against a running backend and disposable PostgreSQL databases, plus four successful database restores. The release checks used synthetic data; they did not include live bank transfers, live Gemini, or production acceptance.

| Check | Run locally |
| --- | --- |
| Backend and PostgreSQL integration | In `backend/`: `./mvnw --batch-mode --no-transfer-progress verify` |
| Frontend lint, tests, and build | In `frontend/` after `npm ci`: `npm run lint && npm run test:run && npm run build` |
| Browser journeys and backup recovery | From the repository root: `python3 scripts/verify-synthetic.py`. See the [acceptance workflow](.github/workflows/synthetic-acceptance.yml) for prerequisites. |

See [GitHub Actions](https://github.com/aanhtuan/SmartRent/actions) for hosted runs.

## Documentation

| Topic | Guides |
| --- | --- |
| Setup and troubleshooting | [Backend guide](backend/README.md) · [Frontend guide](frontend/README.md) |
| Rental and repair workflows | [Internal operations plan](docs/internal-operations-plan.md) · [Technician guide](docs/technician-pilot-guide.md) |
| API and data model | [API contracts](design/api/README.md) · [Database design](design/database/README.md) |
| Project and contributions | [Roadmap](docs/project-roadmap.md) · [Repository instructions](AGENTS.md) · [Development workflow](docs/agent-workflow.md) |
| CS2028 project evidence | [Implementation backlog](docs/chapter-06-ai-programming/implementation-backlog.md) · [Verification and AI evidence](docs/ai-evidence/README.md) |

No project-wide license is currently declared.
