# Architecture

**Status:** Approved for build (John, 2026-12-05). Contracts in `docs/contracts/` are DRAFT until
their cards land.

Visuals (private to John until he shares them):
- Architecture whiteboard: https://claude.ai/artifact/4d4mqoqW4WTKYZoVkbs9Wy
- UI design (10 screens, clickable): https://claude.ai/artifact/CcsZ5ZWPEqEQMjZTjfawyT

## 1. Shape in one paragraph

A React portal talks only to a gateway. Behind it, the **Account Service** is the portal's back end:
it owns service requests and the account activity feed, and calls the **Mock CIS** (a stand-in for a
legacy billing system of record) for balances, bills and payments. Service requests leave the
Account Service as events; the Mock CIS takes them into a **work queue** that an ops clerk confirms
or rejects, and publishes the result back as an event. Separately, a nightly **payment file** dropped
by SFTP lands in Blob storage, triggers the **Payment Processor** job, which posts each payment to the
CIS through a batch API and publishes `PaymentPosted`. A **Notification Worker** turns results and
payments into email commands on a Service Bus queue. Everything carries one correlation id.

## 2. Components

| Component | Lane | Owns | Talks to |
|---|---|---|---|
| **Portal** (`apps/portal`) — React + Vite + MUI | UI | Customer screens and the ops console (role-gated) | Gateway only |
| **Gateway** — nginx locally, APIM in Azure | Platform (nginx), Deploy (APIM) | Routing, CORS, rate limits; JWT validation in Azure | Account Service, Mock CIS |
| **Account Service** (`services/account-service`) — Spring Boot | Services | Service requests, request status, activity feed (schema `account`) | Mock CIS (sync REST), Event Hubs/Kafka |
| **Mock CIS** (`services/mock-cis`) — Spring Boot | Services | Accounts, balances, statements, payments ledger (schema `cis`); the confirmation work queue; payment-run read API | Event Hubs/Kafka; reads schema `payment_ops`; Account Service internal API (request details by reference, ADR-008) |
| **Notification Worker** (`services/notification-worker`) — Spring Boot | Services | Turning events into email commands; sending them | Kafka (consume), Service Bus (send and receive), SMTP |
| **Payment Processor** (`services/payment-processor`) — Spring Boot, run as a job | Data | File parsing, validation, quarantine, run records (schema `payment_ops`) | Blob, Mock CIS batch API, Kafka |
| **Postgres** | Data | One server, one schema per owning service, one database user per service | — |

A service reads or writes only its own schema, with one deliberate read-only exception: the Mock CIS
reads `payment_ops` to serve the ops payment-runs screen (`docs/contracts/database.md`).

## 3. Flows

### 3.1 Service request (start, stop, move) and confirmation

```
Portal ──POST /api/service-requests (Idempotency-Key)──▶ Gateway ──▶ Account Service
  Account Service: validate → insert request (SUBMITTED → CHECKED) → outbox row, same transaction
  Outbox relay ──ServiceRequested──▶ topic service-requests  (status → SENT_TO_BILLING)
  Mock CIS consumes ──▶ work-queue row (PENDING)
  Ops clerk (or auto-confirm) ──Confirm/Reject──▶ Mock CIS
  Mock CIS ──ServiceRequestConfirmed | ServiceRequestRejected──▶ topic service-request-results
  Account Service consumes ──▶ status CONFIRMED | REJECTED, activity row
  Notification Worker consumes ──▶ email command ──▶ Service Bus queue email-outbound ──▶ SMTP
Portal polls GET /api/service-requests/{id} for the timeline
```

- **Outbox pattern** in the Account Service, so a request is never saved without its event or
  published without being saved. The relay publishes keyed by the account id (events.md), so each account's
  events, and so each request's, stay in order.
- **Idempotency:** the portal sends an `Idempotency-Key` header; a repeat POST returns the original
  request. Every consumer de-duplicates on the event id.
- **Status timeline** maps to the Status screen: SUBMITTED, CHECKED, SENT_TO_BILLING (shown as
  "Waiting for confirmation" while current), CONFIRMED or REJECTED.

### 3.2 Nightly payment file

```
Bank (simulated) ──SFTP──▶ landing area ──▶ Blob container payments-inbox
  Local: the processor's watcher polls the container.  Azure: Event Grid BlobCreated ─▶ Logic App ─▶ start Container Apps job
Payment Processor: stream CSV → validate each row → batch POST /internal/payments:batch to Mock CIS
  (payment id is the idempotency key) → quarantine bad rows → record the run → archive the file
  ──PaymentPosted (one per posted row)──▶ topic payments
Account Service consumes ──▶ activity row        Notification Worker consumes ──▶ receipt email
```

