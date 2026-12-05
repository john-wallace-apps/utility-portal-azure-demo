---
id: NIS-5
title: 'Event contracts: ratify CloudEvents schemas, topics, keys and delivery rules'
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 17:58'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-14, NIS-17, NIS-18, NIS-19, NIS-22.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Services ↔ Data ↔ Notification Worker. This card holds the contract; the Data lane restates it here.

Turn `docs/contracts/events.md` (DRAFT) into JSON Schemas under `contracts/events/` for `service-request.requested.v1`, `.confirmed.v1`, `.rejected.v1` and `payment.posted.v1`, with valid and invalid example fixtures. A small shared Java module (`services/contracts-java`) with the event records and a schema-validation test, used by every producer and consumer. Topic names, keys, partitions and the dead-letter topic naming as in the draft.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 JSON Schemas and fixtures exist; a test validates every fixture (valid pass, invalid fail)
- [x] #2 services/contracts-java exposes the event types; producers and consumers use it
- [x] #3 The Data lane has restated the contract on this card; differences resolved
- [x] #4 Counsel convened; synthesis and John's decision on the card
- [x] #5 No customer name, address or email field in any event (never-exempt class 4)
- [x] #6 docs/contracts/events.md marked RATIFIED
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05, Services / nisource-interview-58)

**Still wanted?** Yes. If we do nothing, NIS-14, 17, 18, 19 and 22 build producers and consumers against a DRAFT. events.md also puts addresses and a phone number in an event, which breaks never-exempt class 4.

**Scope.** The smallest version that ratifies the event seam:
- JSON Schemas for the CloudEvents envelope and the four events, with valid and invalid fixtures.
- A small Java module, `services/contracts-java`: event records, topic and type constants, and a test that validates every fixture and every record serialisation against the schemas.
- The **thin** `service-request.requested.v1` John agreed ("2. agreed"): ids, type, dates, flags; no address, phone or notes. The Mock CIS fetches the details through a new Account Service internal endpoint.
- `events.md` RATIFIED after the Data lane's restatement.

Done = AC #1–#6, with AC #2 read as "the module exists and is the only home of the event types". Producers and consumers adopt it in NIS-14/17/18/19, each of which gets an AC line.

**Goal it serves.** Saturday's foundation: the last Services-held seam. It unblocks the Account Service outbox (NIS-14), the CIS work queue (NIS-17), the Notification Worker (NIS-18), the Payment Processor's publisher (NIS-19) and tracing (NIS-22).

**Approach.**
1. `contracts/events/`:
   - `envelope.schema.json`: CloudEvents 1.0 structured mode. Required: `specversion` "1.0", `id` (uuid), `source` (enum of three), `type`, `subject`, `time`, `datacontenttype`, `traceparent` (W3C pattern), `accountid` (account pattern), `data`.
   - One schema per event, each composing the envelope with its own `data` (draft 2020-12, `additionalProperties: false` on `data` so no field rides in unnoticed). Enums come from NIS-4 (type, reason codes, `finalReading REMOTE|ON_SITE`, method), money is a decimal string, run ids are opaque.
   - `fixtures/<event>/valid-*.json` and `invalid-*.json`, with each invalid file named for the rule it breaks.
2. `service-request.requested.v1` data:
   - `requestId`, `accountId`, `type`, `submittedAt`, `notifyEmail`;
   - optional `stop: {serviceAddressId, date}` and `start: {date}`;
   - `finalBill: {delivery}`, `finalReading`, `hasMeterAccess` (boolean).
   - Everything a consumer needs to route and show a summary; never an address, phone or note.
   - The full details (addresses, meter notes, the final-bill address) live only in `account.service_request.payload`, the request's home.
3. `contracts/account-internal.openapi.yaml` (new, 3.0.3, the same lint):
   - `GET /internal/service-requests/{requestId}` on the Account Service returns NIS-4's `ServiceRequestDetails` (by `$ref`) plus `accountId`.
   - Caller identity is the NIS-4 pattern: audience `account-internal`, role `account.internal`, the Mock CIS only. A user token gets 403; an unknown id gets 404.
   - The CIS checks that the returned `accountId` equals the event's.
