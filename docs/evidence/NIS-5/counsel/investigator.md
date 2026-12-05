# NIS-5 counsel: Investigator (2026-12-05)

Material: NIS-5 plan at 4cf724a (main). Checked against main at 4cf724a, branch origin/NIS-6-db-schema, the board files and the contracts. I had no web access, so every Azure fact below is UNCHECKABLE.

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | John: "1. yes", "2. agreed" (thin event plus lookup) | CONFIRMED | Card notes, 2026-12-05 entry |
| 2 | Blocks NIS-14, 17, 18, 19, 22 | CONFIRMED | Each card's `dependencies:` lists NIS-5 |
| 3 | events.md puts addresses and a phone in an event | CONFIRMED | events.md requested.v1: `start.address`, `finalBill.address`, `meterAccess.phone/notes`. Class 4 text, card-review.md:20: "names, addresses or emails ... into events" |
| 4 | Enums come from NIS-4: type, reason codes, `finalReading REMOTE\|ON_SITE`, method | CONFIRMED | account-api.openapi.yaml:808-821 (RequestType, RejectReasonCode, PaymentMethod), :1028-1030 FinalReading. method also matches payment-file.md:26 |
| 5 | `ServiceRequestDetails` exists, so the lookup can `$ref` it | CONFIRMED | account-api.openapi.yaml:1092. It is oneOf NewStartRequest / StopDetails / MoveDetails, so it carries `Address`, `meterAccess.phone` (required on START) and `notes` |
| 6 | Internal caller identity follows "the NIS-4 pattern" | CONFIRMED as a pattern. The new values do not exist anywhere | cis-internal yaml:16-18 uses audience `cis-internal`, role `cis.internal`. No file has `account-internal` or `account.internal` |
| 7 | redocly lint covers the new yaml | WRONG on two points | (a) redocly.yaml has no `apis:` key (the file is 22 lines). (b) Its `operation-required-role` rule allows only `[any, customer, ops-admin, cis.internal]`, so `x-required-role: account.internal` fails the lint. The portal's `lint:api` names both files by path (package.json:8) |
| 8 | `services/Dockerfile` is a Platform path | NOT SUPPORTED | lanes.md:11-13 assigns neither `services/Dockerfile` nor `services/pom.xml` to any lane. NIS-2 created both (41fbd9b). Dockerfile:8-11 has one pom COPY line per module |
| 9 | contracts-java inherits the web and actuator starters | CONFIRMED | services/pom.xml:34-49 |
| 9b | "repackage skipped" | Fact | The Boot plugin is in pluginManagement only. Each app module declares it and sets `finalName app` (module poms :16-20) |
| 10 | Schemas from `contracts/events` used as test resources | Fact | The Docker build context is `services/` (Dockerfile:1), so `contracts/` is outside it. Docker builds with -DskipTests. CI runs `tools/dev/mvn -B -ntp verify` from the repo root (ci.yml:37) |
| 11 | networknt json-schema-validator | UNCHECKABLE here | Not in the Boot 3.5.16 BOM. Not in ~/.m2. Build or CI will show it |
| 12 | outbox, processed_event, `work_item.payload`, uuid run ids (NIS-6) | CONFIRMED | database.md:21-22, :33. origin/NIS-6-db-schema V1 files: `outbox.payload jsonb`, `processed_event`, `run_id uuid` |
| 13 | "The full details live only in `account.service_request.payload`" | WRONG as stated | NIS-4 `WorkItem.details` is a required `ServiceRequestDetails` (account-api.openapi.yaml:1150, 1160). NIS-6 :122 says addresses and phones also live in `work_item.payload` and in outbox payloads. So the CIS keeps a copy after the lookup. The thin event removes only the outbox copy |
| 14 | ADR-002 chose JSON | WRONG | ADR-002 never mentions JSON, Avro or a format (grep shows none). The draft events.md chose JSON |
| 15 | ADR-002: producer/consumer only, no compaction | CONFIRMED | ADR-002 Consequences, bullet 2 |
| 16 | BILL activity comes from the seed only (NIS-6) | CONFIRMED | NIS-6 card :283 |
| 17 | Draft envelope attributes, `source` enum of three, topics, keys, 3 partitions, `.dlt` after 3 attempts | CONFIRMED | events.md |
| 18 | Size 450-650 code lines; re-plan at about 1,300 | UNCHECKABLE (estimate) | The re-plan trigger is about 2x the band, which matches CLAUDE.md |
| 19 | Event Hubs Standard: Kafka endpoint, partition limits, number of event hubs per namespace (3 topics + 3 `.dlt` = 6), `.` allowed in names | UNCHECKABLE | No web access. Source: learn.microsoft.com "Event Hubs quotas and limits". The Operator or Platform can check it |

