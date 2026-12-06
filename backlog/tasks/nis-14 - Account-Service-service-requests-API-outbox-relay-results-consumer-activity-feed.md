---
id: NIS-14
title: >-
  Account Service: service requests API, outbox relay, results consumer,
  activity feed
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-06 04:16'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
priority: medium
ordinal: 3000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The heart of the customer flow (architecture §3.1).

- `POST /api/service-requests` (Idempotency-Key), `GET` list and by id with the timeline; account always from the JWT.
- Insert request, timeline steps and an outbox row in one transaction; a relay publishes `service-request.requested.v1` and records SENT_TO_BILLING.
- Consume `service-request-results` and `payments` idempotently (processed_event); update status, timeline and the activity feed.
- `GET /api/account/activity`, `GET /api/me`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A customer can only read and create requests for the account in their token (test, guard proven by deletion)
- [x] #2 Same Idempotency-Key and body returns the original request; different body returns 409
- [x] #3 Killing the app between commit and publish still publishes once (outbox test)
- [x] #4 A results event delivered twice changes status once (test)
- [x] #5 Testcontainers tests with Postgres and Kafka
- [x] #6 Serves GET /internal/service-requests/{requestId} per contracts/account-internal.openapi.yaml: only audience account-internal + role account.internal; a customer, ops-admin or cis.internal token is 403 and an unknown id 404 (four tests, each guard proven by deletion); the response is never logged (NIS-5)
- [x] #7 Publishes service-request.requested.v1 thin (no address, phone or notes) through the outbox, keyed by account id, using contracts-java records and topics.json (NIS-5)
- [x] #8 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5 review)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Still wanted?** Yes. If we do nothing: no move request can be submitted, so the demo has no flow (architecture §3.1). NIS-23 (the Playwright move video) and NIS-17's lookup both wait on it.