- A payment is never posted twice: the CIS ledger has a unique key on the bank's payment id, and the
  batch API reports duplicates instead of inserting them; the processor quarantines those rows (never-exempt class, `.claude/CLAUDE.md`).
- A payment is never lost silently: every row ends as POSTED or QUARANTINED (duplicates included) in the run
  record, and the run's counts must add up to the file's row count.
- A file whose header is wrong is rejected whole (status REJECTED) and nothing is posted.

### 3.3 Notifications

Email commands go through Service Bus, not straight to SMTP, so a mail outage queues instead of
failing the consumer. After 5 delivery attempts a message goes to the dead-letter queue, which the
ops "Dead-lettered emails" tile counts.

## 4. Local and Azure, side by side

Every endpoint and credential comes from configuration, so the same images run in both columns.

| Concern | Local (`docker compose`) | Azure (Monday) |
|---|---|---|
| Portal hosting | Vite dev server, or nginx serving the build | Static Web Apps (free tier) |
| Gateway | nginx: routing and CORS | API Management, Consumption tier: `validate-jwt`, `rate-limit-by-key`, OpenAPI import |
| Services | containers | Container Apps (consumption); the processor as a Container Apps **job** |
| Identity | Keycloak with a seeded realm | Microsoft Entra ID free tenant, app roles |
| Event stream | Apache Kafka (KRaft) | Event Hubs Standard, Kafka endpoint (same Spring Kafka code) |
| Queue | a real Azure Service Bus **Basic** namespace (dev), connection from `.env`; the emulator only as an optional profile (it needs 8 GB+) | Service Bus Standard |
| Database | Postgres 16 | Azure Database for PostgreSQL Flexible Server, Burstable (stopped when idle) |
| Files | SFTP container + Azurite blob | Blob Storage; SFTP enabled only while demoing (billed hourly) |
| File trigger | watcher in the processor | Event Grid → Logic App (Consumption) → start job |
| Email | Mailpit (web UI shows sent mail) | logged by the worker |
| Secrets | `.env`, gitignored | Key Vault + managed identities; no connection strings in config |
| Tracing | OpenTelemetry Java agent → Jaeger (OTLP gRPC) | the same agent → Container Apps' managed OpenTelemetry agent → Application Insights (ADR-010) |
| Images | local build | Azure Container Registry |
| Fallback | — | Cloudflare tunnel in front of the local stack (ADR-006) |

## 5. Security

- **Every service validates the JWT itself**, even behind the gateway (defence in depth); APIM also
  validates in Azure. Customer endpoints take the account from the validated token's account claim
  (default `account_id`, name set by configuration, admin-set and never user-editable), never from
  the URL or body. Ops endpoints require the `ops-admin` role. Internal endpoints accept only service
  tokens (table below). Details: `docs/contracts/account-api.md`.
- **Internal audiences** (the one home; both internal yaml files and the Keycloak/Entra cards point
  here). A user token on any `/internal/**` path is 403, and an internal token on `/api/**` is 403.

  | Audience | Role | Served by | The only client(s) holding it |
  |---|---|---|---|
  | `account-api` | `customer`, `ops-admin` (user roles) | Account Service, Mock CIS (`/api/**`) | the portal (user sign-in) |
  | `cis-internal` | `cis.internal` | Mock CIS (`/internal/**`) | Account Service, Notification Worker, Payment Processor |
  | `account-internal` | `account.internal` | Account Service (`/internal/**`) | Mock CIS only |

  Locally each is a Keycloak client with its secret from `.env` (never the realm export); in Azure a
  managed identity with an Entra app-role assignment.
- **The local realm** (NIS-21; `local/keycloak/demo-utility-realm.json`, imported on every fresh
  start; the one home of these names). Realm `demo-utility`; issuer
  `http://<STACK_HOST>:<KEYCLOAK_PORT>/realms/demo-utility` (what the browser sees; containers fetch
  keys from `http://keycloak:8080/...`). All four roles are realm roles (`realm_access.roles`).

  | Client id | Kind | Audience it adds | Role its service account holds | Secret (`.env`) |
  |---|---|---|---|---|
  | `portal` | public, auth code + PKCE S256 only | `account-api` | (users: `customer` or `ops-admin`) | none |
  | `account-service` | confidential, client credentials only | `cis-internal` | `cis.internal` | `ACCOUNT_SERVICE_CLIENT_SECRET` |
  | `notification-worker` | confidential, client credentials only | `cis-internal` | `cis.internal` | `NOTIFICATION_WORKER_CLIENT_SECRET` |
  | `payment-processor` | confidential, client credentials only | `cis-internal` | `cis.internal` | `PAYMENT_PROCESSOR_CLIENT_SECRET` |
  | `mock-cis` | confidential, client credentials only | `account-internal` | `account.internal` | `MOCK_CIS_CLIENT_SECRET` |

  Users (password `DEMO_USER_PASSWORD`): `jordan` (Jordan Rivera, `customer`, `account_id`
  0000-1234-56) and `ops` (Avery Patel, `ops-admin`, no account). `account_id` is admin-only in the
  user profile. The portal client's redirect URI, post-logout URI and web origin, and the gateway's
  CORS origin, are the stack's own `PORTAL_ORIGIN` (`http://<STACK_HOST>:<PORTAL_PORT>`). Login by
  email, registration, password reset and Keycloak's event log listener are off (no typed email in
  a log).
