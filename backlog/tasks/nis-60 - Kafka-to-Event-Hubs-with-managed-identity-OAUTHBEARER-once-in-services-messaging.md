---
id: NIS-60
title: >-
  Kafka to Event Hubs with managed identity (OAUTHBEARER), once in
  services/messaging
status: In Progress
assignee:
  - services
created_date: '2026-12-06 05:34'
updated_date: '2026-12-06 17:21'
labels:
  - mon
  - seam
dependencies: []
priority: high
ordinal: 6500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30 (Azure end to end). Due Monday 2026-12-07 noon.
Lane: Services (seam with Deploy; Data's payment-processor gets it through the shared module). Risk flag: flagged (auth to the event stream, never-exempt 2/4). Counsel: per docs/process/counsel.md (a seam).

Created by Deploy (nisource-interview-a4) from NIS-25's counsel, on John's word (2026-12-06: "4. yes" to "create the Services card for managed-identity sign-in to Event Hubs, due Monday noon").

Why: in Azure, Event Hubs accepts Entra sign-in only (`disableLocalAuth: true`). Send rights are granted per hub to each service's user-assigned managed identity: only payment-processor may Send on payments, only account-service on service-requests, only mock-cis on service-request-results; consumers Send only on their topics' `.dlt`. Shared-access keys can't express that: one Kafka password can't carry rights to two hubs without a namespace-wide key, which reopens the hole NIS-14's counsel closed. If we do nothing: no service connects to Event Hubs on Azure, and the move flow stops at SENT_TO_BILLING.

What: Kafka SASL OAUTHBEARER with an Entra token from the managed identity, added ONCE in `services/messaging`, so account-service, payment-processor, mock-cis and notification-worker all get it. Candidate: Spring Cloud Azure's Kafka support (spring-cloud-azure-starter auto-configures OAUTHBEARER for `*.servicebus.windows.net:9093`), or azure-identity plus a small `AuthenticateCallbackHandler`. Verify against Spring Boot 3.x and the services' Kafka client version.

The Azure side (NIS-25 sets these on every app): `KAFKA_BOOTSTRAP_SERVERS=<namespace>.servicebus.windows.net:9093` and `AZURE_CLIENT_ID=<the app's user-assigned identity client id>`. Every other Kafka security setting comes from env (`SPRING_KAFKA_PROPERTIES_*`), never a literal, so the local stack (plain Kafka, no SASL) is unchanged. If your design needs more env names, write them on this card and NIS-25's; Deploy wires them.

ADR-009 (written in NIS-25's PR) records the decision and amends ADR-002's "Spring Kafka only" line.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Local stack unchanged: with no SASL env, services connect to compose Kafka as today (existing tests green)
- [ ] #2 With the Azure env set, a service authenticates to Event Hubs over OAUTHBEARER using DefaultAzureCredential/managed identity (AZURE_CLIENT_ID); no connection string or SAS key anywhere
- [ ] #3 Added once in services/messaging; account-service and payment-processor pick it up with no per-service security code; mock-cis and notification-worker inherit it when they depend on messaging
- [ ] #4 The env names it needs are recorded on this card and on NIS-25
- [ ] #5 Evidence on Azure is NIS-30's (consumer-group lag, an event round trip); this card proves the configuration path with a unit or slice test
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:53 (Data, from NIS-52): payment-processor keeps Netty out of its image by excluding com.azure:azure-core-http-netty from azure-storage-blob and azure-identity, and using azure-core-http-jdk-httpclient (Netty 4.2 under Boot's 4.1 pins shipped both lines). If this card adds an Azure SDK artifact to payment-processor (or services/messaging, which it uses), exclude azure-core-http-netty there too, and check that `unzip -l services/payment-processor/target/app.jar | grep -c BOOT-INF/lib/netty` stays 0.

2026-12-06 12:18 ET (Services, nisource-interview-60): moved to the top of the Services queue (ordinal 6500, above NIS-18) on John's "yes" to "Wrap up now? The fresh agent takes NIS-60 ... it should jump NIS-18 in the queue". Next: the fresh Services agent takes it.
<!-- SECTION:NOTES:END -->
