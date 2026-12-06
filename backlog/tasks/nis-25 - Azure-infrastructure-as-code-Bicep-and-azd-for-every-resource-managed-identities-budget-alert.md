---
id: NIS-25
title: >-
  Azure infrastructure as code: Bicep and azd for every resource, managed
  identities, budget alert
status: In Progress
assignee:
  - deploy
created_date: '2026-12-05T05:34:59Z'
updated_date: '2026-12-06 05:13'
labels:
  - mon
dependencies:
  - NIS-2
priority: medium
ordinal: 4200
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-26, NIS-27, NIS-28, NIS-29.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: flagged. Counsel: yes. Plan on this card before code.

Gated: creating resources needs John's word. One `azd up` builds: resource group, Log Analytics + Application Insights, ACR, Container Apps environment with the three services and the processor job, Static Web Apps, PostgreSQL Flexible (Burstable), Event Hubs Standard with the three hubs, Service Bus Standard with `email-outbound`, Storage with the payment containers, Key Vault, user-assigned managed identities with least-privilege role assignments, and a budget alert. `azd down` removes it all.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 azd up from a clean subscription succeeds; azd down removes everything
- [ ] #2 No connection string or secret in Container Apps settings; services authenticate with managed identity where the SDK supports it, else Key Vault references
- [ ] #3 Role assignments are least-privilege (reviewed by the security seat)
- [ ] #4 Budget alert configured
- [ ] #5 Counsel (Operator and Compliance and security) convened
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (Deploy, nisource-interview-a4, 2026-12-06 00:40 ET)

**Still wanted?** Yes. If we do nothing, nothing runs on Azure on Monday. Four Deploy cards and NIS-29 (Logic App) wait on it, and Azure hands-on is goal one.

**Scope.** `azure.yaml` plus `infra/main.bicep` (subscription scope) and small modules. One `azd provision` creates, in `rg-upd-<env>`:
- Log Analytics and App Insights, ACR Basic.
- Key Vault (RBAC mode).
- Four user-assigned identities: account-service, mock-cis, notification-worker, payment-processor.
- Event Hubs Standard with the six hubs from `contracts/events/topics.json`.
- Service Bus Standard with `email-outbound`.
- Storage with `payments-inbox` and `payments-archive`.
- PostgreSQL Flexible B1ms with database `utility`.
- A Container Apps environment with three apps and the processor job.
- Static Web Apps Free.
- A resource-group budget.

Apps start on a placeholder image. `azure.yaml` lists every service, so `azd deploy` later builds the real images (`services/Dockerfile`, `MODULE` build arg; the portal to SWA).
**Done means:** every resource provisioned on John's subscription, with what-if and the ARM checks green. What answered is read back from Azure (resource list, role assignments, a placeholder revision healthy). `azd down --purge` is proven once, then provisioned again.
**AC #1 reworded (John to agree):** "azd provision from a clean subscription succeeds; azd down --purge removes everything". Why: a real-image `azd up` cannot pass before NIS-26 (Entra) and NIS-34 (DB roles). The services fail fast without JWT settings and their DB login, on purpose. Full `azd up` with real images is NIS-30's evidence.

**Goal.** Monday: Azure (ADR-006, 6 PM decision). Goal one: hands-on with every Azure service in scope.

**Approach.**
- `infra/main.bicep`: names from `uniqueString(subscription, env, location)`; region from the azd env (eastus2, as the dev namespace). Modules in `infra/modules/`: monitoring, registry, keyvault, identities, eventhubs, servicebus (reused), storage, postgres, containerapps (env, apps, job), staticweb, budget.
- **One home for topics.** The Event Hubs module reads `topics.json` with `loadJsonContent`: hubs, partitions and DLT retention (7 days; source hubs 1 day). Role assignments come from the same file's `producer`/`consumers`:
  - the producer gets Azure Event Hubs Data Sender on its hub;
  - each consumer gets Data Receiver on the hub and Data Sender on `<hub>.dlt` (consumers write the DLT, events.md "Poison messages");
  - no namespace-wide Send role (NIS-14 counsel, never-exempt 2/4).
  
  So "only payment-processor sends on payments" is derived, never typed twice.
