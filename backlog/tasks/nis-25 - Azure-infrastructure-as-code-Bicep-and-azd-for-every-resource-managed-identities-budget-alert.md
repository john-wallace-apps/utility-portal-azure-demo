---
id: NIS-25
title: >-
  Azure infrastructure as code: Bicep and azd for every resource, managed
  identities, budget alert
status: In Progress
assignee:
  - deploy
created_date: '2026-12-05T05:34:59Z'
updated_date: '2026-12-06 05:10'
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
