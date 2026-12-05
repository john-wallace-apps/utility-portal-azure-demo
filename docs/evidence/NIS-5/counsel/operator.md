# NIS-5 counsel: Operator (2026-12-05)

Mode: plan. Material: the NIS-5 plan and notes at d148f26, the Investigator's report, events.md (draft), ADR-002, architecture.md, NIS-17, NIS-25, docker-compose.yml, implementation-handoff.md §5. No web access: every Azure number below is from memory and marked UNCHECKED; the NIS-25 Bicep `what-if` or learn.microsoft.com "Event Hubs quotas and limits" confirms it.

## Read

The card creates nothing billed. Its operational weight is in what it fixes for NIS-25 (Azure IaC) and the consumer cards: the topic list, the partition counts and the new synchronous edge from the Mock CIS to the Account Service. Four things work on the laptop and fail, or silently drift, in Azure:

1. **Six event hubs, not three.** The `.dlt` rule makes 3 topics + 3 `.dlt` = 6 hubs. NIS-25's description says "Event Hubs Standard with the three hubs". Whether Event Hubs auto-creates a hub on first Kafka write, and with how many partitions, I am not sure (guess). Locally, `apache/kafka` auto-creates topics with 1 partition by default (compose sets neither `KAFKA_AUTO_CREATE_TOPICS_ENABLE` nor `KAFKA_NUM_PARTITIONS`). So locally every topic, the DLTs included, quietly gets 1 partition. In Azure a missing `.dlt` hub makes the first poison record fail its own dead-lettering. Cost of six against three: none. Standard bills per throughput unit plus ingress, not per hub (about $0.03/h per TU, UNCHECKED). The Standard limit is 10 hubs per namespace (UNCHECKED), so six fit.
2. **DLT partitions must equal the source's.** Spring Kafka's `DeadLetterPublishingRecoverer` publishes to the same partition number by default. Its default suffix is also `.DLT`, not `.dlt`, so a custom destination resolver is needed anyway. If a DLT has fewer partitions than its source, records from the higher partitions fail to dead-letter. On Standard the partition count cannot be changed after a hub is created (UNCHECKED; only Premium/Dedicated can grow), so "design target 12" means recreating the hub. With azd down/up that is fine.
3. **The lookup meets cold start and redeploys.** The CIS consumer now needs the Account Service to answer before it can write a work item. With 3 fast attempts then the DLT, either of these dead-letters the request: an Account Service at min replicas 0 (a Spring Boot cold start is roughly 10-30 s, a guess), or a revision swap during a consume. The request is then stranded: the customer sees "Submitted" forever, and REPROCESS is a snackbar (NIS-4). Locally the service is always warm, so the laptop never shows this. An identity miss behaves the same way: a missing `account-internal` client or audience in the Azure identity setup (NIS-21/NIS-25 name only `cis-internal`) gives 401 on every lookup. The DLT tile is the only signal.
4. **Additive v1 changes against strict schemas.** `additionalProperties: false` is the right producer-side test guard for class 4. But if consumers validate it, or deserialize strictly, at runtime, then an additive field (allowed in v1) deployed producer-first sends every event to the DLT. Container Apps rolls each app on its own, so deploy order is not guaranteed.

What an absent signal hides: a consumer that never connects in Azure (wrong SASL settings, port 9093) shows zero dead letters and no errors, which reads as healthy. A zero on the DLT tile proves nothing. The evidence is the consumer group's committed offset and lag on each topic, and one request walked from submit to confirmed. "Who is told": nobody is paged. The DLT tile is the only alarm. That is acceptable for the demo; if we do nothing, a failure is seen only when someone opens the ops console.

What is shared: one Event Hubs namespace at 1 TU for six hubs (1 MB/s and about 1,000 events/s in, UNCHECKED; thin events are far below that); one DLT, `service-request-results.dlt`, fed by two consumer groups. Spring's `kafka_dlt-*` headers record the original topic, offset, exception and group. Diagnosis can rely on them, even though event processing never relies on headers.

## Smallest right version (about 15-25 lines of contract text and constants, all on this card)

1. `Topics` (contracts-java) and events.md list all **six** topics with partitions: 3 each, **DLT = source**. Producers and consumers create nothing ad hoc. NIS-25 gets an AC line "six hubs from the Topics list". Locally: auto-create off and the six topics created explicitly at 3 partitions, so laptop and Azure match (one compose or NewTopic line, in whichever card wires Kafka).
2. events.md delivery rules: **DLT retention 7 days**. The Standard default is 1 day (UNCHECKED), so Sunday's dead letters would be gone before Monday's demo, and the 24 h tile needs at least 1 day. Also: **consumers are tolerant readers** (unknown fields ignored, no runtime schema validation; the schemas are enforced by the producer-side tests).
3. A line for NIS-17 (Mock CIS work queue) and the lookup: **retry backoff on the lookup spans a cold start or a revision swap** (for example 1 s, 10 s, 60 s before the DLT). A 4xx other than 404 or 409 goes straight to the DLT with the request id logged, never the response body. The base URL and token client come from env (`ACCOUNT_SERVICE_INTERNAL_URL`, same image), reached over Container Apps internal ingress, never through APIM. NIS-21 and NIS-25 get the `account-internal` client and audience.

## Slope

Flat. Nothing new is billed. The six-topic list replaces an implicit "auto-create will handle it", not adds to it. The sync edge is the plan's chosen cost (John's "2. agreed"). I only ask that its failure mode be named.

## Recommendation

Ratify with the three items above, folded into events.md, `Topics` and AC lines on NIS-17, NIS-21 and NIS-25. No gated step: this card creates no resource.

## What would change my mind

- If Event Hubs reliably auto-creates hubs with a declared partition count, and NIS-25 prefers that, item 1 shrinks to "Topics is the list". Bicep should still declare the hubs, for `azd down` symmetry.
- If the Account Service runs at min replicas 1 in Azure (a small idle cost within the Container Apps free grant, UNCHECKED), item 3's backoff matters only for redeploys.
- If the consumers will never deserialize strictly, item 2's tolerant-reader line is redundant but harmless.