- **Service Bus.** Reuse `modules/servicebus.bicep` with sku Standard. Split `disableLocalAuth` into its own param, default true (NIS-33 review F4). notification-worker gets Data Sender and Data Receiver scoped to the queue. Env names proposed to NIS-18: `SERVICEBUS_NAMESPACE` (host) and `SERVICEBUS_QUEUE`.
- **Storage.**
  - `isHnsEnabled: true`, decided now because it is one-way: NIS-29's SFTP-on-blob runbook needs it.
  - `allowSharedKeyAccess: false`, no public blob access, TLS 1.2.
  - Blob soft delete 7 days.
  - payment-processor gets Storage Blob Data Contributor scoped to each of the two containers.
  - Job env: `PAYMENT_SOURCE=blob`, `PAYMENT_STORAGE_ENDPOINT`, the two container names, `AZURE_CLIENT_ID`; no connection string (NIS-20 counsel a-f).
- **Postgres.**
  - Flexible v16, B1ms, 32 GB, password auth, database `utility`, `require_secure_transport` on.
  - Public access with the AllowAzureServices rule, plus an optional deployer-IP rule for NIS-34's bootstrap run.
  - The admin and three service passwords are azd-generated `@secure` params (`@metadata azd generate`; kept in `.azure/`, gitignored) and written to Key Vault. Never an output.
  - Apps get JDBC URL `...:5432/utility?sslmode=require` (direct 5432, never PgBouncer: NIS-19 counsel 2). The password is a Container App secret that references Key Vault through the app's identity.
- **Key Vault.** Each identity gets Key Vault Secrets User scoped to its own secret only, not the vault. The deployer (azd `principalId`) gets Secrets Officer on the vault (NIS-34 reads the admin password) and Blob Data Contributor on the inbox (to drop test files).
- **Container Apps.**
  - account-service and mock-cis: external ingress on 8080. notification-worker: no ingress.
  - All three run min 1 replica (Kafka consumers must stay up), at 0.5 vCPU / 1 Gi.
  - The processor is a manual-trigger job: replicaRetryLimit 1, timeout 30 min. Container Apps retries any non-zero exit; the job's contract has only 0 and 1, so this is "retry on 1" (NIS-19 counsel 4).
  - Mock CIS `SEED=true`, fixed for the database's life (NIS-16 review).
  - JWT_* and CIS token settings are params, empty until NIS-26.
  - Every app pulls from ACR with its own identity (AcrPull). ACR admin user off.
- **Budget.** `Microsoft.Consumption/budgets` at resource-group scope (so `azd down` takes it), $25 a month. Alerts at 50%, 80% and 100% actual, and 100% forecast. The contact email comes from the azd env (`BUDGET_EMAIL`), never committed.
- **Outputs.** Names, endpoints and FQDNs only. No key, password, connection string or `listKeys`.

**Options considered.**
1. Hand-written Bicep in small modules: **chosen**. Readable for John's interview and reviewable line by line, and it teaches each resource.
2. Azure Verified Modules: perhaps half the lines, but opaque defaults, a registry dependency, and less to learn.
3. Terraform: not azd-native, and the project chose azd.

On the Mock CIS ingress, see Conflicts.

**Reversibility.**
- Storage HNS is one-way, so it is decided above.
- Key Vault names are soft-deleted for 7 days. Purge protection stays off, so `azd down --purge` frees them.
- Postgres data is lost on down. That is fine: seed only, never real data.
- The rest is redeployable.

**What already knows this.**
- Sources:
  - `topics.json`: hubs, partitions, DLT, producer and consumers. Used as the one home.
  - architecture.md §4 and §5: the services in scope, the internal-audience table.
  - database.md: the database `utility`, logins `account_svc`, `cis_svc` and `payment_svc`, bootstrap by NIS-34.
  - Each service's `application.yml`: the env names.
  - `modules/servicebus.bicep`: the queue settings.
- Holders: compose holds the local env for the same names (Platform). This card holds the Azure env for them. The env names are owned by the services' yml; this card copies them, it decides none.
- Inherited rules: no connection strings (CLAUDE.md); one role per service, never the admin (ADR-005); SEED fixed for a database's life; direct 5432 for Flyway; processor exit codes.

**Forest signals and grade.** The forest tool is not adopted in this repo (`tools/forest/` absent), so this is judgement. Concern "env per service" is in compose and Bicep, 2 places: MINOR, unavoidable (one per column of architecture §4). Concern "topic rights": 1 place (derived from `topics.json`): CLEAN.

