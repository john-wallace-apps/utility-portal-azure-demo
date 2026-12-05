---
id: NIS-5
title: 'Event contracts: ratify CloudEvents schemas, topics, keys and delivery rules'
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 17:21'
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
- [ ] #1 JSON Schemas and fixtures exist; a test validates every fixture (valid pass, invalid fail)
- [ ] #2 services/contracts-java exposes the event types; producers and consumers use it
- [ ] #3 The Data lane has restated the contract on this card; differences resolved
- [ ] #4 Counsel convened; synthesis and John's decision on the card
- [ ] #5 No customer name, address or email field in any event (never-exempt class 4)
- [ ] #6 docs/contracts/events.md marked RATIFIED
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
<!-- SECTION:NOTES:END -->
