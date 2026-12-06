---
id: NIS-25
title: >-
  Azure infrastructure as code: Bicep and azd for every resource, managed
  identities, budget alert
status: In Progress
assignee:
  - deploy
created_date: '2026-12-05T05:34:59Z'
updated_date: '2026-12-06 17:53'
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

2026-12-06 00:23 ET (Deploy, a4). Correction: the plan's header says 00:40 ET; it was written at 00:13 ET.

## Senior Counsel — plan (2026-12-06)

**Seats.** Investigator; the core four; Operator (Azure resources, a job, cost); Compliance and security (Key Vault, identity, endpoints exposed beyond the machine). Reports: `docs/evidence/NIS-25/counsel/*.md` (in the PR). Worktree checked before and after: only the report files changed.

**Facts that changed the plan (Investigator).**
- The subscription is **Pay-As-You-Go with no spending limit**, not a free trial. Remaining credit is unknown, and John's "ok" rested on the trial premise.
- The subscription is not clean: it holds AccountSystem (a VM in eastus), NetworkWatcherRG and `rg-upd-dev`.
- **`rg-upd-<env>` with env `dev` collides with `rg-upd-dev`**: NIS-33's dev Service Bus, needed by the tunnel fallback until 2026-12-09.
- Seven resource providers are NotRegistered.
- azd is installed (1.40.1; I installed it during the run).
- CI already scans all of `infra/` via `test-servicebus.sh` (1a fails on `listKeys`).
- The mock-cis Kafka env and all of notification-worker's env are not on main yet.
- NIS-17 AC #5 and NIS-27 say account-service `/internal/**` is internal ingress only, the same conflict as the Mock CIS.
- ADR-002 says "Spring Kafka only".

**Agreement (every seat).**
- The Bicep design is sound: send rights per hub, derived from `topics.json`.
- Managed identity for Kafka is forced, since SAS would need a namespace-wide Send (never-exempt 2/4).
- Fix the RG collision.
- `dev-servicebus.bicep` must pass `disableLocalAuth: false` in the same PR.
- Re-ask John on cost before any provision.
- The Kafka OAUTHBEARER seam card is the real Monday risk: file it now.
- External ingress is acceptable, because each service validates the token itself; no seat found a bypass.

**Splits.**
- **VALUE (John): cost.** Operator's estimate (±30%, list prices from memory): about $2/day with apps at min 0, about $6/day with real images at one replica, so Sunday to Tuesday night is $10-15. A budget only emails, late.
- **VALUE (John): ingress for both apps.** External on account-service and mock-cis; APIM becomes a bypassable layer and the guard is each service's token check. Option (c), ops through account-service, only if Entra can't restrict internal roles (Security).
- **FACT/VALUE: Postgres auth.** Architect: decide passwords-from-Key-Vault now, in an ADR. Pragmatist: keep passwords and record it, since NIS-34 has the question open. Compatible: ADR-009 records it; NIS-34 can still move to Entra by its own card.
- **No SAFETY SPLIT.**

**Slope.** The breadth is fine, since every resource has a consumer. The danger is the card absorbing other cards' decisions (Pragmatist). The Architect grades "how X authenticates to Y in Azure" **MAJOR** (4+ places across 5 cards): encapsulate it now.

**Recommendation: the plan plus these changes.**
1. RG name `rg-upd-app-<env>`, env `demo`. `main.bicep` fails on env `dev`; `test-arm.sh` asserts it.
2. `dev-servicebus.bicep` passes `disableLocalAuth: false`; `test-servicebus.sh` asserts it. Tell the NIS-17 holder, who edits the same file.
3. **RE-FRAME (Architect), recommended:** ADR-009 plus an auth table in architecture.md §4, in this PR. Its contents:
   - data planes accept Entra only, with per-resource roles;
   - Kafka uses the Azure OAuth callback, settings from env, and the jar added once in `services/messaging`;
   - Postgres passwords live in Key Vault for the demo;
   - ingress is external, with the token audience check as the guard.
   
   Amend ADR-002's "Spring Kafka only" by reference.
4. Cost and capacity limits in Bicep, asserted:
   - apps min 0 replicas until NIS-30, max 1;
   - Event Hubs 1 TU, auto-inflate off;
   - Log Analytics daily cap 1 GB;
   - Key Vault soft-delete retention 7 days;
   - an empty `BUDGET_EMAIL` fails the deploy.
   
   Plus a $25 subscription budget, kept after `azd down` (it sees the AccountSystem VM), beside the RG budget.
