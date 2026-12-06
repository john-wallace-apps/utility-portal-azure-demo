---
id: NIS-17
title: >-
  Mock CIS: work-queue consumer, confirm and reject, auto-confirm, results
  publisher, ops read APIs
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-06 16:10'
labels:
  - sun
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
  - NIS-14
priority: medium
ordinal: 6000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

ADR-007. Consume `service-request.requested.v1` into `cis.work_item` (idempotent). Ops endpoints to list, confirm and reject (role ops-admin); each decision publishes the result through an outbox. Auto-confirm scheduler with the configured delay. Ops settings, payment-runs and quarantine read endpoints (reading payment_ops). The dead-letter summary moved to NIS-57 (John, 2026-12-06).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A non-ops-admin token gets 403 on every ops endpoint (test, guard proven by deletion)
- [x] #2 Confirm or reject publishes exactly one result event, even on retry
- [x] #3 Auto-confirm confirms after the delay when on, and never when off
- [x] #4 Duplicate requested-event delivery creates one work item
- [x] #5 On consuming service-request.requested.v1, fetches the details from GET /internal/service-requests/{id} (ACCOUNT_SERVICE_INTERNAL_URL, internal ingress, never APIM); 5xx or timeout retried with backoff 1s/10s/60s outside the 3 poison attempts; 404 or an accountId mismatch → service-requests.dlt; never logs the response (NIS-5)
- [x] #6 Rejected events carry the canned reasonText for each reasonCode from contracts-java (John, 2026-12-05: no clerk free text in events); every consumer uses EventGuards.requireAccountMatch (NIS-5)
- [x] #7 Decide once: confirm/reject/auto-confirm is a conditional update from PENDING; the loser of a race publishes nothing. A lookup that keeps failing (5xx) keeps retrying at 60 s and is never dead-lettered (NIS-5 review)
- [x] #8 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5)
- [x] #9 The reject path stores the clerk's reasonText in cis.work_item for ops only and NEVER passes it into service-request.rejected.v1: build the event with ServiceRequestRejected.of(code) (NIS-5 review R2-F3)
- [x] #10 A non-uuid runId in /api/ops/payment-runs/{runId}/quarantine is 404, never 500 (moved from NIS-16 AC #8: the only run-id path is NIS-17's)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v2 (Services, nisource-interview-60, 2026-12-06; v1 + the counsel synthesis in the notes)

**Still wanted?** Yes. If we do nothing, the demo's spine stops at SENT_TO_BILLING: nothing confirms or rejects a request. NIS-23 (the Playwright move flow) and the ops console (NIS-12/13, built on mocks) wait on it.

**Scope.** The Mock CIS consumes `service-request.requested.v1`, fetches the details from account-service `/internal`, and keeps one `cis.work_item` per request. The ops routes under `/api/ops/**` (ops-admin, already gated by NIS-16): list the queue; confirm; reject; GET/PUT settings; payment runs; quarantined rows. Each decision publishes exactly one result through `cis.outbox`. An auto-confirm scheduler runs on the stored settings. Done means ACs #1-#10 hold, tested and driven on the lane stack: submit on account-service → work item → confirm and reject over the API → account-service shows CONFIRMED or REJECTED.

**Goal.** Demo spine (PRD move flow, ADR-007): the customer's timeline waits, then advances, from an ops action or auto-confirm.

