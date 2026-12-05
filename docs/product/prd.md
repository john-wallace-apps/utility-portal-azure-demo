# PRD-lite: Utility Self-Service Portal (Azure demo)

**Status:** Approved (John, 2026-12-05)
**Owner:** John (product and project manager)
**Deadline:** Tuesday 2026-12-08, end of day. The demo is the deliverable.

## 1. Why we are building this

This is a hands-on prep project for an interview with a utility's new digital-platform team, which
oversees an external build team and plans to bring the work in-house. It is a thin, working slice of
the kind of platform that team would govern: a customer self-service portal on Azure, a Java Spring
Boot service tier, event-driven integration with a legacy system of record, and a nightly
file-based payment pipeline.

It has two goals, in this order:

1. **Hands-on Azure.** John is experienced with most of the stack except Azure. Every Azure service
   in scope is used for real, not described.
2. **A demo and a story.** A 10–15 minute walkthrough that shows the architecture working end to
   end, plus the governance around it (contracts, review, CI, security scanning), which is the job.

The brand is invented ("Demo Utility Co."). Nothing here imitates a real utility, and all data is
sample data.

## 2. Users

| User | What they need |
|---|---|
| **Customer** (signed in) | See their balance, bills and payments; start, stop or move gas service; follow a request until it is confirmed. |
| **Ops clerk** (`ops-admin` role) | Work the queue of service requests waiting on the billing system (confirm or reject); see nightly payment-file runs and the rows that were quarantined. |

## 3. Scope

### In scope

- **Sign in** with OIDC: Keycloak locally, Microsoft Entra ID (free tenant) in Azure. Roles
  `customer` and `ops-admin`.
- **Account overview**: amount due, last payment, service status, account activity feed (service
  requests and posted payments, newest first).
- **Billing**: current bill, statement history, payment history showing which bank file each payment
  arrived in.
- **Service request wizard**: choose Start, Stop or Move; type-specific details; shared review;
  submit. Start is limited to existing, signed-in customers adding an address.
- **Request status**: a timeline (submitted, checked, sent to billing system, waiting for
  confirmation, confirmed or rejected) that advances as events arrive.
- **Mock CIS work-queue console** (ops): pending requests pulled off the event stream; Confirm or
  Reject publishes the result; an auto-confirm switch for unattended demos.
- **Nightly payment file**: a CSV dropped by SFTP lands in Blob storage, triggers processing, posts
  payments idempotently, quarantines bad rows, and publishes `PaymentPosted`. An ops screen shows the
  runs and the quarantined rows.
- **Notifications**: confirmation and payment emails sent through a Service Bus queue with a
  dead-letter queue (Mailpit locally; logged in Azure).
- **Governance**: OpenAPI and event contracts, PR per card with an independent review, GitHub
  Actions CI, CodeQL, Dependabot, secret scanning with push protection.
- **Observability**: end-to-end traces with one correlation id from the portal through the events
  (OpenTelemetry; Jaeger locally, Application Insights in Azure).

### NOT DOING

Each with what happens if we do nothing:

- **Real payments ("Pay now")**: shows the "Not in this demo" snackbar. *If we do nothing:* the
  demo shows payments arriving by bank file, which is the integration story; card payments are a
  separate PCI integration nobody would expect in a weekend.
- **New-customer onboarding** (identity verification, credit check, deposit). *If we do nothing:*
  Start service covers existing customers; the step-1 banner says so.
- **Azure Data Factory, Azure Batch, App Service, SAP.** *If we do nothing:* each has a one-line
  answer for where it would fit (`docs/architecture/architecture.md` §7).
- **A real managed file transfer product.** An SFTP container stands in. *If we do nothing:* the
  pattern (drop, land, trigger, process, archive) is the same.
- **SonarQube, a full test pyramid, 80% coverage.** CodeQL covers static analysis; each service has
  unit and Testcontainers tests; one Playwright test drives the move flow. *If we do nothing:* the
  README states the relaxed bar and why.
- **Mobile layouts beyond "nothing breaks at phone width".**

## 4. Scale targets

Two sets, on purpose. The **build** is demo-scale. The **design targets** are what we would size a
real utility portal for, and are the numbers to discuss in the interview. They are assumptions for a
large regional utility, not figures from any real company.

| | Build (demo) | Design target (assumed) |
|---|---|---|
| Customer accounts | ~50 seeded | 1,000,000 |
| Concurrent users | a handful | 20,000 at peak (bill-due days, storm outages) |
| Burst requests/second at the gateway | — | 2,000 |
| Sustained requests/second | — | 300 |
| Service requests per day | dozens | 15,000 (moves peak at month end) |
| Payment file rows per night | 50–2,000 | 200,000, processed within 15 minutes |
| Request submitted → visible on status page | < 2 s | < 2 s p95 |
| Confirmation → customer email | < 1 min | < 5 min p95 |

What the design targets drive: Container Apps scale rules on HTTP concurrency and Kafka lag;
partitions on the event hubs keyed by account id (ordering per account); the payment processor
streams the file in batches instead of loading it whole; APIM rate limits per subscription; the
legacy CIS is shielded by the queue, so a slow CIS slows confirmations, not the portal.

## 5. Milestones

| Milestone | Target | Done when |
|---|---|---|
| **Sat — foundation, then lanes** | Saturday night | Process tooling ported; scaffold, CI and contracts landed and counselled; all four lanes building. |
| **Sun — end to end locally** | Sunday night | `docker compose up` runs the move flow from portal to confirmation email, and a payment file from drop to posted, with traces. |
| **Mon — on Azure** | Monday 6 PM (decision point) | Portal on Static Web Apps, services on Container Apps behind APIM, Entra sign-in, Event Hubs, Service Bus, Postgres, Blob + Logic App. If not serving by 6 PM, switch to the tunnel fallback (ADR-006). |
| **Tue — demo** | Tuesday night | Demo script rehearsed; README and docs final. |

## 6. Success

- The demo runs end to end on Azure (or on the tunnel fallback, said plainly).
- John can explain every Azure service in the build from having configured it.
- Every card landed through a PR with an independent review recorded on the card.