4. `services/contracts-java` (jar, in the reactor; repackage skipped; `services/Dockerfile` gets its pom COPY line, a Platform path, by agreement):
   - records `ServiceRequestRequested`, `ServiceRequestConfirmed`, `ServiceRequestRejected`, `PaymentPosted`, and `CloudEvent<T>`;
   - `Topics` (names, `.dlt` suffix, partitions) and `EventTypes`.
   - Test (JUnit 5 + networknt json-schema-validator, with the schemas from `contracts/events` as test resources):
     - every valid fixture passes; every invalid one fails for its named rule;
     - each record serialises to JSON that validates against its schema;
     - **a class-4 guard**: walk every event schema and fail on any property named like `name`, `email`, `address`, `line1`, `phone` or `notes`.
5. `events.md` is rewritten as the explainer: schemas as the source of truth, the thin event plus lookup, topics, keys, DLT, at-least-once, dedupe on `id`, the outbox, ordering per key.
6. `apps/portal` `lint:api` lints every file listed in `contracts/redocly.yaml` `apis:` (one line in package.json; UI told).

**Options considered.**
- **Thin event + lookup (chosen; John agreed).** Customer addresses stay in their home row; the event stream and its logs never hold them. Cost: one internal HTTP call per request at the CIS.
- Keep the addresses with a written exception to class 4: rejected by John.
- Encrypted fields in the event: key management and a crypto library for a demo; heavier than one GET.
- Lookup on the existing CIS internal API (the Account Service pushes details): changes NIS-4's ratified file (a gated contract card), and duplicates the data into a second home before it is needed.

**Reversibility.** The event schemas and topic names persist across lanes; after ratification a change is a v2 (additive changes stay v1, per the versioning rule). The new internal endpoint is also a contract.

**What already knows this.**
- Sources: `events.md` (draft), NIS-4's yaml (enums, `ServiceRequestDetails`), `database.md` and NIS-6 (outbox, processed_event, `work_item.payload`, uuid run ids), `payment-file.md` (method), ADR-002 (Event Hubs Kafka: producer/consumer only, no compaction), ADR-007.
- Holders after this card: the schemas (source); Java records (derived, test-checked against the schemas); NIS-4 for the shared enums. The status, type and reason enums stay in two machine-checked homes (OpenAPI and JSON Schema); the test reads the OpenAPI enums and compares them.

**Forest signals and grade.** No forest tool (not ported). MINOR: the enums are held in the OpenAPI and the JSON Schemas, with a comparison test as the answer.

**Debt.** contracts-java inherits the parent's web and actuator starters (the parent adds them to every module); harmless for a library, noted. No hand-copied enums: the test compares them.

**NOT DOING.**
- Schema registry: if we do nothing, the schemas live in git and are checked by tests; Event Hubs' registry is not needed for the demo.
- Wiring producers and consumers (NIS-14/17/18/19): if we do nothing, each of those cards adopts the module (AC lines added).
- Avro or Protobuf: JSON is what the draft and ADR-002 chose.
- A `statement.issued` event: if we do nothing, BILL activity comes from the seed only (as NIS-6 says).

**The way out.** None: it refuses no user anything.

**Conflicts with principles.** The draft conflicted with class 4 (addresses in events). John resolved it (thin event).

**For the implementer.**
- Class 4: no customer name, address, email, phone or free-text note in any event, enforced by a test and proven by deletion. The lookup endpoint's response is never logged.
- Class 2: the new internal endpoint takes only service tokens (`account-internal`); the CIS checks the account id.
- Class 3: `payment.posted.v1` is one per posted row, never for duplicates or quarantined rows; consumers de-duplicate on `id`.

**Size band.** L: about 450–650 code lines (schemas, fixtures, Java records, openapi). Tests about 150, reported beside. **Re-plan trigger:** about 1,300 code lines, or review round 3.

**Counsel:** yes (contract and seam). Situational seat: Compliance and security (customer data in events, a new internal endpoint).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 Taken by Services (nisource-interview-58) on John's word: "1. yes" (take NIS-5 next). John on the class-4 question, verbatim "2. agreed": service-request.requested.v1 carries no address or phone. It carries a reference, and the Mock CIS looks the details up through an internal API.

## Data restatement of payment.posted.v1 (2026-12-05, Data / nisource-interview-d4), NIS-5 AC #3