- **No secrets in the repo.** Locally `.env` (gitignored, with `.env.example`); in Azure Key Vault and
  managed identities. Secret scanning with push protection is on.
- **No customer data in logs:** log ids, never names, addresses or emails.
- The never-exempt class (secrets, authorization bypass, payments posted twice or lost, customer data
  leaks) is defined in `.claude/CLAUDE.md` and `docs/process/card-review.md`.

## 6. Observability

- One **correlation id** per customer action: the W3C trace id of the request's server span, which the
  OpenTelemetry agent continues from an incoming `traceparent` or starts itself (ADR-010). It is carried
  into events as the CloudEvents `traceparent` extension (the outbox relay makes it current around each
  send, so the Kafka hop continues the trace) and shown on the Status screen as the support reference.
- Structured JSON logs (Spring Boot's logstash format) with level, logger, `trace_id` and `span_id`.
  Ids only, never names, addresses or emails, in logs and in spans (NIS-22 checked both).
- **The settings, the one list (NIS-22).** The agent is in every service image; everything else is env.

  | Setting | Local (compose) | Azure (Container Apps, NIS-30) |
  |---|---|---|
  | `OTEL_EXPORTER_OTLP_ENDPOINT` | `http://jaeger:4317` | injected by the managed agent |
  | `OTEL_EXPORTER_OTLP_PROTOCOL` | `grpc` (the agent's default is http/protobuf) | injected (gRPC) |
  | `OTEL_SERVICE_NAME` | `spring.application.name`; `payment-watcher` set | one per app |
  | `OTEL_LOGS_EXPORTER` | `none` (Jaeger takes traces only) | `otlp` |
  | `OTEL_METRICS_EXPORTER` | `none` | `none` (the destination takes none) |
  | `OTEL_PROPAGATORS` | `tracecontext` (no baggage) | `tracecontext` |
  | `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED` | `false` (no trace per timer tick) | `false` |
  | `LOGGING_STRUCTURED_FORMAT_CONSOLE` | `logstash` | `logstash` |
  | `OTEL_JAVAAGENT_ENABLED` | unset (on); `false` turns the agent off | unset (on) |

  Never turn on the agent's HTTP header capture (it would record `Authorization`), JDBC parameter
  capture, or MDC and argument capture in its logback appender.
- Health: Spring Actuator `/actuator/health` (liveness and readiness) on each service.

## 7. Where the services we are not using would fit

| Not used | Where it would fit |
|---|---|
| Azure Data Factory | Bulk extracts from the CIS to a data lake for analytics; not on the transactional path. |
| Azure Batch | CPU-heavy parallel work (rate modelling, bill calculation runs); the payment file is I/O-bound, so a Container Apps job is enough. |
| App Service | A valid host for the Spring Boot services; Container Apps chosen for scale-to-zero and jobs (ADR-001). |
| SAP | Finance and work management; would integrate through the same event and API patterns as the Mock CIS. |
| A managed file transfer product | Replaces the SFTP container; adds partner management, PGP and audit. The pipeline after landing is unchanged. |

## 8. Repository layout

A sketch of the main folders. Which lane owns each path is in `docs/process/lanes.md` (the one home); the lane tags below are a guide and lanes.md wins where they differ.

```
apps/portal/                    React + Vite + MUI (UI lane)
services/pom.xml                Maven parent (Java 21, Spring Boot 3.x)
services/account-service/       (Services lane)
services/mock-cis/              (Services lane)
services/notification-worker/   (Services lane)
services/payment-processor/     (Data lane)
services/*/src/main/resources/db/migration/   Flyway migrations (Data lane designs, owner service runs)
contracts/                      account-api.openapi.yaml (gateway), cis-internal.openapi.yaml (internal),
                                events/*.schema.json, redocly.yaml (machine-readable contracts)
infra/                          Bicep + azure.yaml (azd) (Deploy lane)
local/                          compose support: nginx, keycloak realm (Platform lane); sample-files/ (Data lane)
docker-compose.yml
tools/                          lanes, board, dev scripts (Platform lane)
docs/                           this folder
backlog/                        the board
```
