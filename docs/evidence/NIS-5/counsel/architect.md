# NIS-5 counsel: Architect (2026-12-05)

Read: the NIS-5 card at d148f26 (plan, Data restatement, Services answers), the Investigator's report
(its corrections are treated as fact), events.md (DRAFT), architecture.md, ADR-002, ADR-007,
lanes.md, contracts/redocly.yaml, cis-internal.openapi.yaml.

## My read

The seam is the right one to ratify, and schemas as the source with test-checked Java records is the
right shape. **The frame mostly holds.** The thin event plus lookup is the standard "claim check"
pattern, and it is a good thing to show in an interview. What I tried against it:
- (a) The CIS reads `account.service_request` directly. That breaks ADR-005's one-exception rule, so it would need an ADR. Rejected.
- (b) The ops console fetches details from the Account Service, so the CIS keeps no copy. That changes NIS-4's ratified `WorkItem.details` (required), a gated card. Rejected for now.
- (c) The CIS looks the details up when the clerk opens an item, not when it consumes the event. That is N calls on every list request. Rejected.

The frame is mis-stated in two places, though:
1. **The details do not "live only in `service_request.payload`"** (Investigator #13). NIS-4 requires `WorkItem.details`, so the CIS keeps a copy in `work_item.payload`. The thin event removes the copies in the stream, Event Hubs retention, the `.dlt` topics and the consumer logs. That is the class-4 win. The CIS copy is a system-of-record copy, and that is legitimate. Say so in events.md, not "only".
2. **It adds a synchronous edge in the reverse direction, CIS to Account Service.** Today the Account Service calls the CIS. After this card each calls the other. That changes the dependency direction in architecture.md §2. It also adds a second internal audience, which needs a Keycloak client and an Entra app registration, app role and managed-identity grant (neither NIS-21 nor NIS-27 mentions one). Under our rule, a departure from the architecture needs an ADR, not a comment. **Write a short ADR-008 ("Thin events; consumers fetch customer details by reference")** in this PR, and update the architecture.md §2 "Talks to" column. About 40 lines.

## Smallest right version (changes to the plan, ranked; adds about 60-100 lines to the L band)

1. **Topics get one machine-readable home: `contracts/events/topics.json`.** It holds name, key, partitions and dlt name for all 6 topics. Java `Topics` is checked against it by the test. Platform's Bicep (`loadJsonContent`) and the compose topic init read it.
   - Why this survives Azure: ADR-002 says Event Hubs gives us producer/consumer only. Locally Kafka auto-creates `payments.dlt` on first publish, which hides the gap. In Azure, a DLT event hub that infra did not create makes the dead-letter publish fail at the worst moment.
   - Today the topic names would have 4 hand-copied homes: events.md, Java, Bicep, compose.
   - The Event Hubs Standard limits (event hubs per namespace, `.` in names) are UNCHECKABLE here; from memory, 6 fits. The Operator or Platform should confirm them before ratifying.
2. **Key all three topics by account id.** Today ADR-002 says the key keeps "events for one account in order", but `service-requests` and `service-request-results` are keyed by request id, so that is false (Investigator). Keying by account id makes the ADR true and also keeps per-request order. It also gives one rule instead of two, and `accountid` already rides in every envelope. Cost before ratification: nothing. After ratification it is a v2.
3. **Write down the lookup's failure semantics in events.md, and pin the deterministic ids in one helper.**
   - If the lookup gets a 5xx or a timeout, that is retryable: back off and do not count it toward the 3 attempts that send a record to the DLT. Otherwise an Account Service restart dead-letters good requests.
   - A 404 or an `accountId` mismatch is poison and goes to `.dlt`.
   - The outbox relays after commit, so the row always exists before its event. State that, because it is the reason a 404 counts as poison.
   - The UUID v5 namespace and `EventIds.paymentPosted(paymentId)` / `serviceRequestResult(type, requestId)` live in contracts-java. Data's Payment Processor calls the helper and never re-derives the ids.

## Duplicated knowledge (grade: MINOR, fixed in this card)

- **Enums are held in both the OpenAPI and the JSON Schemas.** Try a `$ref` from the event schemas into `../account-api.openapi.yaml#/components/schemas/RequestType` etc. first: one home, and the validator reads YAML. Fall back to the plan's comparison test only if that fails within a short spike.
- **The Java records are hand-written.** Make the round-trip strict: deserialise every valid fixture with FAIL_ON_UNKNOWN_PROPERTIES, re-serialise, and assert the JSON is equal. A serialise-only test does not catch a record that silently drops an optional field.
- **Trace context will have two homes:** the CloudEvents `traceparent` (the contract) and the OTel agent's Kafka header (NIS-22, unverified). events.md should say the envelope attribute is authoritative and that headers may be present but are not part of the contract.

## Lanes and the contract files (one line each)

- **No lane owns these paths:** `services/pom.xml`, `services/Dockerfile` (Investigator #8), `services/contracts-java/` and `contracts/account-internal.openapi.yaml`. Record on the card that Services edits them. Ask Platform for a lanes.md line; lanes.md sits under `docs/process/`, which Platform owns.
- **Lint changes:** redocly needs `account.internal` added to the role enum. The portal `lint:api` needs the new file added by path, since redocly.yaml has no `apis:` (Investigator #7).
- **The new yaml's header must say what cis-internal's says:** never imported into the gateway or APIM, never read by gen-api. The CIS reads the Account Service's base URL from env (Container Apps internal FQDN in Azure).

## Slope

Healthy. The card adds one contract file, one ADR and one module. It closes a class-4 leak and gives the topic list a home instead of growing a fifth copy. Nothing here is a patch on a concern with no home.

## Recommendation

Ratify with changes 1-3, ADR-008, and the two corrected sentences ("only", ADR-002 "chose JSON"). Do not
widen the card any further: no schema registry and no generated records.

## What would change my mind

- **On change 2:** a consumer that needs the request id as the key, for example the CIS work queue relying on partition affinity per request. I found none.
- **On ADR-008:** John ruling that the reverse edge is covered by ADR-007's "shielding" consequence. Then an architecture.md edit alone is enough.
- **On topics.json:** Platform saying Bicep will not consume JSON. Then fall back to a test that greps infra for the names.