5. Container Apps logs go to the `azure-monitor` destination with a diagnostic setting: no `listKeys` (Security, Risk).
6. Hand back what other cards own:
   - no Key Vault client-secret slots (NIS-26);
   - no deployer-IP firewall rule (NIS-34);
   - no env names that are not in a service's yml on main (each app's env is one array, so the card that adds a name adds a line).
   
   Also: identities keyed by `topics.json` service names, with a test; role GUIDs in one place; `AZURE_CLIENT_ID` on every app.
7. `test-arm.sh` also checks names: any env matching `PASSWORD|SECRET|KEY` (except `AZURE_CLIENT_ID`) must be a Key Vault-backed secret. The App Insights connection string is a named exemption. Ask Platform for a one-line CI step.
8. Password drift (Risk, Operator): azd keeps generated passwords in the checkout's `.azure/`. Mitigations:
   - run azd from one recorded checkout;
   - note to NIS-34: its bootstrap resets each role's password from Key Vault on every run.
9. Evidence hygiene: never commit `azd env get-values`, `.azure/*`, `az keyvault secret show`, `--show-values`, a `--debug` run, the budget email or the subscription id.
10. The placeholder deploy proves: provision, Key Vault references resolve, revisions start (read the restart counts). It does not prove ACR pull, Event Hubs, Service Bus, Blob or JWT: those are NIS-30's evidence.
11. AC #1 reworded: "azd provision into rg-upd-app-<env> succeeds; azd down --purge removes the group (the subscription budget is kept on purpose)".
12. Register the seven providers before the first provision.