**Scope.** The Account Service half of the move flow, to the ratified contracts (account-api, account-internal, events), inside NIS-15's code:
1. `POST /api/service-requests`: Idempotency-Key, validation, the address and date checks (422), then request + SUBMITTED and CHECKED steps + activity + outbox row in ONE transaction. Answers 202 with the ServiceRequest.
2. `GET /api/service-requests/{id}`: four timeline steps; the stop address resolved; another account's id or a malformed id is 404.
3. `GET /internal/service-requests/{requestId}` for the Mock CIS (AC #6).
4. The outbox relay (lifted, below), publishing `service-request.requested.v1` thin, keyed by account id. On publish it records SENT_TO_BILLING (status, step, activity) in the same transaction as `published_at`.
5. Two consumers, `service-request-results` and `payments`. Each is idempotent on the event id (processed_event in the same transaction as the effect) and a tolerant reader. Results set CONFIRMED or REJECTED (with canned reason), the step and the activity row. A payment upserts a PAYMENT activity row.
6. `GET /api/account/activity?limit=` and `GET /api/me`.
7. The seed switch (`SEED`, as mock-cis's FlywaySeedConfig) and the seed fixes below.

Done = AC #1-#8 checked; driven on the lane stack with a real Keycloak token (POST, poll, relay, a results event, a payment event, activity, /me, the internal call).

**Goal.** The demo is the product: this card is the demo's spine (submit → SENT_TO_BILLING → CONFIRMED on the Status page).

**Approach** (all under `services/account-service`, package `com.demoutility.account`, unless named):
- `config/SecurityConfig`: TWO matchers are added, not one (a correction to NIS-15's note, which said only /internal):
  - `/api/me` comes before `/api/**`. It needs audience account-api AND role customer OR ops-admin, and no account claim (the contract's "any user token"; a service token is 403). A user with neither role is 403: an accepted narrowing, since every real user has one.
  - `/internal/**` needs AudienceAndRole(account-internal, account.internal). The deny-all stays last.
- `requests/`, one package for the status machine, beside OpenRequests:
  - `NewRequestValidator`: the typed body and the 422 errors[] with pointers. Messages never echo values.
  - `ServiceRequestService` (submit, read, the transitions) and `ServiceRequestRepository` (JdbcTemplate SQL; every query binds account_id).
  - `ServiceRequestController` (/api) and `InternalRequestController` (/internal).
- Checks before acceptance (422, never REJECTED):
  - schema shape;
  - `serviceAddressId` through `ServiceAddresses.owned()`: unknown and foreign give ONE fixed 422 error, `{pointer: /stop/serviceAddressId}`, byte-identical (HTTP test);
  - the start address through the CIS address check (not serviceable gives 422 on /start/address);
  - every date after today in the service zone (`DEMO_ZONE`, default America/New_York);
  - MAIL final bill needs an address.
- **Idempotency** (flagged):
  - Lookup is by (account_id from the token, key) only, so one account's key never finds another's row.
  - Bodies are compared as a CANONICAL form, not bytes: the validated body re-serialised from the typed record (unknown fields dropped, defaults NOT applied), compared as a Jackson tree. So whitespace or key order never 409s, and any real field change does. UI is told this (the NIS-10 note asked).
  - A concurrent duplicate: the UNIQUE (account_id, idempotency_key) violation is caught, then the row is re-read and compared. The same body gets 202 with the original; a different body gets 409.
  - A same-key replay returns the CURRENT state of the original request: the original id and body fields, the status as it is now. This is noted for UI.
- **Payload stored:** the canonical submitted body plus the resolved `stop.address` (the details form both GETs return). That needs no schema change. The idempotency comparison removes `/stop/address` before comparing.
- **correlationId:** the trace id of an incoming valid `traceparent`; otherwise 32 random hex. It also goes in the event's `traceparent` attribute. The response `traceparent` header and the OTel agent are NIS-22's.
- **Outbox relay, lifted.** NIS-19's reviewed `OutboxRelay` moves into a new shared module `services/outbox` (beside service-security) with one generic addition: an optional `onPublished(topic, key, id)` hook, run in the same transaction as `published_at`.
  - Account-service drains it on a `@Scheduled` fixed delay (`OUTBOX_POLL`, default 500 ms).
  - Its hook sets SENT_TO_BILLING only `WHERE status = 'CHECKED'` and inserts the step `ON CONFLICT DO NOTHING`, so a re-send or a late relay never regresses a decided request.
  - Timing with Data, since NIS-19 (PR #17) is open, waiting on John's CodeQL decision. Whichever merges second switches payment-processor to the shared module and deletes its copy. If NIS-14 is second, it edits Data's files under the agreement already on this card. Data is told today.
- **Consumers:** spring-kafka `@KafkaListener`, group `account-service`, String values parsed with FAIL_ON_UNKNOWN_PROPERTIES off. Each event goes through:
  - `EventGuards.requireAccountMatch`;
  - the result's account must equal the stored request's account (a mismatch or an unknown request goes to the DLT, never applied);
  - processed_event `ON CONFLICT DO NOTHING`; zero rows means already applied, so skip;
  - then the effect, all in one transaction.

  A decision also inserts a missing SENT_TO_BILLING step (at = the decision time) so the timeline is always four steps, even if the result beats the relay's commit. Failures: `DefaultErrorHandler`, 3 attempts, then `DeadLetterPublishingRecoverer` to `<topic>.dlt` (events.md). This is the first consumer in the repo; NIS-17 can copy it.
- **Activity:** GET reads `activity` for the token's account, newest first, `limit` 1-50 (default 20). Every request change upserts its REQUEST row (one per object, the table's UNIQUE).
- **/me:** name, given_name and email from the token; roles normalised from `realm_access.roles` or `roles` and filtered to customer and ops-admin; accountId via CurrentAccount (null when absent).
- **Seed** (`db/seed/R__seed.sql`, Services' file):
  - SR-10311's `correlation_id` `corr-2b81d0e4-5c1a` breaks the contract's `^[0-9a-f]{32}$`, so `GET /service-requests/SR-10311` would serve a contract violation. It becomes a 32-hex value.
  - SR-10311's payload gets the details form.
  - `SEED` is added to compose's account-service env (one line in Platform's file, as NIS-15 did; Platform is told).
- **Compose and config:** `KAFKA_BOOTSTRAP_SERVERS`, `SEED`, `DEMO_ZONE` and `OUTBOX_POLL` come from env.
- **Docs:** account-service README; architecture §3.1 says "the relay publishes with the request id as the key", but events.md and topics.json say the account id, so the architecture line is fixed. Journal and knowledge base too.

**Options considered.**
- (a) **One card, as written** (chosen pending counsel). The whole flow is one reviewable story and one drive. Its cost is an L card on flagged paths, so review is heavier.
- (b) **Split.** NIS-14 keeps submit, read, internal, the outbox and /me (it unblocks NIS-17's lookup and the Status page), and a new card takes the two consumers and the activity feed. The two halves are smaller, and each converges sooner. Against it: a second plan and review cycle, and the timeline would stop at SENT_TO_BILLING until both land. Counsel to weigh it, then John.
- (c) **Copy the relay** instead of lifting it: no cross-lane timing, but two copies of a class-3 mechanism. Rejected (the agreement with Data).
- For idempotency, byte comparison (simplest) was rejected: a client re-serialising the same body would get a false 409.

**Reversibility.** No schema change (V1 already holds every table). What is hard to undo:
- the stored payload shape (details form): rows written now are read by both GETs and by the Mock CIS;
- the event on the wire (ratified, built from contracts-java);
- processed_event consumer names (`account-service.service-request-results`, `account-service.payments`): renaming one re-applies old events. They are fixed as constants.

**What already knows this.**
- The account: CurrentAccount (reused).
- Address ownership: ServiceAddresses (reused).
- "Open": OpenRequests.CLOSED_STATUSES (the new status machine lives beside it and uses it).
- Topics and types: contracts-java Topics and EventTypes (used, never re-typed).
- Event ids: EventIds; the requested event uses its outbox row id (events.md).
- Reject text: contracts-java RejectReasonCode, from the event; never re-derived.
- The relay: NIS-19's OutboxRelay (lifted, not copied).
- Enums: the DB checks and contracts-java (no third copy; the Java enums are reused).

**Forest signals and grade.** Two signals:
- The status names exist as SQL strings in OpenRequests and the DB check. This card adds Java transitions that use contracts-java's RequestStatus enum. Grade MINOR (the DB check is the backstop).
- The relay would be MAJOR if copied, so it is lifted.

**Debt.**
- Removes: two relays (lifted).
- Adds: the hand-written 422 validator. It duplicates the OpenAPI schema's rules (lengths, patterns). If we do nothing, a contract change to a field rule needs a code change too, caught only by a contract test. A test validates the 202 and 422 bodies against the yaml (ContractOracle, as NIS-15).

**NOT DOING.**
- The `GET /service-requests` list in the card's description. The ratified contract has NO list endpoint ("There is no request-list endpoint", account-api.md). If we do nothing: nothing, since no screen calls it.
- BILL activity from events. No bill event exists; BILL rows come from the seed only. If we do nothing: a new statement never reaches the feed, which is not a demo path.
- The response `traceparent` header, and trace propagation through Kafka headers: NIS-22. If we do nothing until then: correlationId is still a valid trace id, but not a joined trace.
- Kafka topic creation in compose from topics.json: Platform's (already routed by NIS-19). Tests create the topics in Testcontainers. My drive creates them by hand in the lane stack and says so. If we do nothing: account-service's consumers wait for topics on a fresh stack.
- Postgres down gives 500, not 503 (NIS-15's GAP, unchanged).
- Lookup retry with backoff for the Mock CIS calling /internal: NIS-17's.

**The way out.** A 422 lists each field to fix; a 409 means the body changed under a used key, and the portal mints a new key per reviewed body; a 503 (CIS down at submit) says try again, and the same key is then safe. Each path is tested.

**Other handlers on the same event.** None: no input handling changes.

**Conflicts with principles.**
- NIS-15's handoff said "add only the /internal/** matcher", but /me's contract (no role, no account) cannot pass the existing /api/** rule, so /me needs its own matcher. It is narrower than "any", by role.
- The card's "GET list" conflicts with the ratified contract; the contract wins.
- The architecture's "keyed by request id" line conflicts with events.md; events.md wins and the architecture line is fixed.

**For the implementer.**
- Class 2: the account comes only from the token (CurrentAccount). Every SQL binds account_id. A foreign id gives 404 (GET) or the identical 422 (serviceAddressId). The /internal and /me matchers are proven by deletion on paths with no endpoint (403 vs 404, KB NIS-15).
- Class 3 analogue (events lost or applied twice):
  - outbox in the same transaction as the request;
  - published_at only after the broker ack;
  - processed_event in the effect's transaction;
  - the kill-between-commit-and-publish test (AC #3);
  - the duplicate-delivery test (AC #4).
- Class 4: the payload holds addresses, a phone and notes. It is never logged, never in an event (the thin event built from contracts-java; PrivacyAllowlistTest), never in a 422 message, and never in a log of the internal response. LogSafetyTest is extended to the new paths.
- Never log request bodies; ids only. Same image: every switch from env.

**Tests** (flagged: written with the code; each guard deleted and watched fail, recorded on the card). Testcontainers Postgres + Kafka; WireMock CIS; TestIdp tokens:
- AC #1: cross-account read 404; create acts on the token's account only.
- AC #2: same key and body → the original; same key, different body → 409; a different account with the same key → its own request; a concurrent duplicate.
- AC #3: a relay crash after commit, before send → restart publishes exactly once (the crash simulated by not draining, then a fresh relay; plus a send failure leaves published_at null).
- AC #4: the same results event twice → one status change, one step.
- AC #6: four internal-access tests.
- AC #7: event shape and key.
- AC #8: an unknown field tolerated.
- Also: the identical 422; the DLT on an account mismatch; the timeline is always four steps; activity order and limit; /me roles filtered.

**Size band.** L (301-1,000 code lines; estimate about 750-900: validation about 150, service, repo and controllers about 300, consumers about 180, relay lift and hook about 60, /me and activity about 80, config about 60). Tests are reported beside the band. Close to the top of L, hence option (b).

**Re-plan trigger.** About 2,000 code lines, or review not converging by round 3.

**Counsel.** Yes (L, flagged, seams with Data and NIS-17). Situational seat: Compliance and security (auth, roles, tokens, customer data). No Operator: nothing in Azure.

---
## Plan v2 (after counsel; John 2026-12-05: "1. yes 2. yes 3. agreed"). Where v2 and the plan above differ, v2 wins.
- **/me roles:** one claim path only. AudienceAndRole's claim reader is made public in service-security, and /me uses it for both the matcher (audience account-api AND customer or ops-admin) and the body. Tests: a role found only in an unconfigured path gives no role; an account-internal token on /me gives 403. The guard is proven by deletion. (John: fix in this card.)
- **Shared module `services/messaging`** (not services/outbox), as plain beans, no auto-configuration (John: agreed):
  - OutboxRelay lifted from payment-processor, its no-throw drain() kept, plus an onPublished(row with payload) hook in the publish transaction;
  - the quiet ProducerListener;
  - a dead-letter error handler (3 attempts, then `Topics.deadLetter(topic)`);
  - a tolerant-reader ObjectMapper.

  payment-processor switches to it (Data's go-ahead; its full suite run). lanes.md gets the module (Platform asked).
- **Decided stays decided:** a decision applies only while the status is open (CLOSED_STATUSES); the activity upsert only when that update changed a row. The relay hook does the same with `WHERE status = 'CHECKED'`. Test: CONFIRMED, then REJECTED with another id, changes once.
- **AC #3:** the broker acks, then the transaction is lost. The event is re-sent with the same id, and SENT_TO_BILLING happens once with one step. Also: a throwing hook leaves published_at null.
- **AC #6 tokens:** account-internal + role cis.internal gives 403; audience cis-internal gives 401 (the decoder is never widened).
- **contracts-java:** a RequestStatus enum (tested against the yaml) and a BusinessZone constant (America/New_York); no DEMO_ZONE env. A card moves the other zone copies.
- **Validator:** a table test judged by ContractOracle. 422 messages are fixed customer copy, never values, regexes or zone names. The CIS `/address/...` pointers are remapped to `/start/address/...`.
- **503 at submit:** NIS-15's existing handler; nothing new. NIS-41 gets the notes (POST 503, /me 403).
- **Event:** notifyEmail defaults to true; the traceparent is `00-<correlationId>-<16 hex span>-01`.
- **Seed:** NIS-14 adds only the SEED switch; the SR-10311 row fixes stay on NIS-37 (Data). If NIS-37 is not in by the demo, NIS-14 fixes the row with Data's written word.
- **Kafka:** account-service gets spring-kafka, plus `KAFKA_BOOTSTRAP_SERVERS` and the `spring.kafka.properties.*` passthrough from env. Compose env goes in one block (Platform told). Topics are created by hand for the drive, and the drive says so.
- **LogSafetyTest:** a poison event, a failed send, a 400 parse error carrying an address, a 422, the internal response.
- **Drive:** a demo rehearsal from a wiped stack with the real portal and a Keycloak user; screenshots in the PR.
- **Fallback split:** build A (messaging, submit, read, internal, relay, /me), then B (consumers, activity). If review has not converged by Sun 14:00 ET, or the code passes about 1,300 lines with B not started, merge A and card B.
- **Size:** L, estimate 1,000-1,300 code lines (John: yes, past the 1,000 gate). The re-plan trigger is about 2,000.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): for the plan, from UI's NIS-10 (service request wizard) counsel, relayed by UI (nisource-interview-92). Full synthesis on NIS-10.
1. A 422 for an unknown serviceAddressId reads identically to one for another account's id (no existence oracle).
2. Flagged guards, each tested and proven by deletion: Idempotency-Key scoped per account (one account's key never returns another's response); serviceAddressId ownership.
3. Outbox events and logs carry request and account ids only, never the payload's address, phone or notes.
Portal behaviour to honour: after an unknown outcome (network error, timeout, 5xx) the portal KEEPS the same Idempotency-Key even if the user edits the body; the existing rule settles it (first body stored → edited body 409; not stored → created under that key). The portal sends JSON.stringify of a fixed-order object. The plan must state how bodies are compared (exact bytes, or a canonical form); if it is anything other than exact for the body as sent, tell UI.

2026-12-05 16:30 ET (Services, nisource-interview-45), from NIS-15's counsel, for this card's plan:
1. Seed switch: the account seed (db/seed) is not loaded until this card adds the SEED location switch for account-service (as mock-cis's FlywaySeedConfig does). If we do nothing: the Overview activity feed and SR-10311 are missing on demo day.
2. Identical 422: NIS-15 provides `ServiceAddresses.owned(accountId, id)`, which returns empty for both unknown and foreign ids. This card's POST maps empty to ONE 422 and owns the HTTP-level test that the two bodies are byte-identical (NIS-15 AC #4 reworded).
3. NIS-15 builds the /api/** chain with decoder audiences [account-api, account-internal]; this card adds only the /internal/** matcher (AudienceAndRole account-internal + account.internal).
4. "Open request" = not CONFIRMED or REJECTED, one named constant in NIS-15's OpenRequests; keep it next to this card's status machine.

2026-12-05 17:40 ET (Services, nisource-interview-45): outbox relay, agreed with Data (nisource-interview-3a). NIS-19 (Payment Processor) builds a relay with no payment knowledge in it: rows, topic and key in; Kafka send and published_at out. This card needs the same thing. Lift NIS-19's relay into a shared module (beside service-security) rather than write a second copy; if NIS-19 has not merged when this card plans, agree the timing with Data. If we do nothing: two outbox relays to keep correct for class 3 and AC #3.

Correction (16:13 ET): the notes above headed 16:30 ET and 17:40 ET (from NIS-15) were written at about 15:58 and 16:11 ET; the times were guessed, not read from the clock.

2026-12-05 20:41 ET (Services, nisource-interview-4c): Data (nisource-interview-3a) agreed the relay lift. Whichever PR merges second switches payment-processor to services/outbox. Data gave its go-ahead for NIS-14's PR to edit payment-processor's pom, its imports, ProcessorConfig and OutboxRelay.java. Data's two asks: run the whole payment-processor suite (RelayAndLogsTest especially), and keep drain()'s no-throw contract, because PaymentFileJob's exit code reads Drained.pending. Data will say when NIS-19 merges. Plan written (83e159a); counsel running.

2026-12-05 20:45 ET (Services, nisource-interview-4c): NIS-19 merged (PR #17, f2572bc, verified on origin/main). NIS-14 is now the second to merge, so its PR switches payment-processor to services/outbox and deletes payment-processor's OutboxRelay.java (Data's go-ahead, above). The worktree rebases on main before the build.

## Senior Counsel — plan (2026-12-05)
**Seats:** the Investigator; the core four; Compliance and security (auth, roles, tokens, customer data). No Operator (nothing in Azure). Reports: docs/evidence/NIS-14/counsel/*.md (in the PR). The plan was read at 83e159a.

**Facts that changed the plan:**
- contracts-java has NO RequestStatus enum.
- The quiet ProducerListener (NIS-19 F7) lives in ProcessorConfig, not in OutboxRelay.
- Seed data is Data's lane (lanes.md), and NIS-37 already carries both SR-10311 fixes (meterAccess, 32-hex correlation id).
- account-service has no Kafka dependency or compose Kafka env yet.
- Compose creates no topics.
- The event's traceparent needs a full `00-<trace>-<span>-<flags>` value.
- The CIS check's 422 pointers are `/address/...`.
- NIS-19 merged (f2572bc) during the run.
- NIS-17 does not depend on NIS-14.

**Agreement (all seats):**
- One card: no split (b), because CONFIRMED is the demo's payoff.
- Authorization design sound: the account from the token, every query binds account_id, idempotency per account, the identical 422, results checked against the stored request's account.
- /me must read roles from ONE claim path (JWT_ROLE_CLAIM, through AudienceAndRole), not "realm_access.roles or roles".
- The quiet producer listener must move with the relay.
- 503 at submit: keep NIS-15's existing handler, nothing new; the contract wording goes to NIS-41.
- The zone is a constant, not new env.

**Splits:**
- Seed fixes in NIS-14 (Pragmatist, User advocate) or NIS-37 (Architect). FACT, settled by lanes.md: Data owns seed data and NIS-37 has the fix. NIS-14 adds only the SEED switch. If NIS-37 cannot land before the demo, NIS-14 fixes the row with Data's written agreement.
- Shared module: services/outbox, relay plus listener (plan, Pragmatist), or services/messaging (Architect): relay, quiet listener, a dead-letter error handler using Topics.deadLetter (Spring's default suffix is `.DLT`), a tolerant-reader mapper; NIS-17 and notification-worker reuse it. VALUE, low stakes. Recommend messaging, as plain beans, not auto-configuration: about +40 lines, and the dead-letter suffix and log hygiene are what a copy gets wrong.
- Size: the plan says 750-900; the Pragmatist expects 1,000-1,300. An estimate over 1,000 before code is a gated step: John.

**SAFETY (class 2), for John at plan time.** Risk: the portal shows the ops console from /me's roles (session.tsx:44), so a second role-claim path could show an ops screen to a non-ops-admin. Fix in this card (about 15 lines, guard proven by deletion); every seat recommends it.

**Added to the plan:**
- R1. "Decided stays decided": a decision applies only when the status is open (OpenRequests.CLOSED_STATUSES), and the activity upsert only when that row changed. The same goes for the relay hook. Test: CONFIRMED, then REJECTED with another id, changes once. NIS-17 told to de-duplicate `requested` on its id.
- R2. AC #3 test: the broker acks, then the transaction is lost. Re-sent with the same id; SENT_TO_BILLING once, one step.
- R3. The hook gets the payload (the requestId is in data); one idempotent statement; a throwing hook leaves published_at null.
- R4. AC #6: account-internal + role cis.internal gives 403; audience cis-internal gives 401. Never widen the decoder.
- R5. RequestStatus in contracts-java, tested against the yaml. A BusinessZone constant there; a card to move the other five copies.
- R6. The validator judged by ContractOracle in a table test. 422 messages are fixed customer copy (shown verbatim, NewRequestPage.tsx:134). CIS `/address` pointers remapped to `/start/address`.
- R7. LogSafetyTest: a poison event, a failed send, a 400 parse error with an address, a 422, the internal response.
- R8. Drive as a demo rehearsal from a wiped stack (topics created by hand, said so); screenshots in the PR.
- R9. Fallback split: build A (submit, read, internal, relay, /me) then B (consumers, activity). If review has not converged by Sun 14:00 ET, or the code passes about 1,300 lines with B not started, merge A and card B.

**Routed:**
- Platform: Event Hubs Send rights per producer; APIM never routes /internal; outbox search_path for NIS-34.
- NIS-41: /me has no listed 403; POST has no listed 503.
- NIS-17: add the dependency on NIS-14.

**Dropped:**
- DEMO_ZONE as env: no source asks for it.
- A new 503 path: NIS-15's covers it.
- Auto-configuration for messaging: magic for three services.
- Cutting the payments consumer now: kept until the fallback trigger.

**Slope:** flat to down (two relays become one; one role parser instead of two).
**Mechanism:** none new; the Investigator caught each fact.

changed: /me roles on one path; decided stays decided; real AC #3 window; seed to NIS-37; shared messaging module; RequestStatus and BusinessZone homes.
became: plan v2 (below), band L, estimate 1,000-1,300 (gated).
counsel paid: one class-2 gap and one status-flip gap found before code.

2026-12-05 20:50 ET (Services, nisource-interview-4c): WAITING on John before code: (1) the class-2 /me fix in this card or carded at high; (2) the size estimate of 1,000-1,300 code lines, over the 1,000 gate; (3) services/messaging versus services/outbox. The plan is revised to v2 on his answers.

2026-12-05 21:32 ET (Services, nisource-interview-4c): John's words, verbatim, to the three questions (the /me class-2 fix here; 1,000-1,300 lines; services/messaging): "1. yes 2. yes 3. agreed". Plan v2 written. Building part A.

2026-12-05 21:34 ET (Services, nisource-interview-4c), agreements:
- Platform (nisource-interview-7a) agreed that NIS-14's PR adds KAFKA_BOOTSTRAP_SERVERS=kafka:9092 and SEED=true to docker-compose.yml's account-service block. lanes.md is LEFT OUT of NIS-14: Platform adds services/messaging/ to the Services row in PR #22 (NIS-45). Platform recorded APIM's /internal refusal on NIS-27, per-topic Send rights on NIS-25, and search_path per role on NIS-34.
- UI (nisource-interview-e2) filed NIS-50 (RejectDecision.reasonText contract wording), gated, in Later. For NIS-17: OneHomeTest should check each code→text pairing (only 2 of 4 are tested today).

2026-12-05 23:05 ET (Services, nisource-interview-4c): built and driven; PR #26 open at 549c0f5. Review round 1 starting.
- Tests at the head, rebased on main (NIS-20 merged): contracts-java 39, service-security 3, test-support 4, account-service 99, payment-processor 62; 0 failures.
- Guard proofs: 11 deleted alone, each test red (docs/evidence/NIS-14/guard-proofs.md). processed_event needed its own test, because the effects are idempotent too.
- Drive: docs/evidence/NIS-14/drive.md (wiped lane stack, real Keycloak, Mock CIS and Kafka; the topics created by hand). It found that the consumer group was named after the listener ids; fixed and tested.
- Size: 1,212 code lines, inside John's 1,000-1,300.

## Review dispositions — round 1 (2a4dff3..549c0f5)
- Reviewer: the reviewer agent type (loaded). 0 FIX NOW, 7 DEFER, 2 DROP. No never-exempt finding. The reviewer's suite: 39/3/4/99/62, 0 failures. CI green.
- F1 A hook that keeps failing makes the whole batch re-publish forever (the hook runs inside the 100-row batch transaction): CARDED NIS-54 (medium).
- F2 sentToBilling and decide take the same two locks in opposite order, a possible deadlock (no loss: retried or deduped): CARDED NIS-54, with F1.
- F3 A same-key retry after midnight ET can get 422 "after today" instead of the original: GAP. If we do nothing: a retry across midnight ET shows a misleading 422 for a request that went through (very rare).
- F4 A replay answers with the CURRENT state, but the contract says "original 202 and body" (the plan chose this and told UI): ROUTED NIS-41 (wording item e).
- F5 Once seeded, starting with SEED off fails Flyway validation (in mock-cis too): CARDED NIS-55 (medium).
- F6 /api/me can return null name, givenName or email where Me requires strings: ROUTED NIS-41 (wording item f).
- F7 SR-10311, now reachable, breaks the contract (correlationId pattern, no meterAccess): ROUTED Data, NIS-37 (note added; the plan's fallback stands).
- F8 STOP and MOVE accept an INACTIVE service address (the plan asked for ownership only): GAP. If we do nothing: billing decides downstream; a PRD question, not this card.
- F9 Dead letters go to the same partition number on <topic>.dlt: DROPPED, for the reviewer's reason (events.md: a DLT has its source's partition count; topic creation is Platform's).
- CR6 The relay holds row locks during slow sends: DROPPED, for the reviewer's reason (a sub-case of F1, fixed with it).
- Also from counsel R5: CARDED NIS-56 (BusinessZone: move the other America/New_York copies).
- CodeQL: 0 open alerts on refs/pull/26/merge; the analysis passed.
- examined: the range origin/main...549c0f5, 55 files, +3,218/−27. Main code read in full: ServiceRequests, ServiceRequestStore, NewRequestValidator, Trace, EventConsumers, MessagingConfig, OutboxDrain, the three web controllers, Activity, ActivityController, FlywaySeedConfig, the SecurityConfig and application.yml diffs, the messaging module, the AudienceAndRole diff, the payment-processor switch, compose, the Dockerfile. Tests: the method lists of every new class; ConsumersTest's setup, duplicate, processed_event, feed and limit tests; OutboxTest's crash test; InternalAndMeTest's internal tests; RequestLogSafetyTest in full. Docs: guard-proofs.md, drive.md's topics section, V1, the account-api yaml (POST, Me, parameters), account-internal, account-api.md on idempotency, events.md and topics.json on dead letters. Commands: gh pr view (before and after), git diff, the Maven suite, the code-scanning API, gh pr checks, /code-review high, git status and rev-parse (before and after).
- Converged: no FIXED item, so no further round.
<!-- SECTION:NOTES:END -->

## Final Summary

<!-- SECTION:FINAL_SUMMARY:BEGIN -->
Shipped in PR #26 (squash 8e25de2), 2026-12-05.
- POST /api/service-requests (per-account idempotency on canonical bodies; fixed-copy 422s; one identical 422 for unknown or foreign service addresses; CIS serviceability) and GET /api/service-requests/{id} (four-step timeline, stop address resolved).
- GET /internal/service-requests/{id} (account-internal + account.internal only). GET /api/me (roles from the one configured claim path: the class-2 fix John chose to do here). GET /api/account/activity.
- services/messaging, the new shared module: NIS-19's OutboxRelay lifted with a publish hook, QuietProducerListener, DeadLetters, TolerantReader. payment-processor switched to it.
- Consumers in group account-service for service-request-results and payments: once-only via processed_event, decided stays decided, mismatches dead-lettered.
- contracts-java RequestStatus and BusinessZone; the SEED switch; compose Kafka and SEED env.
Size: planned L (John approved 1,000-1,300) -> actual 1,212 code / 194 comment / 925 test / 28 prose.
Checks: CI green (CodeQL, services, portal, stack, tools); CodeQL 0 alerts. Local at the merged head: 39/3/4/99/62, 0 failures.
Review: round 1, 0 FIX NOW. Deferred to NIS-54 (outbox per-row commit and lock order) and NIS-55 (Flyway seed switch); routed to NIS-41 and NIS-37; two GAPs recorded. NIS-56 carded from counsel.
Guards: 11 proven by deletion, plus the consumer-group test. Drive: docs/evidence/NIS-14/drive.md.
Not built: GET /service-requests (no list endpoint in the ratified contract). The SR-10311 seed row is NIS-37's.
<!-- SECTION:FINAL_SUMMARY:END -->