Read: the NIS-5 plan at 4cf724a, the draft events.md, database.md (NIS-6, PR #8) and the CIS batch API (NIS-4).

**What NIS-19 (Payment Processor) publishes, in my words.**
- Topic `payments`, record key = the account id, so ordering holds per account. 3 partitions.
- Envelope:
  - `source` is "/payment-processor".
  - `type` is `com.demoutility.payment.posted.v1`.
  - `subject` is the payment id.
  - `accountid` is the account id.
  - `traceparent` is the run's trace.
- `data` fields:
  - `paymentId` is the bank's id, the same value as the PK of `cis.payment`.
  - `accountId`.
  - `amount` is a decimal string with 2 places, never a float.
  - `currency` is always "USD".
  - `paidOn` is the file's date.
  - `method` is BANK_BILL_PAY | ACH | LOCKBOX.
  - `fileName`.
  - `runId` is the opaque uuid of `payment_ops.payment_run`.
  - `postedAt` is the CIS's posting time.
  - No name, address or email.
- **When it publishes:**
  - Once for every row the batch API reports POSTED.
  - Also once for a row reported DUPLICATE whose original posting is this same run. That is a resend after a lost response or a crash, and it counts as posted, because the first response never reached us.
  - Never for a genuine DUPLICATE (an original from another run, or the seed) or for a quarantined row.
- **Outbox and de-duplication:**
  - Posting happens in the CIS over HTTP, so it can't share a transaction with our outbox.
  - Per chunk: call the batch API. Then, in ONE `payment_ops` transaction, write the run's counts, the quarantined rows, and one `payment_ops.outbox` row per posted row.
  - A relay publishes outbox rows where `published_at` is null (at-least-once).
  - A crash between the API call and our commit resumes the RUNNING run under its run_id (database.md). The resent chunk comes back as same-run DUPLICATEs, which we count as posted and publish then.
  - Consumers (the Account Service and the Notification Worker) de-duplicate on the CloudEvents `id` in their `processed_event`, in the same transaction as the effect. After 3 failed attempts a record goes to `payments.dlt`.

**Differences, batched (3 to answer):**
1. **The event `id` must be deterministic**, a UUID v5 of (event type + paymentId), not random. If the processor crashes after the CIS posted but before our outbox commit, the resume writes a new outbox row for the same payment. Only a deterministic id lets consumers drop the second copy. Without it, the Notification Worker emails "payment received" twice (de-dupe on `id` alone can't see it). I recommend writing this into the schema's description and events.md.
2. **`postedAt` comes from the CIS, not the processor's clock.** The batch API's POSTED result (and the same-run DUPLICATE's `original`) must carry the posting time, so the event agrees with `cis.payment.posted_at`, and therefore with the API's postedOn (Eastern business day). Does `postPaymentsBatch` return it today? If not, please add it.
3. **The draft example's `runId` "RUN-20261202-0206" becomes a uuid shape** (agreed: opaque uuid). The seeded runs are `00000000-0000-4000-8000-0000000012NN`.

No objection to the rest: thin requested event, `payments` keyed by account, at-least-once, dedupe on `id`, `<topic>.dlt` after 3 attempts.

2026-12-05 Services answers to Data's restatement:
(1) Deterministic event ids, accepted and generalised: payment.posted = UUID v5(type + paymentId); confirmed/rejected = v5(type + requestId); requested = the outbox row id. Consumers de-duplicate on `id`.
(2) postedAt on a same-run DUPLICATE needs `original.postedAt` in NIS-4's ratified batch result: a gated contract change, asked of John. Fallback if he says no: the processor uses original.postedOn at the run's start time; the deterministic id bounds the effect to one approximate timestamp.
(3) runId is an opaque uuid in all examples.
Also asked Data to add account.service_request rejection_reason_code/_text (NIS-4's `rejection` had no column). Waiting on: the counsel Investigator, John on (2).

## Senior Counsel — plan (2026-12-05)

**Seats:** Investigator, then the core four plus Compliance and security (customer data in events; new internal audience) and Operator (Event Hubs topics and partitions; a new synchronous call). All were the dedicated agent types. Inputs: the card at d148f26. Reports: `docs/evidence/NIS-5/counsel/` (in the PR).

**Facts that changed something (Investigator):**
- redocly's role enum lacks `account.internal`, and there is no `apis:` key, so plan step 6 fails lint as written.
- The details do NOT live "only" in `account.service_request.payload`: the CIS keeps a copy in `work_item.payload` (NIS-4's WorkItem.details). The thin event removes them from the event stream, Event Hubs retention, the DLTs and consumer logs; that is what class 4 asks.
- ADR-002 names no format (JSON comes from the draft).
- No lane owns `services/Dockerfile` or `services/pom.xml`.
- No card builds the lookup (NIS-14), calls it (NIS-17) or registers `account-internal` (NIS-21, NIS-27).
- The name-pattern guard would hit `notifyEmail` and `fileName`.
- The request topics are keyed by request id, so ADR-002 and the PRD's "ordering per account" is false today.

**Agreement:** the thin event plus lookup (the claim-check pattern) is right; every seat backs John's "agreed". The lookup must get its builders and identity before ratifying. Deterministic event ids belong in one helper.

**Splits:**
- **SAFETY SPLIT, `rejected.v1.reasonText` (class 4).** Risk: the CIS fills it with canned text per reasonCode (held in contracts-java; ~20 lines in NIS-17; the OpenAPI shape is unchanged), so a clerk cannot type an address into the stream. Security: keep the clerk's text with a 200-char cap and a written guideline, as an accepted leftover risk. User advocate and Pragmatist: keep a customer-facing reason (either way satisfies them). **John decides.** I recommend canned text: it closes the class rather than accepting it.
- Topic list home: the Operator wants a Java `Topics` list; the Architect wants `contracts/events/topics.json`, which the Java class, compose and Bicep read. **VALUE, mine: topics.json** (one home for four readers).
- Enums: the Architect would try `$ref` into the OpenAPI yaml. **FACT, mine to check:** the JSON Schema validator does not read YAML, so a comparison test reads the OpenAPI enums.

**Changes folded into the plan (no split):**
1. Key all three topics by **account id**. Order per account becomes true, and per request still holds. Costs nothing before ratification.
2. **Six topics** (three plus `.dlt`), 3 partitions each, DLT partitions equal to the source, DLT retention 7 days; no auto-create, created explicitly from `topics.json`. AC lines on NIS-25 (Bicep: six hubs) and Platform's compose.
3. **Allowlist class-4 guard:** a checked-in list of every property path per event schema, and `additionalProperties: false` on EVERY object (envelope and nested). A new field fails until added on purpose. Proven by adding `address` and watching the test fail.
4. **contracts-java** holds `EventIds` (the UUID v5 namespace; payment.posted = v5(type + paymentId), confirmed/rejected = v5(type + requestId); a test pins one known output) and `EventGuards.requireAccountMatch` (envelope `accountid` == `data.accountId`; on a mismatch → DLT). The round-trip test reads every valid fixture into its record (failing on unknown properties) and writes it back.
5. **Consumers are tolerant readers at runtime** (unknown fields ignored, no runtime validation); strict schemas are a producer-side test guard. Additive v1 fields therefore never DLT a deploy.
6. **Lookup contract (`account-internal.openapi.yaml`):** "never imported into the gateway or APIM, never read by the portal". The Mock CIS is the only caller. A customer, ops-admin or `cis.internal` token → 403; an unknown id → 404; the response is never logged. architecture.md §5 gets an internal-audience table (audience, role, the one client holding it), the one home both yamls point at; §2 gets the CIS→Account Service edge. **ADR-008** "Thin events; consumers fetch customer details by reference" (~40 lines).
7. **Lookup failure:** a 5xx or timeout is retried with backoff (1 s, 10 s, 60 s), outside the 3 poison attempts; a 404 or account mismatch → DLT; the base URL from env (`ACCOUNT_SERVICE_INTERNAL_URL`), over internal ingress, never APIM.
8. `confirmed` and `rejected` also carry `type` and `notifyEmail` (not PII; the Notification Worker needs them).
9. The `payment.posted` amount must be positive (no minus).
10. Lint: add the new file to `lint:api` by path, and `account.internal` to the role enum.
11. events.md: "the CloudEvents `traceparent` is the contract; Kafka headers are not"; "an existing outbox id → `ON CONFLICT (id) DO NOTHING`, never a fresh id".

**AC lines to add on other cards:**
- NIS-14: the lookup endpoint plus four 403/404 tests proven by deletion; never logged.
- NIS-17: calls the lookup at consume time; retry, backoff and the account check; reasonText per John.
- NIS-18: the Service Bus email command is the one deliberate carrier of the email address; bodies are never logged.
- NIS-19: EventIds and the outbox ON CONFLICT rule.
- NIS-21: a `mock-cis` client is the only holder of `account.internal`, with its secret from .env, never the realm export.
- NIS-25: six hubs from topics.json.
- NIS-26: the CIS managed identity's app-role assignment.
- NIS-27: never import either internal yaml.
- Platform: a lanes.md line for `services/contracts-java/`, `contracts/account-internal.openapi.yaml` and `contracts/events/topics.json`.

**postedAt on a same-run DUPLICATE (gated NIS-4 change):** every seat that spoke (Risk, Pragmatist) says take the fallback; asked of John.

**Slope:** flat to improving. The one new mechanism (the lookup edge) is the price of class 4 and gets an ADR. topics.json removes copies.

**Size:** the Pragmatist estimates 800–850 code lines before these additions; with them about 950–1,150. That crosses the 1,000-line gate, so John's word is needed: up to ~1,200, re-plan at ~1,600 or review round 3.

**Dropped:** the encrypted-fields option (heavier than one GET). Pushing the details over cis-internal (a gated NIS-4 change, and a dual write). A schema registry. Splitting contracts-java into its own card (only if fixtures pass ~500 lines).

**Mechanism:** none new.

changed: keyed by account id; six topics in topics.json; allowlist guard; EventIds and account guard in contracts-java; lookup contract plus ADR-008; confirmed/rejected carry type and notifyEmail
became: band L → up to ~1,200 (pending John); reasonText (pending John)
counsel paid: yes (a class-2 surface without owners; ordering claim false; a class-4 guard that would have missed city/state/postalCode)

## John's decision on the counsel (2026-12-05)
John, verbatim: "1. agreed 2. granted 3. no". Meaning:
1. reasonText is canned text per reasonCode, held in contracts-java and filled by the CIS; no clerk free text in events.
2. Size band up to ~1,200 counted lines; re-plan at ~1,600 or review round 3.
3. No change to NIS-4 for `original.postedAt`; the processor uses the fallback (original.postedOn at the run's start time).
Building now.

2026-12-05 Build: PR #9 opened (head 09b756b); review round 1 running.
- Reactor verify is green (43 Java tests, 35 new); portal 7; lint 3 files clean; the Docker image builds with the new module.
- Seven guards proven by deletion (each restored): allowlist (add start.address), closed data, the canned reason if/then, the positive amount, the account guard, pinned EventIds (fixture ids from Python uuid5), the closed envelope. Commands and failures are in the PR body.
- Size: 975 code / 56 comment / 373 test (band ~1,200).
- Platform (nisource-interview-fa) agreed the lanes.md row and put notes on NIS-21, NIS-25, NIS-26 and NIS-27.

## Review dispositions — round 1 (merge-base..09b756b)
- F1 The privacy guard checked the schemas, not the Java records producers serialise (class 4, CONFIRMED): FIXED in 38137b4. RecordSchemaParityTest requires every record component (nested too) to be a schema property, and a fully populated record must validate. Proven: the reviewer's probe (`String newAddressLine1` on the record) now fails `everyRecordComponentIsASchemaProperty`.
- F2 ServiceRequestRejected accepted any reasonText through its constructor (class 4, CONFIRMED): FIXED in 38137b4. A compact constructor refuses any text but the canned one for the code (null is filled in). Proven: removing the check fails `aRejectionRefusesClerkTextThroughTheConstructor`.
- F3 CodeQL #6 java/potentially-weak-cryptographic-algorithm (high), EventIds.java:36: DISMISSED on GitHub as a false positive. Reason, copied: "RFC 9562 UUID v5 is defined as SHA-1 over namespace+name. EventIds uses it to derive deterministic event ids (de-duplication keys), not for any security purpose: no secret, signature or integrity check depends on it."
- F4 CI `tools` red, "stale race: only 5 of 6 survive": ROUTED to Platform (the known NIS-36 flake); the new push re-runs CI.
- Inner 1, tolerant reading depends on each service's mapper: CARDED as an AC on NIS-14, NIS-17 and NIS-18 (consumers read with FAIL_ON_UNKNOWN_PROPERTIES off).
- Inner 3, confirmed and rejected ids differ, so a racing double decision is possible: CARDED as an NIS-17 AC (decide once: a conditional update from PENDING; the loser publishes nothing).
- Inner 4, amount scale on a hand-built BigDecimal: GAP. If we do nothing, a BigDecimal not of scale 2 emits "96.2"; the source column is numeric(12,2), so the processor always has scale 2.
- Inner 5, null checks and a producer-side account check in CloudEvent: GAP. If we do nothing, a producer bug yields an event that fails consumers' guard and goes to the DLT, visible on the ops tile.
- Inner 6, behaviour after the last lookup retry: CARDED with inner 3 on NIS-17 (after 60 s keep retrying at 60 s; never DLT a 5xx; the request shows "sent to billing" until the Account Service answers).
- Inner 7, allowlist walk depth: GAP. If we do nothing, a property declared only in if/then cannot validate (every data object is closed; the reviewer proved it), and a new $ref'd object still needs an allowlist line a reviewer sees.
- Inner 8, topics.json fields not all compared: GAP. If we do nothing, retention, producer and consumer lists rely on infra reading the file itself (NIS-25).
- Inner 9, duplicate fixture ids: DROPPED (reviewer: misleads only a future replay test).
- CodeQL: #6 dismissed (F3); no other alerts.
- examined: the reviewer's list, verbatim: "every file in the range: the schemas, all 21 fixtures, topics.json, all 10 main and 6 test Java files, the allowlist, the pom, account-internal.openapi.yaml, redocly.yaml, package.json, the Dockerfile, services/pom.xml, events.md, ADR-008, the architecture, account-api.md and contracts README diffs, lanes.md, the journal and the knowledge base; counsel evidence skimmed. Context: the card, .claude/agents/reviewer.md, docs/process/shared/code-review.md, docs/process/card-review.md, nis-implement §3, the PR body, NIS-4's account-api.openapi.yaml. Commands: git diff --stat/--numstat; tools/dev/mvn -B verify (43 tests); npm run lint:api; npx vitest run (7); Python uuid5 check; gh api code-scanning alerts, gh pr checks 9, gh run view 47549133028 --log-failed; three probes in a scratch clone (record field, free text through the constructor, deleted schema guard); /code-review high on the range."

## Review dispositions — round 2 (09b756b..38137b4)
- R2-F1 The compact constructor also ran on Jackson reads, so a consumer would refuse (and DLT) a rejection carrying other canned wording, breaking the tolerant-reader rule (CONFIRMED): FIXED in 38f2611 (after the rebase). A `@JsonCreator` read factory rebuilds the text from the code and ignores the arrived text; the refusing check stays on the producer path. Proven: removing the creator fails `aConsumerReadingOtherCannedWordingNeverRefusesTheEvent` (ValueInstantiationException).
- R2-F2 The PR conflicted with main, so CI and CodeQL never ran on 38137b4: FIXED by rebasing onto c5b3526. journal.md and knowledge-base.md were append-only conflicts, resolved keeping both sides. After the rebase: reactor 47 tests green, portal 81, lint 3 files clean. Force-pushed with lease; CI runs on 38f2611. The PR body's Testing Performed is updated (47 tests, guards 8–10).
- R2-F3 NIS-4's RejectDecision.reasonText is still "customer-facing" and required: ROUTED to Services, an NIS-17 AC: the clerk's reasonText is stored in cis.work_item for ops only and NEVER passed into the event (use ServiceRequestRejected.of(code)). The wording fix in the ratified yaml is a contract-wording GAP. If we do nothing, the ops UI labels clerk text "customer-facing" though the customer sees the canned text.
- R2-F4 RecordSchemaParityTest's RECORDS map is hand-kept: GAP. If we do nothing, a fifth event record could skip the parity check (four events are fixed for this demo).
- R2-F5 The parity test compares component names, not Jackson names, and doesn't descend into List/Optional: GAP. If we do nothing, a future @JsonProperty rename or list-typed field could slip past (none exists today).
- R2-F6 The javadoc's "fully populated" applies only to Requested: DROPPED (reviewer: Requested is the only NON_NULL record; the round-trip covers the rest).
- CodeQL: #6 dismissed in round 1; the round-3 head awaits its analysis.
- examined: the reviewer's list, verbatim: "Range 09b756b..38137b4 (92 lines). Files: ServiceRequestRejected.java and RecordSchemaParityTest.java in full; RecordRoundTripTest.java, CloudEvent.java, ServiceRequestConfirmed.java, PaymentPosted.java, Enums.java callers; service-request.rejected.v1.schema.json and its fixtures; account-api.openapi.yaml (RejectDecision); docs/contracts/events.md:87; the card's plan, counsel synthesis and round-1 dispositions; docs/process/shared/code-review.md; .claude/agents/reviewer.md. Commands: gh pr view (head sha, mergeability, body); git diff --stat / git diff; tools/dev/mvn verify; three scratch-clone probes (guard deletion, nested-field addition, tolerant read of reworded text); gh api code-scanning alerts and analyses, check-runs, the PR, the merge commit's parents; gh run list; git merge-tree against main at c5b3526; /code-review high."

## Review dispositions — round 3 (ea2edb4..38f2611)
Clean round: no FIX NOW (FIX NOW count by round: 2 → 1 → 0). R2-F1 verified FIXED, with the deletion proof re-run by the reviewer against this head.
- R3-F1 events.md doesn't state the read-side rule (consumers rebuild reasonText from reasonCode): GAP. If we do nothing, the doc says less than the code, and events.md says the files win. Not pushed now: a commit after round 3 needs a round 4 (gated). Folded into NIS-17's AC (build with of(code)), which is where a producer meets it.
- R3-F2 The read side drops a wrong reasonText without any signal: DEFER, already covered by NIS-17's R2-F3 AC (the only producer builds with of(code)). If we do nothing, a producer that bypasses the record can leak text nobody notices.
- R3-F3 The javadoc "a reader never refuses" is broader than the code (an unknown reasonCode still refuses, old behaviour): GAP. If we do nothing, a new reason code shipped by the CIS before its consumers DLTs rejections until they deploy (enum changes are not "additive" per events.md).
- R3-F4 The test's mapper differs from a consumer's: DROPPED (reviewer: stricter than Boot's default, so it implies the looser case).
- R3-F5 Primitive notifyEmail defaults to false when missing: DROPPED (reviewer: old behaviour; the schema requires the field and producers are held to it).
- CodeQL: no open alerts on the finished analyses; Java analysis pending at review time (checked before merge).
- examined: the reviewer's list, verbatim: "Range ea2edb4..38f2611, 28 lines, 2 files. ServiceRequestRejected.java (full); RecordSchemaParityTest.java (diff); RecordRoundTripTest.java; Contracts.java (STRICT mapper); docs/contracts/events.md (10–16, 66, 85–92). Context: the card, .claude/agents/reviewer.md, docs/process/shared/code-review.md. Commands: gh pr view 9; git diff --stat, git diff, git log on the range; tools/dev/mvn -B verify (47, green); scratch-clone probe with @JsonCreator removed (1 error); gh api code-scanning alerts and analyses, merge commit parents; gh pr checks 9, gh run view 47550394949; /code-review high; git status --short (clean). Not done: card-review.md and nis-implement §3 not re-read this round."

## Done (2026-12-05): PR #9 squash-merged as a353805
Shipped:
- contracts/events/: envelope and four event schemas (2020-12, every object closed), 21 fixtures, topics.json (six topics keyed by account id).
- services/contracts-java:
  - records, Topics, EventTypes and the shared enums;
  - RejectReasonCode with the canned texts (the producer refuses other text; readers rebuild it);
  - EventIds (UUID v5) and EventGuards.requireAccountMatch.
- contracts/account-internal.openapi.yaml: the lookup, Mock CIS only.
- Docs: ADR-008; events.md RATIFIED; architecture §2/§5 (internal-audience table); lanes.md (Platform agreed).
AC #2 as planned: the module is the only home of the event types; NIS-14/17/18/19 adopt it (ACs added).
Checks: CI green at 38f2611 (services, portal, tools, both CodeQL); CodeQL 0 open (#6 SHA-1 dismissed as a false positive with reason).
Size: planned L (band ~1,200 by John) -> actual 994 code / 65 comment / 428 test.
Review: 3 rounds (FIX NOW 2 → 1 → 0); ten guards proven by deletion; deferred items on NIS-14/17/18 or as gaps.
<!-- SECTION:NOTES:END -->