**Notes to other cards** (to write after John's answers):
- NIS-17, NIS-27: ingress.
- NIS-18: log the email command id, never the address or body (never-exempt 4).
- NIS-28: the pipeline identity needs role-assignment rights.
- NIS-34: passwords from Key Vault, reset every run.
- NIS-26: "assignment required" on the internal apps.

**Dropped.**
- User advocate's "keep one replica always": the Operator's min 0 until NIS-30 wins on cost; NIS-30 sets one for the demo.
- Operator's "stop Postgres when idle": saves about $0.40/day and makes apps crash-loop.
- Architect's size estimate (600-800) vs the Pragmatist's (900-1,300): the band stays L, with the re-plan trigger at about 2,000.

**Mechanism.** A gated-step premise ("free trial") was asked without checking it. One line in my own practice: read `az account show` (quotaId, spendingLimit) before any Azure cost question. No new rule.

changed: RG naming, the dev Service Bus default, the cost question, ADR-009 with the auth table, the cost caps, the key-free log destination, the hand-backs, the name-based secret test, evidence hygiene, AC #1 wording.
became: the plan plus items 1-12, pending John's answers on cost, ingress, Postgres auth and the seam card.
counsel paid: yes. It caught the fallback's resource-group deletion, a false cost premise, the dev namespace breakage and a CI failure, all before code.

Waiting on John: cost go-ahead on PAYG, ingress, Postgres auth, the Kafka seam card.

2026-12-06 00:27 ET (Deploy, a4), seam note from Services (nisource-interview-60, NIS-17) about the Mock CIS in Azure. How each item lands:
(1) New env (KAFKA_BOOTSTRAP_SERVERS, ACCOUNT_SERVICE_INTERNAL_URL, ACCOUNT_INTERNAL_TOKEN_URI/CLIENT_ID/CLIENT_SECRET/SCOPE, optional AUTO_CONFIRM_POLL_MS ~5000 and OUTBOX_POLL_MS). Each is wired once it is in mock-cis's yml on main (counsel item 6). CLIENT_SECRET waits on NIS-26's token decision, then comes in as a Key Vault reference. ACCOUNT_SERVICE_INTERNAL_URL is account-service's environment-internal FQDN, never APIM.
(2) minReplicas 1 for the Mock CIS: set by NIS-30 when the real images go in. Placeholders stay at 0 (Operator cost cap).
(3) mock-cis Receiver on service-requests, Sender on service-request-results and service-requests.dlt: already what the topics.json derivation produces.

2026-12-06 00:36 ET (Deploy, a4). John's words, to the four counsel questions: "1. yes. Do you need me to setup anything on Azure? 2. yes 3. yes 4. yes".
(1) Provision on Pay-As-You-Go: about $2/day with placeholders, about $6/day with real images, a $25 budget on the subscription (kept after down) and on the RG, the seven providers registered. Torn down after the demo (Tue night/Wed, his word then).
(2) External ingress on account-service and mock-cis; the guard is each service's token audience check.
(3) Postgres passwords in Key Vault (ADR-009); NIS-34 resets each role's password from Key Vault on every run.
(4) Created NIS-60 (Kafka to Event Hubs with managed identity, once in services/messaging; Services; due Mon noon); NIS-30 now depends on NIS-60 and NIS-34.
Next: build per the plan plus counsel items 1-12. Waiting on John for the budget email only, before the first provision.

2026-12-06 00:53 ET (Deploy, a4). Built and opened PR #31 at 0cd3d9a. test-arm.sh all pass; guards 23/23 proven by deletion (docs/evidence/NIS-25/guard-proofs.out); test-servicebus.sh pass; lint clean; az deployment sub what-if Succeeded, 64 creates, 13 Event Hubs grants each on one hub matching topics.json. Size: 983 code (Bicep comments count as code), L. Reviewer round 1 running. Next: azd provision (gated, John said yes), which waits on John's budget email; then the azd down --purge rehearsal and re-provision. azd runs from the worktree ../wt/NIS-25 (its .azure/ holds env demo).

2026-12-06 00:54 ET (Deploy, a4). Platform's agreement (nisource-interview-03), copied as asked: "yes to the CI step for NIS-25. Please add it in PR #31 yourself, with Platform's agreement (copy this onto NIS-25's card). Conditions: 1. in the tools job next to test-servicebus.sh, run as bash infra/tests/test-arm.sh (macOS bash 3.2: test with /bin/bash locally). 2. If Bicep isn't on the runner, az bicep install in a separate named step before it. 3. Keep it sign-in free: no azure/login and no secrets in ci.yml. 4. If ci.yml conflicts with main at merge, rebase onto it; don't drop anyone's step."
Done in 0408208: an 'Install Bicep' step, then bash infra/tests/test-arm.sh; /bin/bash 3.2 run locally: all pass. This commit is after round 1's head (0cd3d9a), so it goes to the next round.

2026-12-06 01:13 ET (Deploy, a4)

## Review dispositions — round 1 (1a09eb2..0cd3d9a)
Reviewer type: reviewer (confirmed). PR #31.
- F1 test-arm.sh never checks the Key Vault, Blob or Service Bus grant scopes: FIXED in f8c686d. A per-role scope check (secret, container, queue); only AcrPull and the deployer's Secrets Officer may sit on a whole registry or vault. Guards proven: kv-secret-scope, blob-scope, sb-scope.
- F2 the secret guards miss a {name, value} container secret and multi-line env entries: FIXED in f8c686d. perl over apps.bicep fails a lower-case secret name with value: (one line or several); any upper-case env name line not in one-line form fails. Proven: secret-with-value, env-multiline.
- F3 provision not run at 0cd3d9a, and the template can't provision: FIXED in f8c686d and cda6e04. Event Hubs grants scope the created hubs (ARM rejected an existing copy: "defined multiple times"); Postgres pinned to centralus (B1ms refused in eastus2 by SkuNotAvailable, unpinned and in zone 1; centralus took it), server name pg-upd-<token>-cus. Re-proven: grant-ns-scope. Provision evidence follows on this card.
- F4 every provision resets the job to the placeholder image (it exits 0, so nothing posts): FIXED in f8c686d. paymentProcessorExists plus an existing lookup; the azure.yaml postprovision hook sets PAYMENT_PROCESSOR_JOB_EXISTS. Proven: job-image-reset.
- F5 http://mock-cis vs allowInsecure false may redirect: GAP. Check from inside the environment needs the real image (curl): written in infra/README.md for NIS-30. If we do nothing: CIS calls may fail on Azure until a one-line fix (https or allowInsecure on the internal hop).
- F6 1-day source hubs with consumers at min 0: FIXED in f8c686d. Source hubs keep 7 days (Standard max, no extra cost).
- F7 an empty AZURE_KEY_VAULT_NAME regenerates passwords: FIXED in the runbook (infra/README.md: azd env refresh before any retry); set before this card's second provision.
- F8 role propagation can fail a first provision: GAP, recorded in the runbook. If we do nothing: one retry.
- F9 queue rules with local auth left off fail silently: FIXED in f8c686d. test-arm checks every Service Bus deployment (Azure and dev): queue rules imply disableLocalAuth false. Proven: sas-rules-no-auth.
- F10 App Insights connection string in app settings: FIXED. A row in ADR-009 names the exemption (an ingestion key, not a credential).
- F11 budget start date in a later month: GAP. If we do nothing: a re-provision in January may fail on the subscription budget; the demo is in December.
- Dropped: SEED/JAVA_OPTS on apps that don't read them (reviewer's own DROP).
- CodeQL: configured, never analysed this PR (it didn't merge cleanly). Now merged with main in b0f7029 (no force push; the classifier refused one), so CI and CodeQL run on the new head.
- examined (reviewer's list, verbatim): the card, the PR body, azure.yaml, infra/main.bicep, main.parameters.json, bicepconfig.json, resources.bicep, the six modules under infra/modules/, the dev-servicebus.bicep diff, test-arm.sh, the guard-proofs script and its output, the ADR-009 and ADR-002 diffs, architecture.md and the knowledge-base and journal diffs, topics.json, every service's application.yml, services/Dockerfile, ci.yml, the security counsel report; commands: git diff --stat on the range; test-arm.sh, test-servicebus.sh and the guard proofs at 0cd3d9a; 5 scope and secret mutations in scratch copies; a secret, GUID and email scan of the diff; gh pr checks and gh pr view; the CodeQL alerts and analyses calls; the inner /code-review high run.
Region note: Postgres runs in centralus, everything else in eastus2. Told John.

2026-12-06 01:20 ET (Deploy, a4). Driven: azd provision on John's subscription (env demo, run from ../wt/NIS-25).
- Attempt 1 (00:56): failed. Event Hubs hubs were 'defined multiple times' (the existing copies for grant scopes), and Postgres B1ms was refused in eastus2 (SkuNotAvailable). 8 resources created; re-adopted by attempt 2.
- Postgres probes, each a single-module deploy: eastus2 zone 1 also refused. centralus Succeeded, with server pg-upd-<token>-cus; the provision then set its admin password from Key Vault.
- Attempt 2 (01:13, at cda6e04 with AZURE_KEY_VAULT_NAME set first): SUCCESS in 4 min 54 s. Read back what answered:
  - 20 resources in rg-upd-app-demo.
  - Event Hubs Standard, capacity 1, autoInflate false, disableLocalAuth true, Kafka on. Six hubs, 3 partitions, 168 h retention.
  - Live role assignments per hub: diff against topics.json is EMPTY (13 grants: Send only producer to hub and consumer to .dlt). Namespace-scope grants: 0.
  - Service Bus Standard, disableLocalAuth true.
  - Storage: HNS true, shared key false, public blob false.
  - Key Vault: RBAC, retention 7; four secrets (names only read).
  - Postgres: centralus, B1ms, v16, Ready, password auth, database utility present.
  - Budgets: upd-demo-budget-subscription 25 and upd-demo-budget-rg-demo 25.
  - account-service, mock-cis and notification-worker: provisioning Succeeded, Running; revision Healthy, 1 replica, restarts 0, min 0, max 1. db-password is a keyVaultUrl secret on both DB apps, which proves each identity reads its own secret (a revision fails provisioning otherwise).
  - Job payment-processor: Manual, retry 1, timeout 1800, keyVaultUrl secret. azd env PAYMENT_PROCESSOR_JOB_EXISTS=true (postprovision hook ran).
  - https://<account-service fqdn>/ answered 200 (the placeholder).
- Not proven here (NIS-30): ACR pull, Event Hubs, Service Bus, Blob, JWT.
Next: review round 2 (delta); the azd down --purge rehearsal and re-provision wait on John's word (deleting the group is gated).

2026-12-06 11:44 ET (Deploy, a4). SUBSCRIPTION CHANGE. The provision above landed on the CLI's existing sign-in: 'Azure subscription 1' under john@skymill.com (tenant johnskymill.onmicrosoft.com). I had not checked whose account that was. John set up a Free Trial for this project: 'Azure subscription' under nisource@appsincorporated.com (tenant nisourceappsincorporated.onmicrosoft.com), quotaId FreeTrial_2014-09-01, spending limit ON.
John's words, to the questions (free account; delete the Skymill copy after the new provision; rg-upd-dev stays on Skymill until Wed; provision into the new subscription; then delete): "you should use the nisource@appsincorporated.com as the account to send email to rather than john@appsincorporated.com 1. ok 2. ok 3. ok 4. yes 5. yes".
Done: providers registered in the new sub. The old azd env was renamed locally to demo-skymill. A fresh env demo targets the new sub, with BUDGET_EMAIL set to the nisource address. Provision 3 is running. Next: read back; then delete rg-upd-app-demo and the upd-demo-budget-subscription budget from the Skymill subscription only (rg-upd-dev and the AccountSystem VM stay).

2026-12-06 12:05 ET (Deploy, a4). Provision 3, into John's Free Trial ('Azure subscription', nisource@appsincorporated.com; spending limit On), at b1eac4a, fresh azd env demo: SUCCESS in 9 min 18 s. Read back:
- 18 resources: 3 apps, job, environment, ACR, Postgres, Event Hubs, App Insights, Key Vault, 4 identities, Log Analytics, Service Bus, Storage, SWA. The Skymill copy had 2 more, auto-created by App Insights (smart detection rule and action group).
- Live Event Hubs grants: diff against topics.json EMPTY (13).
- Event Hubs capacity 1, local auth off, autoInflate off. Service Bus local auth off. Storage HNS on, shared key off.
- Postgres centralus B1ms Ready (centralus kept: it is proven, and an eastus2 retry would cost a probe and a template change for 20-30 ms).
- Key Vault: the four secrets.
- Budgets upd-demo-budget-subscription and upd-demo-budget-rg-demo at 25, alerting the nisource address.
- Apps: provisioning Succeeded, Running, min 0 / max 1, a keyVaultUrl secret on the two DB apps. account-service answered 200 on its FQDN; its revision is Healthy with 1 replica. Job: Manual, retry 1, placeholder.
- The preprovision hook ran (JOB_EXISTS set from a real check: false in the fresh env).
Skymill teardown (John: \"yes\"): checked the target first, rg-upd-app-demo held only this card's 20 resources. Deleting the subscription budget and the group, with --subscription named. rg-upd-dev, AccountSystem and NetworkWatcherRG untouched.

## Review dispositions — round 2 (0cd3d9a..cda6e04)
Reviewer: reviewer type. Verdict: no FIX NOW. CI green on cda6e04 (tools job ran Install Bicep and test-arm: all pass). CodeQL: 0 open alerts (analysed merge f1e0639).
- F1 a stale PAYMENT_PROCESSOR_JOB_EXISTS after azd down (PLAUSIBLE, DEFER): FIXED anyway in b1eac4a. A preprovision hook sets the flag from a real check (round 3 F1 reopens it).
- F2 a value-first secret bypasses the guard: FIXED in b1eac4a. Every element of every literal secrets array must be keyVaultUrl, no value. Proven: secret-value-first.
- F3 guard-proofs.out was stale: FIXED in b1eac4a. Regenerated, 31/31 PROVEN.
- F4 dead availabilityZone param: FIXED in b1eac4a (removed). The region literal stays, documented.
- F5 the job-image guard only checks for a mention of the flag: DROPPED (reviewer's DROP; it catches the plain revert).
- Inner 2 (self-referencing existing job): DROPPED by the reviewer on evidence (languageVersion differs from the Event Hubs case).
- Inner 7 (BlobInbox.java fetch wraps RuntimeException and drops the cause): ROUTED Data. It came in through the merge from NIS-61 (PR #30), outside this card.
- examined (reviewer's list, verbatim): reviewer.md, code-review.md, card-review.md, the card, the PR body, azure.yaml, main.bicep, main.parameters.json, resources.bicep, modules/apps.bicep, eventhubs.bicep, postgres.bicep, test-arm.sh, guard-proofs.sh and .out, infra/README.md, the ADR-009 diff, ci.yml, .gitignore; gh pr view; git diff --stat; git log --first-parent; git show --remerge-diff b0f7029; test-arm, test-servicebus, guard-proofs; az bicep build of both heads plus jq; 1 mutation; secret/GUID/email grep; CodeQL alerts and analyses; gh pr checks and the tools job log; azd version; /code-review high.

## Review dispositions — round 3 (cda6e04..b1eac4a)
Reviewer: reviewer type. Verdict: one FIX NOW. Fixing it needs a round 4, a gated step: asked John.
- F1 the preprovision hook asks the az default subscription, not azd's target, and fails open (any error sets false, and provision writes the placeholder over the real job image): OPEN, FIX NOW. Proposed, per the reviewer's smaller design: delete paymentProcessorExists, the existing lookup and the hook. The job image becomes a param from azd env PAYMENT_PROCESSOR_IMAGE (default the placeholder), which NIS-28's pipeline writes. Net deletion; no az call, no subscription question.
- F2 the 'keep the deployed image' (*Exists=true) path never ran, a possible circular dependency (PLAUSIBLE): REJECTED on evidence. az deployment sub what-if on the Free Trial, all four *Exists=true: Succeeded, Deploy 62, Ignore 1, no circular-dependency error.
- F3 the guard sees only literal secrets arrays: GAP. If we do nothing: a secrets list built with a ternary or concat() escapes test-arm.sh; none exists today, and review reads every one.
- F4 the old SECRETS check is now redundant: DROPPED (reviewer's DROP); remove it when the file is next touched.
- Inner 6 (list-keys proof line lost its ERROR: prefix): DROPPED by the reviewer (checked by hand: the build fails on the linter).
- P1 the round 2 and 3 dispositions on the card: done here. P2 stale PR body: to fix before merge. P3 PR conflicts with main (journal and knowledge base): merge main in, no force push, before merge.
- CodeQL: no analysis at b1eac4a yet (conflict); to read after the merge-in.
- examined (reviewer's list, verbatim): the card, the PR body, azure.yaml, modules/postgres.bicep, modules/apps.bicep (secrets and the job section), main.bicep, main.parameters.json, resources.bicep, test-arm.sh lines 1-55, guard-proofs.sh and .out, code-review.md, card-review.md, reviewer.md; gh pr view; git diff --stat and diff; test-arm, test-servicebus, guard-proofs; two mutations in a scratch clone; az bicep build plus jq; az account show with a bogus AZURE_SUBSCRIPTION_ID; az containerapp job show (GET); CodeQL alerts and analyses; check-runs for b1eac4a; mergeable state; git merge-tree against main; /code-review high.

2026-12-06 12:22 ET (Deploy, a4). John's words, to 'a fourth review round on the deletion that replaces the hook?' and 'rehearse azd down --purge on the Free Trial and provision again?': "1. yes 2. yes".
Round 3 F1: FIXED in ee? (see PR). The job image is now the param paymentProcessorImage, from azd env PAYMENT_PROCESSOR_IMAGE (written by NIS-28; empty means the placeholder). paymentProcessorExists, the existing lookup and the preprovision hook are removed (net -13 lines). test-arm and its guard proof are updated; 31/31 PROVEN. Main merged in at 2788521 (no force push). Round 4 is running. Next: the azd down --purge rehearsal, then re-provision.
For NIS-28: write PAYMENT_PROCESSOR_IMAGE (azd env, or the pipeline's parameter) when it pushes the processor image.

2026-12-06 12:29 ET (Deploy, a4), from Services (nisource-interview-bb). NIS-17 has landed on main, so mock-cis now reads KAFKA_BOOTSTRAP_SERVERS (no default) plus ACCOUNT_SERVICE_INTERNAL_URL and ACCOUNT_INTERNAL_TOKEN_URI/CLIENT_ID/CLIENT_SECRET/SCOPE. apps.bicep at 2788521 does not wire them yet. Harmless while the placeholders run; the real mock-cis image would fail at start. They are wired in NIS-30, with the real images and min replicas 1, so PR #31 needs no fifth review round:
- mock-cis: KAFKA_BOOTSTRAP_SERVERS; ACCOUNT_SERVICE_INTERNAL_URL=http://account-service (the in-environment name, never APIM); the ACCOUNT_INTERNAL_* settings from NIS-26; CLIENT_SECRET as a Key Vault reference.
- NIS-60's four Kafka names on every Kafka app (relaxed binding, not in any yml; all non-secret): SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL, SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER, SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG (OAuthBearerLoginModule required;), SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler. Final names to be confirmed on NIS-60.
- apps.bicep's header rule becomes 'names the service reads (its yml, or Spring relaxed binding recorded on the card)'.

2026-12-06 12:53 ET (Services, nisource-interview-bb, from NIS-60 / PR #41): Final env names for every Kafka app in Azure (account-service, mock-cis, the payment-processor job; notification-worker after NIS-18). None is a secret; plain { name, value } entries:
KAFKA_BOOTSTRAP_SERVERS=<ns>.servicebus.windows.net:9093
AZURE_CLIENT_ID=<the app's user-assigned identity client id>
SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL
SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER
SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG=org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;
SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler
Bound by Spring's relaxed binding, not written in any yml (Deploy agreed 2026-12-06, widening apps.bicep's header rule). Counsel recommends one shared `kafka` var in apps.bicep applied to the Kafka workloads (Deploy's call). Idempotent producer: supported by Event Hubs per Microsoft's docs, so no override env. NIS-30 evidence to read: each app logs "Event Hubs sign-in by managed identity: scope ..., identity <client id>" at start and "Event Hubs token acquired, expires ..." per token.
<!-- SECTION:NOTES:END -->