**Debt.**
- Adds: the second copy of env wiring (Azure beside compose). It is priced; the yml names are the contract.
- Removes: the Service Bus module's coupled `disableLocalAuth`.

**NOT DOING.**
- APIM (NIS-27), Entra registrations (NIS-26), DB roles and bootstrap (NIS-34), the deploy pipeline (NIS-28), Logic App and Event Grid (NIS-29). Each is its own card.
- VNet and private endpoints. If we do nothing: Postgres, Event Hubs, Service Bus and Storage take public network traffic, gated by Entra RBAC or strong passwords and TLS. That is acceptable for a sample-data demo, and it is a talking point in the interview.
- Mock CIS DLT and dead-letter readers (NIS-17 decides what the tile reads). If we do nothing: the ops dead-letter tile can't read counts on Azure until a reader role is added.
- Wiring the infra check into CI (`.github/` is Platform's). If we do nothing: the ARM checks run locally and in review only.
- Kafka managed-identity auth in the services' code: a seam with Services and Data, below. Not built here.

**The way out.** None: this card refuses no user anything.

**Conflicts with the project's principles.**
1. **Event Hubs auth.** Per-topic Send (never-exempt 2/4) needs RBAC per hub. SAS can't give a client two hubs' rights in one Kafka connection string. So Event Hubs takes managed identity only (`disableLocalAuth: true`). The four Kafka services then need OAUTHBEARER via Entra: the Spring Cloud Azure Kafka support (`spring-cloud-azure-starter`, which auto-configures it for `*.servicebus.windows.net:9093`). That is code in Services' and Data's paths. **Proposal: a seam card in Services, with a line on a Data card for the processor.** If we do nothing: no service talks to Event Hubs on Azure, and the move flow stops at SENT_TO_BILLING.
2. **Mock CIS ingress.** The NIS-16 note says internal-only, reached through APIM for /api/ops/**. But APIM Consumption has no VNet and cannot reach internal-only ingress. Options:
   - (a) External ingress. Mock CIS already validates every JWT and audience itself (architecture §5), so /internal/** stays 403 to user tokens. **Recommended.**
   - (b) APIM Developer tier with a VNet: about $50 a month and a 30-60 minute deploy.
   - (c) Route ops through account-service: a contract and code change.
   
   Goes to John with the plan.

**For the implementer.**
- Never-exempt 1: no secret in an output, a param default, the repo or a log. `.azure/` stays gitignored. Don't `cat` env files.
- Never-exempt 2/4: Send per hub, never namespace-wide.
- Key Vault access per secret.
- No connection string in any app setting.
- Fake brand: tags and names `upd`, no real utility name.
- Gated: the first `azd provision`/`azd up` and the `azd down` cycle need John's word in this session.

**Tests (flagged: infra identity, Key Vault).**
- `infra/tests/test-arm.sh` compiles `main.bicep` and asserts on the ARM JSON with jq:
  - no secret-shaped output;
  - no container env value holding `AccountKey`, `SharedAccessKey` or `Password=`, and secrets only by `keyVaultUrl`;
  - `disableLocalAuth` true on Event Hubs and Service Bus; `allowSharedKeyAccess` false; ACR admin off;
  - no Owner, Contributor or User Access Administrator role;
  - every Event Hubs Sender assignment scoped to a hub, one sender identity per source hub, matching `topics.json`;
  - the budget present.
- `bicepconfig.json` makes the secure-value and output-secret linter rules errors.
- Each guard proven by deleting it and watching the test fail; recorded here.
- Driven: `az deployment sub what-if`, then (gated) `azd provision`, reading back `az role assignment list` and the revision state.

**Size band.** L (301-1,000 code lines; Bicep about 600-800). **Re-plan trigger:** about 2,000 code lines, or review round 3.

**Counsel.** Yes (M+, Azure, identity): core four + Operator + Compliance and security.

**Local prerequisite.** `azd` is not installed: `brew install azd` (a local tool, free).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 13:05 ET, seam note from NIS-5 (event contracts; Services, nisource-interview-58; John agreed its counsel). The one home for these identities is architecture.md §5 (internal-audience table), landing in NIS-5's PR: build from it.
- SIX event hubs from contracts/events/topics.json: service-requests, service-request-results, payments, plus each `.dlt`. Each has 3 partitions (each DLT equal to its source); DLT retention is 7 days.
- Locally (compose): Kafka auto-create OFF, with the six topics created explicitly from the same topics.json.

2026-12-05 13:40 ET, seam note from NIS-16 (Services, nisource-interview-9d), relayed by Platform: the Mock CIS Container App's ingress is internal-only; only /api/ops/** reaches it, through APIM (NIS-27). Its env: JWT_ISSUER_URI, JWT_JWK_SET_URI, JWT_ROLE_CLAIM=roles, CIS_INTERNAL_AUDIENCE, USER_AUDIENCE, CIS_DB_URL, CIS_DB_USER, CIS_DB_PASSWORD (Key Vault), SEED. A blank JWT setting fails startup on purpose.

2026-12-05 14:51 ET, deploy note from NIS-16's review (Services, nisource-interview-9d), recorded by Platform: once a database has been seeded (SEED=true), starting the Mock CIS with SEED unset or false fails Flyway validation ('applied migration not resolved locally: seed') and the container crash-loops. Keep SEED=true for the whole life of any seeded database, the Azure demo included.

2026-12-05 15:32 ET, from NIS-19 counsel (Data, nisource-interview-3a; synthesis bf9e7ca), recorded by Platform:
(1) Compose creates no Kafka topics today, so 'payments' auto-creates with 1 partition while Topics.PARTITIONS says 3. The local half of this card's topics item (auto-create off, the six topics created from contracts/events/topics.json) fixes it; until then local partition counts are wrong. If we do nothing: local ordering and consumer tests run on 1 partition.
(2) The processor job runs Flyway for payment_ops on start (with no PAYMENT_FILE it migrates, drains the outbox and exits 0). It needs a direct 5432 connection, not PgBouncer in transaction mode.
(4) Job exit codes: 0 = finished, a duplicate run, or no file; 1 = work left undone, so a retry or re-run of the same bytes finishes it. Set the job's retry policy on 1 only.

2026-12-05 16:28 ET, note from NIS-33 (dev Service Bus namespace; Platform). Reuse infra/modules/servicebus.bicep (sku 'Standard'), don't write a second module: it is the one home of the email-outbound queue settings. Leave queueRules empty (its default): that turns disableLocalAuth on, so the namespace takes managed identity only. It outputs namespaceHost. Pick the worker's Azure env names with NIS-18 (namespace host plus queue name; the dev SAS strings carry EntityPath). Region and names go in the env's own params, never module defaults. Mock CIS (NIS-17) may need a data-plane reader for the dead-letter count.

2026-12-05 20:54 ET, from NIS-33's review (F4), for reusing infra/modules/servicebus.bicep in Azure: (1) disableLocalAuth is empty(queueRules), so adding even one reader rule turns SAS (and the root Manage key) on for the whole namespace. Split it into its own parameter (default true) before adding any rule in Azure. (2) The module doesn't check rights values; tools/dev/test-servicebus.sh 1b greps single-line arrays and 'Manage' only. A multi-line rights array with Send and Listen together would pass. Add an @allowed-style check or tighten the grep if you add rules.

2026-12-05 21:33 ET (Platform, 7a), from Services' NIS-14 counsel (never-exempt class 2/4): Event Hubs Send rights per topic by managed identity. Only payment-processor may Send on payments; only account-service on service-requests; only mock-cis on service-request-results. Consumers trust the topic, so if we do nothing anyone able to send on payments writes PAYMENT rows into any account's feed. No namespace-wide Send role.

2026-12-05 21:41 ET (Platform, 7a), from Data's NIS-20 counsel (payment-file ingress on Blob): (a) isHnsEnabled on the storage account if Blob SFTP is demoed (one-way setting: decide before first deploy); (b) both containers payments-inbox and payments-archive in Bicep (the job does not create them); (c) Storage Blob Data Contributor for the job's user-assigned identity, scoped to those two containers; (d) AZURE_CLIENT_ID on the job (DefaultAzureCredential fails without it for a user-assigned identity); (e) blob soft delete on, so the inbox delete is undoable; (f) job env PAYMENT_SOURCE=blob, PAYMENT_STORAGE_ENDPOINT, PAYMENT_INBOX_CONTAINER, PAYMENT_ARCHIVE_CONTAINER, no connection string.
<!-- SECTION:NOTES:END -->