**Approach** (all in `services/mock-cis` unless named):
1. **Consumer** `cis/requests/RequestConsumer`: listener id and processed_event name `mock-cis.service-requests`, `idIsGroup = false`, group `mock-cis`. Flow:
   - read the event (TolerantReader) and run `EventGuards.requireAccountMatch`;
   - skip if `processed_event` already has it (cheap pre-check);
   - call the lookup (outside any transaction);
   - require the returned accountId to equal the event's;
   - in ONE transaction: insert `processed_event` ON CONFLICT DO NOTHING; if fresh, insert `work_item` ON CONFLICT (request_id) DO NOTHING, with payload = the lookup's `details` plus the event's `notifyEmail` written into it (one home: the event's required boolean), submitted_at from the event, status PENDING.

   AC #4 has two guards: the event id, and the request id.
2. **Lookup** `cis/requests/AccountLookup`: a RestClient on `ACCOUNT_SERVICE_INTERNAL_URL` with `ServiceTokens.clientCredentials` (the mock-cis client, audience account-internal), connect and read timeouts from env. Outcomes:
   - 200 → details, read as a raw tree; a parse failure is wrapped;
   - 404 that is problem+json with type `https://demoutility.example/problems/not-found` → `Refused` (poison, DLT after 3 attempts);
   - any other 404 (a misrouted URL), 5xx, timeout, connection refused, 401, 403, or a token-endpoint failure (OAuth2 client exceptions) → `LookupUnavailable` (transient).

   Why 401 and 403 are transient: a misconfigured identity or role must stall the queue, not dead-letter requests; a stuck request resumes on its own once fixed. Only a 401 drops the cached token (NIS-47 fixes 403). This is this card's reading of events.md's "5xx or timeout", not a contract change.

   Every retry logs one WARN: request id, status or exception class, attempt; never a body.

   Class 4: `Refused` and `LookupUnavailable` carry ids and the status only, with NO cause. Never logged: the response or its body.
3. **Error handler** in `services/messaging` `DeadLetters`: an overload `errorHandler(template, Class<? extends Exception> transientType)`. It uses `setBackOffFunction`, unwrapping `ListenerExecutionFailedException` to its cause: the transient type gets 1 s, 10 s, 60 s, then 60 s forever, and is never recovered to the DLT; everything else keeps the existing 3 attempts then `<topic>.dlt`. The existing one-arg method keeps its behaviour, with one class-4 hardening for every caller: the recoverer drops the exception message, cause and stack-trace headers from DLT records (`excludeHeader`). While retrying, the partition waits, so per-account order holds ("a slow CIS slows confirmations, never the portal"). `max.poll.interval` (5 min) is above the 60 s sleep.
4. **Decide once** `cis/workqueue/WorkQueue`:
   - confirm, reject and auto are each a conditional update from PENDING, `UPDATE … WHERE request_id = ? AND status = 'PENDING' RETURNING …`, and the outbox row is inserted in the SAME transaction. 0 rows → 409 if the item exists, else 404. The loser of a race publishes nothing (AC #7).
   - Event ids come from `EventIds.requestConfirmed/Rejected`, inserted ON CONFLICT (id) DO NOTHING, so a retry cannot publish twice (AC #2).
   - Every event field (accountId, type, notifyEmail) comes from the stored work_item row, never the request.
   - `cisOrderNumber` is derived: `CIS-8` + the request id's digits (SR-10482 → CIS-810482). Both patterns are ratified; it is deterministic on retry, never collides with the seed's 77xxxx, and needs no migration (Data owns migrations; NIS-37 holds cis V2).
   - Reject builds `ServiceRequestRejected.of(requestId, accountId, type, notifyEmail, rejectedAt, code)`: the clerk's `reasonText` is stored in `work_item.reason_text` for the ops view only and never reaches the event (AC #6, #9).
5. **Results publisher:** the shared `OutboxRelay` (no hook), an `OutboxDrain` @Scheduled on `OUTBOX_POLL_MS`, `QuietProducerListener` as a bean. The shape is copied from account-service's MessagingConfig; nothing domain-specific is copied.
6. **Auto-confirm** `cis/workqueue/AutoConfirm`: @Scheduled every `AUTO_CONFIRM_POLL_MS` (default 1 s). It reads `ops_setting` each tick (a missing row means off); when on, it confirms (decided_by AUTO) the PENDING items with `received_at <= now - delay`, through the same conditional update, oldest first, at most 50 per tick, each in its OWN transaction, so one bad item never blocks the rest. Off → nothing (AC #3).
7. **Ops API** `cis/ops/OpsController`:
   - GET `/api/ops/work-queue`: status default PENDING, limit 1-50 default 20, oldest first;
   - POST `…/{requestId}/confirm` and `/reject`;
   - GET and PUT `/api/ops/settings`: 0-600 s, both keys upserted in one transaction;
   - GET `/api/ops/payment-runs`: `payment_ops.payment_run`, newest first, limit 1-50 default 20;
   - GET `/api/ops/payment-runs/{runId}/quarantine`: a non-uuid or unknown run → 404 (AC #10), by row number.

   Bodies follow the contract; 422 for a bad body uses the existing ProblemAdvice/FieldError, and never echoes values.
8. **Config, same image:** `KAFKA_BOOTSTRAP_SERVERS`, `ACCOUNT_SERVICE_INTERNAL_URL`, `ACCOUNT_INTERNAL_TOKEN_URI`, `ACCOUNT_INTERNAL_CLIENT_ID`, `ACCOUNT_INTERNAL_CLIENT_SECRET`, `ACCOUNT_INTERNAL_SCOPE` (blank locally, so not in compose; Entra's `.default` in Azure), timeouts, poll intervals. `docker-compose.yml`'s mock-cis block: five env lines plus kafka in depends_on (Platform agreed, see notes). Datasource `logServerErrorDetail=false` (class 4: the PG driver otherwise quotes the failing row). The pom adds spring-kafka, messaging and contracts-java. The env names and `minReplicas: 1` go to Deploy for NIS-25.
9. **OneHomeTest** (contracts-java): assert all four RejectReasonCode→customerText pairings (UI's ask).

**Options considered.**
- (a) **Recommended (all seats): split the dead-letter summary off** (`/api/ops/dead-letters/summary`) into a new Services card after NIS-18 (Notification Worker). Its headline number, DEAD-LETTERED EMAILS (NIS-13's tile), can't exist before the Worker sends email. Counting it needs a Service Bus SDK in mock-cis and a peek-only Listen rule from Deploy on the dev namespace. The events half (Kafka admin `offsetsForTimes` over the three `.dlt` topics) is small but can't ship alone, because the contract returns both. Against it: until then the tile shows its error state on the live stack (NIS-13 has a QueryPanel for that). **Needs John's word: it narrows the card's description.**
- (b) Keep it whole: add the Service Bus SDK and the peek now, and wait on Deploy's rule to drive it. About +120 lines, a cross-lane dependency mid-card, and email dead-letters stay at 0 until NIS-18 anyway.
- Lookup inside the listener vs. a two-phase "received then enriched" item: inline is simpler and matches events.md (fetch on consume). A two-phase item would add a status the contract doesn't have. Rejected.

**Reversibility.**
- V2 sequence: additive.
- The result events and the topic are contracts already ratified (no change).
- processed_event names are permanent: renaming one re-applies old events, so `mock-cis.service-requests` is fixed now.
- The DeadLetters overload is additive.

**What already knows this.**
- Sources: the requested event (thin), the `/internal` lookup (the only home of the details), `ops_setting` (the settings; seeded false/10), `payment_ops` tables (read-only grant).
- Holders and deciders: `work_item_decided` CHECK (the DB backstop for decided_at/decided_by); RequestStatus/ConfirmedBy/RejectReasonCode enums in contracts-java; ServiceRequestRejected (refuses non-canned text); EventIds; events.md delivery rules; account-service's "decided stays decided" (the consumer side).
- Inherited rules: account from the token (ops routes have no account scope: ops-admin sees all, by contract); no customer data in logs or events (ADR-008); tolerant reader; 3 attempts then DLT; lookup retry 1/10/60.

**Forest signals and grade.** `forest.py --days 90` over services/mock-cis, services/messaging, services/contracts-java, docker-compose.yml: no signals (9 cards). Status strings live in the DB check and the Java enums: MINOR, kept (the DB check is the backstop). **Grade MINOR.**

**Debt.**
- Adds: a second outbox drain scheduler class, about 10 lines, the twin of account-service's. Two copies are cheaper than a shared bean that every producer must opt out of. If we do nothing: two 10-line twins; lift it at the third.
- Adds: hand-written 422 checks for RejectDecision and OpsSettings, mirroring the yaml. ContractOracle tests validate the bodies against the yaml.
- Removes: a class-4 leak path in shared DeadLetters (the DLT exception headers), for every consumer.

**NOT DOING.**
- The dead-letter summary (option a). If we do nothing: the ops console's dead-letter tile errors on the live stack until the follow-up card.
- The same `logServerErrorDetail` hardening for account-service and payment-processor: a new card at high (John's word asked). If we do nothing: a constraint failure there can quote a row into a log.
- A wrong `ACCOUNT_SERVICE_INTERNAL_URL` that returns a problem-type not-found would still dead-letter (unlikely: only account-service emits that type).
- SR-10311's seeded payload carries extra keys (requestId, accountId, submittedAt) beyond ServiceRequestDetails; the response passes them through. If we do nothing: one seeded item's `details` has 3 extra fields, which the tolerant portal ignores. That's Data's seed (NIS-37), told on the card.
- No paging cursor (the contract has none).
- NIS-50 (reasonText contract wording) stays gated in Later.

**The way out.** A confirm or reject on a decided item gets 409 "Already handled": the clerk refreshes the queue. A lookup that keeps failing leaves the request SENT_TO_BILLING and retries every 60 s; the way out is fixing account-service, after which it proceeds on its own.

**Other handlers on the same event:** none (no input handling).

**Conflicts with principles:** none found. "Azure hands-on is goal one": the lookup token is ServiceTokens, the same Azure switch (NIS-26).

**For the implementer.**
- Class 2: every /api/ops route under the NIS-16 gate. AC #1 is tested on all seven routes with no token, a customer token, a service token and an ops-admin token. The guard is proven by WEAKENING it (drop the role half of AudienceAndRole), because deleting the matcher falls through to denyAll and proves nothing.
- Decide-once tests are cross-decision (confirm then reject, reject then confirm, auto then clerk): exactly one outbox row, then a 409. Proven by deleting `AND status = 'PENDING'`.
- The transient classifier is tested through Testcontainers Kafka (a 500 stub keeps retrying and never reaches the DLT; a problem-type 404 reaches it).
- Class 4: never log the lookup response, the work_item payload, the clerk's reasonText, or the reject body; exceptions carry ids only. Extend LogSafetyTest with a marker in 200 (wrong account), 404 and 500 lookup bodies, in a reject reasonText, and in a constraint-failing payload. Assert it appears in no log, no DLT header, no error response and no outbox row; delete each hardening line to watch the test fail.
- At-least-once: processed_event and work_item commit together; the outbox row commits with the decision.
- Same image: no localhost or fixed URL in code.
- Test with `-pl services/mock-cis -am`. Use Testcontainers Postgres and Kafka; the lookup is stubbed by a JDK HttpServer serving 200/404/500/slow.

**Size band: L** (estimated 500-700 code lines). **Risk flag: flagged** (authz on ops, decide-once, the outbox, writes customer data). **Re-plan trigger:** 1,000 code lines, or review round 3. **Cut line:** past about 850 code lines, or the spine not driven by 18:00 ET Sunday 2026-12-06, the payment-ops reads and AC #10 move to a follow-up S card.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): AC #10 moved here from NIS-16 (its plan; the run-id path is an ops endpoint). From NIS-16's counsel: Mock CIS /api/** is already gated in NIS-16 as aud account-api AND role ops-admin (fail closed); NIS-17 adds the routes under it. Reuse services/service-security and services/test-support (NIS-16). The lookup is proven by test only until NIS-14 merges (outgoing holder's caution).

2026-12-05 16:28 ET, seam note from NIS-33 (dev Service Bus namespace; Platform, nisource-interview-6a). For /ops/dead-letters/summary emails.count: the email-outbound queue has queue-scoped SAS rules send and listen (the Notification Worker's), and its guard forbids Manage rights and the namespace root key. Reading the count through the admin API needs Manage, so count by PEEKING the $DeadLetterQueue sub-queue (peek-only, never receive) with your OWN Listen rule. Adding it is one entry in infra/dev-servicebus.bicep's queueRules (and the same in NIS-25): ask Platform. Never borrow the Worker's listen string: it can consume live email commands, which carry email addresses.

2026-12-05 21:32 ET (Services, nisource-interview-4c), from NIS-14's counsel: (1) depends on NIS-14 (the /internal lookup; the dependency is added); (2) de-duplicate service-request.requested.v1 on its event id, because the relay can re-send it, and a second pass could produce a conflicting decision (NIS-14 also guards: a decided request stays decided); (3) reuse services/messaging (dead-letter handler with Topics.deadLetter, quiet producer listener, tolerant reader, outbox relay) from NIS-14, never a copy.

2026-12-05 22:06 ET (Services, nisource-interview-4c): correction to the 16:28 seam note from NIS-33. infra/ now belongs to the Deploy lane (NIS-51), so the DLQ peek-only Listen rule in infra/dev-servicebus.bicep's queueRules (and NIS-25) is asked of DEPLOY, not Platform.

2026-12-06 00:15 ET (Services, nisource-interview-60): Platform (nisource-interview-03) agreed in writing: Services may add to docker-compose.yml's mock-cis block, in NIS-17's PR, KAFKA_BOOTSTRAP_SERVERS, ACCOUNT_SERVICE_INTERNAL_URL, ACCOUNT_INTERNAL_TOKEN_URI, ACCOUNT_INTERNAL_CLIENT_ID, ACCOUNT_INTERNAL_CLIENT_SECRET, plus kafka (service_healthy) added to the existing depends_on map, keeping postgres. Names kept as planned. Counsel convened on plan v1 (Investigator first; seats: core four + Operator (schedulers) + Security (tokens, roles, customer data)).

## Senior Counsel — plan (2026-12-06)
**Seats:** Investigator; User advocate, Risk, Architect, Pragmatist (core); Operator (two schedulers, the Azure run); Security (tokens, the ops role, customer data in work_item). Reports: docs/evidence/NIS-17/counsel/*.md (ride in the PR).

**Facts that changed the plan (Investigator, plus seats):**
- The V2 migration collides with NIS-37's planned cis V2, and migrations are Data's path (lanes.md). It is also a schema change after ratification.
- Only a 401 drops the cached service token, not a 403 (NIS-47 F2).
- `payload->>'notifyEmail'` can be NULL; the event's notifyEmail is required.
- The real call is `ServiceRequestRejected.of(requestId, accountId, type, notifyEmail, rejectedAt, code)`.
- `GET /ops/payment-runs` takes `limit`.
- The pom needs spring-kafka, messaging and contracts-java.
- account-service's own 404 for an unknown request is problem+json with type `https://demoutility.example/problems/not-found` (ServiceRequestController:76, read by me).

**Agreement (all seats):**
- Option (a): split the dead-letter summary off.
- notifyEmail comes from the event.
- 403 stays transient, with the reason corrected.
- The ops gate (NIS-16) holds.

**Splits:**
- VALUE, the order number:
  - Architect: derive it, `CIS-8<request digits>` (no schema change).
  - Pragmatist: keep the V2 and have NIS-37 take V3.
  - **Taken: derive.** No gate, no clash, deterministic on retry.

**SAFETY (class 4), Risk F1 and Security #2:**
- Customer data can reach logs and DLT headers in two ways:
  - the PG driver's "Failing row contains (...)" detail;
  - RestClient and Jackson exception messages that quote the lookup body.
- **Recommend fixing in this card:**
  - `logServerErrorDetail=false` on mock-cis's datasource;
  - lookup exceptions that carry ids and status only, with no cause;
  - DeadLetters (shared) drops the exception message, cause and stack-trace headers from DLT records;
  - each fix proven by a marker in LogSafetyTest, deleting each line to watch the test fail.
- The same driver property for account-service and payment-processor goes on a new card at high. **John's word asked.**

**Recommendation (in plan v2):**
1. A 404 counts as `Refused` (dead-lettered) only when it is problem+json with the not-found type. Any other 404, 5xx, timeout, 401, 403 or token-endpoint failure is `LookupUnavailable`: retried 1/10/60 s, then 60 s forever, with one WARN per retry (request id, status or exception class, attempt; never a body). User advocate, Operator, Architect, Risk.
2. The backoff function unwraps `ListenerExecutionFailedException`'s cause. Tested through Testcontainers Kafka (Risk F2).
3. The guard proof weakens the guard (drop the role half) rather than deleting the matcher, which falls to denyAll. Every route is tested with no token, a customer token, a service token and an ops-admin token (Security #1, Risk).
4. The decide-once tests are cross-decision: confirm then reject, reject then confirm, auto then clerk. Each expects one outbox row and a 409 (Risk F3).
5. The result event's fields come from the stored work_item row, never the request (Security #3).
6. Auto-confirm commits each item in its own transaction; a missing setting means off (Risk F4).
7. Cut line: past about 850 code lines, or the spine not driven by 18:00 ET Sunday, the payment-ops reads and AC #10 go to a follow-up S card (Pragmatist).

**Slope:** flat. The changes harden shared code (DeadLetters) instead of adding a check per call site, and the derived order number removes a migration.

**Dropped:**
- Kept V2/V3: cut by the derive split.
- A UI `notFound` message for the dead-letter tile: goes on the follow-up card, not this one.
- `AUTO_CONFIRM_POLL_MS` about 5000 in Azure, and `minReplicas: 1`: routed to Deploy (NIS-25), not code here.
- Blank secret in managed-identity mode: NIS-26's question.
- Azure Monitor metric for the email count: goes on the follow-up card.

**Mechanism:** none new. The Investigator's checks caught every fact.

changed: order number derived (no V2); notifyEmail from the event; problem-type 404 discrimination; token failures transient; cause-unwrapping classifier; class-4 hardening (driver detail, exception messages, DLT headers); guard proof by weakening; cross-decision tests; per-item auto-confirm; cut line.
became: plan v2.
counsel paid: yes. Two never-exempt leaks and a classifier that would have dead-lettered every outage were found before code.

2026-12-06 00:28 ET (Services, nisource-interview-60), John's words on the counsel's two questions:
- "1. yes" to "Split the dead-letter summary into its own card after NIS-18?" Carded as NIS-57 (ops dead-letter summary; depends on NIS-17, NIS-18). The description above is narrowed to match.
- "2. yes" to "Fix the two customer-data leaks in this card, and card the same database-setting fix for account-service and payment-processor at high?" In this card: logServerErrorDetail=false (mock-cis), cause-free lookup exceptions, DeadLetters dropping the exception headers. Carded as NIS-58 (driver detail off in account-service and payment-processor), high.
Next: build plan v2 in spine order (consumer, lookup, decide, publisher; then settings and auto-confirm; then the payment-ops reads).

2026-12-06 00:36 ET (Deploy, nisource-interview-a4, from NIS-25 counsel; John agreed 2026-12-06 "2. yes"). In Azure, account-service and mock-cis get EXTERNAL ingress, because APIM Consumption has no VNet and can't reach internal-only apps. AC #5's "internal ingress only" for account-service /internal/** becomes: reachable on the public FQDN, guarded by the account-internal audience and role check, which the service already tests. ACCOUNT_SERVICE_INTERNAL_URL is still account-service's environment-internal FQDN, never APIM. Also: infra/dev-servicebus.bicep will pass disableLocalAuth: false explicitly (NIS-25 splits that parameter out of the module). If you add a Listen rule there, rebase on NIS-25's PR or keep that line.

2026-12-06 00:44 ET (Services, nisource-interview-60), build progress on branch NIS-17-mock-cis-work-queue (wt/NIS-17), not yet pushed.
- Built: DeadLetters overload plus header exclusion; AccountLookup with LookupUnavailable/Refused; RequestConsumer; WorkQueue (decide once) with ResultEvents; AutoConfirm; OpsSettings; OpsController; PaymentRunsController; MessagingConfig; pom; application.yml; compose (Platform's word); OneHomeTest pairing.
- RequestConsumerTest 11/11 green on Testcontainers Kafka. Decision, OpsSecurity, PaymentRuns and WorkQueueLogSafety tests are written and compile. Paused: the Coordinator asked every lane to hold Docker suites while John restarts Docker.
- Small additions to plan v2, recorded here (none changes a contract):
  (1) The result event's traceparent continues the customer's trace. The requested event's traceparent is kept in work_item.payload under "traceparent", stripped from every ops response; the span comes from the event id, so a re-send is byte-identical.
  (2) The transient retry steps come from env LOOKUP_RETRY_MS, default 1000,10000,60000 (events.md); tests use 200,400,800.
  (3) The lookup stub is WireMock, as in account-service's tests, not a JDK HttpServer.
  (4) NOT DOING: the traceparent RESPONSE header the contract asks of every response. No service sets it yet; NIS-22 (OTel agent) owns it. If we do nothing: ops responses lack the header until NIS-22.
  (5) Out-of-range limit is clamped to 1-50 (the ops reads have no 400 in the contract); an unknown status is 400 (bad-request problem).

2026-12-06 01:08 ET (Services, nisource-interview-60): PR #32 open at a6803d4, review round 1 running (reviewer agent type).
- Tests: contracts-java 40, account-service 99, mock-cis 76, payment-processor 62, all green. 11 guard proofs (docs/evidence/NIS-17/guard-proofs.md).
- Driven on the Services lane stack (docs/evidence/NIS-17/drive.md): clerk confirm, clerk reject, auto-confirm and 409 all moved the customer's timeline; the customer gets 403 on ops.
- Found: GET /api/ops/payment-runs is 500 where payment_ops was never migrated (the processor is a job). Data routed a migrate-at-deploy step to NIS-34 (Deploy). The Mock CIS keeps the 500 rather than an empty list that would also hide a missing grant.
- Size 840 code, under the 850 cut line.

## Review dispositions — round 1 (6846ee2..a6803d4)
- F1 The DLT change dropped the only "why" header: fqcn is Spring's wrapper; EX_CAUSE holds the root cause's class name, no data: FIXED. EX_CAUSE kept, EX_MSG and EX_STACKTRACE still dropped; the test asserts cause-fqcn = Refused (87b716f). Re-driven on the lane stack: cause-fqcn:com.demoutility.cis.requests.Refused, no message or stack header (drive.md, round 1).
- F2 The reset-on-exception-change guard was unproven: FIXED. New test aLookupThatComesBackAndSaysUnknownIsDeadLettered (503, then own not-found → DLT). Proof: flipping the flag to false fails it ("timed out waiting for the dead letter"); deleting the line does not, because spring-kafka 3.3.16 already defaults it to true (guard-proofs.md, round 1) (87b716f).
- F3 A Postgres outage over ~90 s while consuming dead-letters the request: GAP. If we do nothing: a request mid-consume during a long database outage sits at SENT_TO_BILLING until replayed from the DLT. account-service's consumers behave the same; the plan keeps 3-then-DLT for all but the lookup.
- F4 events.md names only 5xx and timeout as retried, and says a 404 dead-letters; the Mock CIS also retries a bare 404, 401, 403 and token failures (counsel's decision, plan v2): GAP, added to NIS-41 (contract wording, gated, in Later) as its next item. If we do nothing: the next lookup consumer reads events.md and dead-letters on a 403.
- F5 The KB/journal say the back-off function receives the wrapper; Spring passes the root cause (FailedRecordTracker → findRootCause): GAP. If we do nothing: a false learning stays in the KB, with harmless belt-and-braces unwrapping in DeadLetters.causedBy. Corrected at the next KB edit.
- F6 The PR body's counts were off (proofs 10 + reject; payment-processor 66 at this base): DROPPED per the reviewer (misleads no action). The PR body is corrected anyway at merge.
- Inner /code-review: 1 → F3; 2 → F4; 5 → F1; 3, 4, 6, 7, 8, 9, 10 DROPPED (reasons in the reviewer's report: contract enum, Spring logs the exhausted record, malformed ids fail the lookup, cosmetic, only once already red, no customer effect with the broker down, no reachable cycle).
- CodeQL: configured, 0 open alerts on refs/pull/32/merge.
- examined: range origin/main...a6803d4 (34 files); every main source file, OpsSecurityTest, RequestConsumerTest and the method lists of the others; SecurityConfig, ProblemAdvice, ServiceTokens, EventGuards, OutboxRelay, the cis V1 schema and seed, the payment_ops V1, account-api ops paths and schemas, events.md, guard-proofs.md, drive.md, the journal and KB; the suites in the worktree (40/3/4/99/76/66); javap on spring-kafka 3.3.16; two scratch-clone runs; /code-review high.
Tests after the fixes: contracts-java 40, account-service 99, mock-cis 77, payment-processor 66, green at 87b716f. Round 2 next (delta a6803d4..cf080cc plus the files the fixes touched).

## Review dispositions — round 2 (a6803d4..cf080cc)
- F1 docs/knowledge-base.md:384 still says excludeHeader(EX_MSG, EX_CAUSE, EX_STACKTRACE); the fix keeps EX_CAUSE. Line 383 should say the explicit reset flag only pins spring-kafka's default: GAP, folded into NIS-58 (same area, Services, high, next) with round 1's F5. If we do nothing: a later author copies the KB line and loses the DLT "why" header.
- F2 The journal has no line for the round-1 reversal (EX_CAUSE kept; the reset flag is already the default): GAP, folded into NIS-58's journal entry. If we do nothing: a journal reader sees counsel's "exclude EX_CAUSE" without the reversal.
- F3 The "refused, dead-lettered after 3 attempts" WARN is logged on each attempt (pre-existing in round 1's range): GAP, folded into NIS-58 (reword as a per-attempt line). If we do nothing: one dead letter reads as three in the log.
- Inner /code-review: 1 → F1; 5 → F2; 4 → F3; 2 and 3 DROPPED (the sibling test guards the 3-attempt rule; the NPE still fails red).
- CodeQL: 0 open alerts on refs/pull/32/merge (analysis on merge commit 76af441, covering cf080cc).
- examined: the full delta; DeadLetters (whole file) and both callers; RequestConsumer 95-110; MockCisTest retry steps; the KB diff; drive.md and guard-proofs.md; the card and the review docs; full suites 40/3/4/99/77/66 via tools/dev/mvn; a mutation run (reset flag → false fails); javap on addExceptionInfoHeaders; /code-review high; CodeQL and checks via gh.
Converged: round 1 had 2 FIX NOW, round 2 none.
Checks: CI completed success and CodeQL completed success at cf080cc.

## Review dispositions — round 3 (rebase: range-diff 6846ee2..cf080cc vs origin/main..70ead12)
- The rebase only moved journal and KB context; every other file's patch is byte-identical (md5 per file); main changed no code since 6846ee2. Suites: contracts-java 40, account-service 99, mock-cis 77, payment-processor 66, db-schema-tests 73, service-security 3, test-support 4, notification-worker 2; all green.
- R3-F1 An empty or malformed requestId gets a bare 404 → retried forever, stalling the consumer: GAP, folded into NIS-58 (refuse a requestId that is not ^SR-[0-9]{5,}$ before the lookup, with a test). If we do nothing: a producer bug that emits a malformed requestId stalls the Mock CIS queue, with a WARN every 60 s, until it is fixed. The only producer is account-service's outbox, with ids it generates.
- R3-F2 GET /api/ops/work-queue gives an undeclared 400 for a non-enum status: GAP, added to NIS-41 (contract wording). If we do nothing: a non-enum status gets an undeclared 400 (the portal sends the generated enum).
- R3-F3 reasonText length counts UTF-16 units: DROPPED (a stricter limit is safe).
- R3-F4 The event's type is not cross-checked against the lookup's details: DROPPED (same account-service row; the account match is enforced).
- Earlier GAPs re-raised by the inner review (round 1 F3, F4; round 2 F1-F3): not re-raised (no new evidence).
- CodeQL: 0 open alerts; analyses on merge commit a4cf04a cover 70ead12. gh pr checks: all pass (CodeQL, analyze ×2, portal, services, stack, tools).
- examined: the range-diff; the per-file patch-equality check; the journal and KB diffs; the main blast radius; the conflict-marker grep; RequestConsumer 55-115, AccountLookup 60-90; the review docs, the card; the full tools/dev/mvn test; /code-review high on the full PR; GitHub GETs.
Converged: round 1 had 2 FIX NOW, rounds 2 and 3 none.

2026-12-06 01:50 ET (Services, nisource-interview-60): the merge after round 3 was refused for conflicts: NIS-40 (#34) landed on main, changing test-support ServiceDatabase plus the journal. Rebased to 0fa5c41: journal append conflict, both sides kept; no conflict in code. All suites green on the new base: contracts-java 40, account-service 99, mock-cis 77, payment-processor 66, db-schema-tests 73. A new head needs a review round, and round 4 is a gated step: waiting on John's word. Deferred so far, in one line: Postgres-outage DLT (GAP), events.md lookup wording (NIS-41), KB/journal/log wording plus malformed-requestId stall (NIS-58), undeclared 400 (NIS-41).

2026-12-06 10:06 ET John's word on round 4: "yes" to "Allow a fourth review round, limited to the rebase delta, so I can merge NIS-17?"

## Review dispositions — round 4 (rebase onto NIS-40: range-diff bc09cc0..70ead12 vs f14e8f4..0fa5c41)
- No findings in range: this PR's 34 patches are byte-identical (md5), and the tree delta is exactly NIS-40's a7906d7. MockCisTest and PaymentRunsTest call ensurePrepared() with no extras, so NIS-40's new check cannot fire. Full reactor green: 40/3/4/99/77/2/66/73.
- Inner /code-review's six nits are all on NIS-40's merged code (ServiceDatabase, SchemaFixture): ROUTED to Data (NIS-40's owner); for NIS-17, DROPPED. The only one touching mock-cis: one Docker hiccup during prepare now fails every class in the JVM; a rerun clears it.
- CodeQL: 0 open alerts on merge commit 5153b1c. Checks all pass.
2026-12-06 10:14 ET: the merge at 0fa5c41 was refused for conflicts again. NIS-59 (#33, Platform) landed: it puts mock-cis in the data profile and edits the compose comment, the journal and the KB. Rebased to da147db (journal append conflict, both sides kept). The merged mock-cis block has NIS-59's profiles plus NIS-17's env. compose config -q passes for the data and all profiles; mock-cis 77 green. Round 5 needs John's word.

2026-12-06 10:55 ET John's word: "yes" to "Allow round 5 now, plus any further rounds that only rebase (no change to this PR's own lines), so I can merge the moment one comes back clean?"

## Review dispositions — round 5 (rebase onto NIS-59: range-diff f14e8f4..0fa5c41 vs 99ef969..da147db)
- The PR's 34 patches are byte-identical. compose config -q passes for data, all, services and platform; the full reactor (364 tests) is green; CI and CodeQL green (0 alerts).
- R5-F1 After the rebase, mock-cis runs in the data profile, where account-service (its lookup target) does not run: GAP, folded into NIS-58 (a comment line in compose, or add account-service to data if Data drives the move flow). If we do nothing: a hand-produced requested event on the data stack stalls the Mock CIS consumer, with a WARN every 60 s, until the stack comes down.
- R5-F2 NIS-59's data-profile memory figure predates mock-cis's Kafka clients: ROUTED to Platform (their KB line). If we do nothing: the figure understates mock-cis by tens of MiB.
- Inner 2 (KB EX_CAUSE): round 2 F1, already on NIS-58. Inner 4 (duplicate guard-proof bullet, blank lines): DROPPED, no new evidence.
2026-12-06 11:04 ET: the merge at da147db was refused for conflicts again (NIS-49 #35: portal plus journal and KB). Rebased; then commit 71bdfa1 moves the NIS-17 journal entry to its start-time position (00:09, above 00:11) and the KB section beside NIS-14's, so later appends by other lanes no longer conflict with this PR. Content is unchanged. Round 6 running under John's rebase-only allowance (the placement moves the PR's doc lines without changing them; said to John).

## Review dispositions — round 6 (rebase onto NIS-49 + doc placement: range-diff 99ef969..da147db vs 4f2a36e..71bdfa1)
- Code and test diff byte-identical to round 5; the moved journal entry and KB section are byte-identical. Suites 40/3/4/99/77/66 green; CI and CodeQL green (0 alerts). Inner 1-2 (EX_CAUSE text): already on NIS-58. Inner 3 (journal placement vs "newest at the bottom"): DROPPED (every entry is stamped, and the file is already out of order). Inner 4 (duplicate guard-proof bullet): DROPPED.

## Closing note (2026-12-06 11:10 ET, Services, nisource-interview-60) — merged PR #32 (squash 5474b51)
Shipped:
- The Mock CIS consumes service-request.requested.v1 (group mock-cis), fetches the details from account-service /internal with the mock-cis client's token, and keeps one cis.work_item per request (processed_event plus a request-id conflict).
- Clerk confirm and reject and auto-confirm each decide once (a conditional UPDATE from PENDING) and write exactly one result event to cis.outbox in the same transaction. The shared OutboxRelay publishes it. Event fields come from the stored row; the order number is derived (CIS-8 + digits); the clerk's text never reaches the event.
- Ops settings GET/PUT; payment-runs and quarantine reads over payment_ops (a non-uuid run → 404).
- Class 4: logServerErrorDetail off; cause-free lookup exceptions; DLT records keep only class names (EX_MSG and EX_STACKTRACE dropped, the cause class kept as the why), for every consumer.
- Lookup failures: account-service's own not-found → DLT after 3 attempts; any other 404, 401, 403, 5xx, timeout or token failure → retried 1/10/60 s forever.
- Compose: mock-cis Kafka and lookup env (Platform agreed).
- OneHomeTest pairs each reject code with its own text.
AC #5 note: the lookup retries more than events.md's wording names (counsel's decision); the wording is on NIS-41.
Split off: NIS-57 (dead-letter summary; John "1. yes"). Carded: NIS-58 (driver detail off in the other services, high; plus the review GAPs folded in: KB/journal text, refused-log wording, malformed-requestId check, data-profile comment).
Evidence: docs/evidence/NIS-17/{drive.md, guard-proofs.md, counsel/}. Twelve guards proven by breaking each.
Size: planned L (500-700, cut line 850) -> actual 847 code / 147 comment / 895 test (card-size at the last pre-merge head; prose and evidence not banded).
Review: 6 rounds. Round 1 had 2 FIX NOW (keep the DLT cause class; prove reset-on-exception-change), both fixed and re-driven. Rounds 2-6 were clean; rounds 3-6 were rebases forced by other lanes' journal appends (John: round 4 "yes", rebase-only rounds "yes"). The last rebase moved this PR's journal and KB sections off the end of file to stop the conflicts.
Checks: CI and CodeQL green at 71bdfa1; 0 open alerts.
Follow-ups for others: Platform's NIS-62 adds kafka-init to mock-cis's depends_on (they do it if #32 lands first, which it did). Data's NIS-34 runs the payment_ops migration at deploy. Deploy's NIS-25 has the env names and minReplicas: 1.
<!-- SECTION:NOTES:END -->