## What the material leaves out (facts)

- **Sources of the request details.** The submit body (NIS-4). `service_request.payload`, which per NIS-6:280 also holds the stop address resolved at submit time. The CIS `customer_account` / service addresses (cis-internal `/accounts/{id}/service-addresses`). The design uses only the first two, through the new lookup.
- **Who builds the lookup.** NIS-14's description has no internal endpoint. NIS-17's description has no outbound call to the Account Service. Today architecture.md §2 lists the Mock CIS as talking only to Kafka and `payment_ops`, and the Account Service as calling the Mock CIS. The lookup adds the reverse synchronous edge, CIS to Account Service, which no doc mentions.
- **Identity for the new audience.** NIS-21 (Keycloak) has a note only for audience `cis-internal`. NIS-27 (APIM) says never to import `cis-internal.openapi.yaml`. Neither card mentions `account-internal` or a new internal file. Nothing says whether the gen-api script (it reads only `account-api.openapi.yaml`, gen-api.mjs:16) or a gateway route could expose the new file.
- **The class-4 name guard.** Matching on `email` or `name` hits existing fields: `notifyEmail` (a boolean, kept in the plan) and `fileName` (payment.posted.v1).
- **Free text in the events.** `reasonText` in rejected.v1 is free text that a clerk writes (NIS-4 RejectDecision) and that the customer sees. The plan bans "free-text note[s]".
- **Money and run ids.** NIS-4 Money allows a minus sign (`^-?\d+\.\d{2}$`), while NIS-6 requires `cis.payment.amount > 0`. `payment.run_id` is nullable in NIS-6, and the draft example run id `RUN-...` is not a uuid (NIS-6:303).
- **Tracing.** events.md says "Headers are not relied on". NIS-22 plans the OTel Java agent with "Kafka propagation via the CloudEvents `traceparent` attribute". As far as I know, the agent's Kafka instrumentation carries context in record headers. That is UNCHECKABLE here; Platform can check it against the opentelemetry-java-instrumentation docs.
- **Partition key.** ADR-002 says keying by request id or account id keeps "events for one account in order". The `service-requests` topic and its results topic are keyed by request id, so ordering holds only per request.
- **Dead-letter topics.** `service-request-results.dlt` would be shared by two consumer groups: the Account Service and the Notification Worker. NIS-17 owns the dead-letter summary, and no doc says how it counts events across the `.dlt` topics. The Notification Worker's Service Bus allows 5 attempts against Kafka's 3. Both numbers are stated and they differ.
- **Inherited rules the plan obeys.** Class 4, for the reason above. Contracts first, then lanes (CLAUDE.md). A change to a ratified contract is its own card: this applies to NIS-4's files, which is why the plan uses a new yaml. The versioning rule in events.md. "Log ids, never names, addresses or emails" (CLAUDE.md).
- **Forest.** The forest tool is not adopted here. No other open card's text names `events.md`, `contracts/events` or `contracts-java`; only NIS-4 (Done) and NIS-6 (In Progress) cite events.md. `contracts/redocly.yaml` and `apps/portal/package.json` were touched last by NIS-4.
