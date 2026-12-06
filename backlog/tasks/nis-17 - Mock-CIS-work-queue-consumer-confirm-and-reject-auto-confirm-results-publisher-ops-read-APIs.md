---
id: NIS-17
title: >-
  Mock CIS: work-queue consumer, confirm and reject, auto-confirm, results
  publisher, ops read APIs
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-06 05:15'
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

ADR-007. Consume `service-request.requested.v1` into `cis.work_item` (idempotent). Ops endpoints to list, confirm and reject (role ops-admin); each decision publishes the result through an outbox. Auto-confirm scheduler with the configured delay. Ops settings, payment-runs and quarantine read endpoints (reading payment_ops), dead-letter summary.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A non-ops-admin token gets 403 on every ops endpoint (test, guard proven by deletion)
- [ ] #2 Confirm or reject publishes exactly one result event, even on retry
- [ ] #3 Auto-confirm confirms after the delay when on, and never when off
- [ ] #4 Duplicate requested-event delivery creates one work item
- [ ] #5 On consuming service-request.requested.v1, fetches the details from GET /internal/service-requests/{id} (ACCOUNT_SERVICE_INTERNAL_URL, internal ingress, never APIM); 5xx or timeout retried with backoff 1s/10s/60s outside the 3 poison attempts; 404 or an accountId mismatch → service-requests.dlt; never logs the response (NIS-5)
- [ ] #6 Rejected events carry the canned reasonText for each reasonCode from contracts-java (John, 2026-12-05: no clerk free text in events); every consumer uses EventGuards.requireAccountMatch (NIS-5)
- [ ] #7 Decide once: confirm/reject/auto-confirm is a conditional update from PENDING; the loser of a race publishes nothing. A lookup that keeps failing (5xx) keeps retrying at 60 s and is never dead-lettered (NIS-5 review)
- [ ] #8 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5)
- [ ] #9 The reject path stores the clerk's reasonText in cis.work_item for ops only and NEVER passes it into service-request.rejected.v1: build the event with ServiceRequestRejected.of(code) (NIS-5 review R2-F3)
- [ ] #10 A non-uuid runId in /api/ops/payment-runs/{runId}/quarantine is 404, never 500 (moved from NIS-16 AC #8: the only run-id path is NIS-17's)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v1 (Services, nisource-interview-60, 2026-12-06)

**Still wanted?** Yes. If we do nothing, the demo's spine stops at SENT_TO_BILLING: nothing confirms or rejects a request. NIS-23 (the Playwright move flow) and the ops console (NIS-12/13, built on mocks) wait on it.

**Scope.** The Mock CIS consumes `service-request.requested.v1`, fetches the details from account-service `/internal`, and keeps one `cis.work_item` per request. The ops routes under `/api/ops/**` (ops-admin, already gated by NIS-16): list the queue; confirm; reject; GET/PUT settings; payment runs; quarantined rows. Each decision publishes exactly one result through `cis.outbox`. An auto-confirm scheduler runs on the stored settings. Done means ACs #1-#10 hold, tested and driven on the lane stack: submit on account-service → work item → confirm and reject over the API → account-service shows CONFIRMED or REJECTED.

**Goal.** Demo spine (PRD move flow, ADR-007): the customer's timeline waits, then advances, from an ops action or auto-confirm.

**Approach** (all in `services/mock-cis` unless named):
1. **Consumer** `cis/requests/RequestConsumer`: listener id and processed_event name `mock-cis.service-requests`, `idIsGroup = false`, group `mock-cis`. Flow:
   - read the event (TolerantReader) and run `EventGuards.requireAccountMatch`;
   - skip if `processed_event` already has it (cheap pre-check);
   - call the lookup (outside any transaction);
   - require the returned accountId to equal the event's;
   - in ONE transaction: insert `processed_event` ON CONFLICT DO NOTHING; if fresh, insert `work_item` ON CONFLICT (request_id) DO NOTHING, with payload = the lookup's `details` verbatim, submitted_at from the event, status PENDING.

   AC #4 has two guards: the event id, and the request id.
2. **Lookup** `cis/requests/AccountLookup`: a RestClient on `ACCOUNT_SERVICE_INTERNAL_URL` with `ServiceTokens.clientCredentials` (the mock-cis client, audience account-internal), connect and read timeouts from env. Outcomes:
   - 200 → details;
   - 404 → `Refused` (poison, DLT after 3 attempts);
   - 5xx, timeout, connection refused, 401 or 403 → `LookupUnavailable` (transient). 401 and 403 count as transient because ServiceTokens drops the cached token on them; a misconfigured role must not eat requests into the DLT, and it shows in the logs.

   Never logged: the response, its body, the URL with ids beyond the request id.
3. **Error handler** in `services/messaging` `DeadLetters`: an overload `errorHandler(template, Class<? extends Exception> transientType)`. It uses `setBackOffFunction`: the transient type gets 1 s, 10 s, 60 s, then 60 s forever, and is never recovered to the DLT; everything else keeps the existing 3 attempts then `<topic>.dlt`. The existing one-arg method is unchanged, so account-service and payment-processor don't move. While retrying, the partition waits, so per-account order holds ("a slow CIS slows confirmations, never the portal"). `max.poll.interval` (5 min) is above the 60 s sleep.
4. **Decide once** `cis/workqueue/WorkQueue`:
   - confirm, reject and auto are each a conditional update from PENDING, `UPDATE … WHERE request_id = ? AND status = 'PENDING' RETURNING …`, and the outbox row is inserted in the SAME transaction. 0 rows → 409 if the item exists, else 404. The loser of a race publishes nothing (AC #7).
   - Event ids come from `EventIds.requestConfirmed/Rejected`, inserted ON CONFLICT (id) DO NOTHING, so a retry cannot publish twice (AC #2).
   - notifyEmail comes from `payload->>'notifyEmail'`.
   - `cisOrderNumber` comes from a new sequence (V2 migration `cis_order_number_seq` START 780000, above the seed's CIS-771093). database.md is updated in this PR.
   - Reject builds `ServiceRequestRejected.of(code)`: the clerk's `reasonText` is stored in `work_item.reason_text` for the ops view only and never reaches the event (AC #6, #9).
5. **Results publisher:** the shared `OutboxRelay` (no hook), an `OutboxDrain` @Scheduled on `OUTBOX_POLL_MS`, `QuietProducerListener` as a bean. The shape is copied from account-service's MessagingConfig; nothing domain-specific is copied.
6. **Auto-confirm** `cis/workqueue/AutoConfirm`: @Scheduled every `AUTO_CONFIRM_POLL_MS` (default 1 s). It reads `ops_setting` each tick; when on, it confirms (decided_by AUTO) the PENDING items with `received_at <= now - delay`, through the same conditional update, oldest first, `FOR UPDATE SKIP LOCKED`, at most 50 per tick. Off → nothing (AC #3).
7. **Ops API** `cis/ops/OpsController`:
   - GET `/api/ops/work-queue`: status default PENDING, limit 1-50 default 20, oldest first;
   - POST `…/{requestId}/confirm` and `/reject`;
   - GET and PUT `/api/ops/settings`: 0-600 s, both keys upserted in one transaction;
   - GET `/api/ops/payment-runs`: `payment_ops.payment_run`, newest first;
   - GET `/api/ops/payment-runs/{runId}/quarantine`: a non-uuid or unknown run → 404 (AC #10), by row number.

   Bodies follow the contract; 422 for a bad body uses the existing ProblemAdvice/FieldError, and never echoes values.
8. **Config, same image:** `KAFKA_BOOTSTRAP_SERVERS`, `ACCOUNT_SERVICE_INTERNAL_URL`, `ACCOUNT_INTERNAL_TOKEN_URI`, `ACCOUNT_INTERNAL_CLIENT_ID`, `ACCOUNT_INTERNAL_CLIENT_SECRET`, `ACCOUNT_INTERNAL_SCOPE` (blank locally; Entra's `.default` in Azure), timeouts, poll intervals. `docker-compose.yml`'s mock-cis block gets these env lines plus `depends_on kafka`: that path is Platform's, so I'll ask Platform on the card (as NIS-14 did).
9. **OneHomeTest** (contracts-java): assert all four RejectReasonCode→customerText pairings (UI's ask).

**Options considered.**
- (a) **Recommended: split the dead-letter summary off** (`/api/ops/dead-letters/summary`) into a new Services card after NIS-18 (Notification Worker). Its headline number, DEAD-LETTERED EMAILS (NIS-13's tile), can't exist before the Worker sends email. Counting it needs a Service Bus SDK in mock-cis and a peek-only Listen rule from Deploy on the dev namespace. The events half (Kafka admin `offsetsForTimes` over the three `.dlt` topics) is small but can't ship alone, because the contract returns both. Against it: until then the tile shows its error state on the live stack (NIS-13 has a QueryPanel for that). **Needs John's word: it narrows the card's description.**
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
- Adds: a second outbox drain scheduler class, about 10 lines. It's a copy of account-service's OutboxDrain shape; lifting a 10-line @Scheduled wrapper into messaging would couple that module to Spring scheduling. If we do nothing: two 10-line twins.
- Adds: hand-written 422 checks for RejectDecision and OpsSettings, mirroring the yaml. ContractOracle tests validate the bodies against the yaml.
- Removes nothing.

**NOT DOING.**
- The dead-letter summary (option a). If we do nothing: the ops console's dead-letter tile errors on the live stack until the follow-up card.
- SR-10311's seeded payload carries extra keys (requestId, accountId, submittedAt) beyond ServiceRequestDetails; the response passes them through. If we do nothing: one seeded item's `details` has 3 extra fields, which the tolerant portal ignores. That's Data's seed (NIS-37), told on the card.
- No paging cursor (the contract has none).
- NIS-50 (reasonText contract wording) stays gated in Later.

**The way out.** A confirm or reject on a decided item gets 409 "Already handled": the clerk refreshes the queue. A lookup that keeps failing leaves the request SENT_TO_BILLING and retries every 60 s; the way out is fixing account-service, after which it proceeds on its own.

**Other handlers on the same event:** none (no input handling).

**Conflicts with principles:** none found. "Azure hands-on is goal one": the lookup token is ServiceTokens, the same Azure switch (NIS-26).

**For the implementer.**
- Class 2: every /api/ops route under the NIS-16 gate. AC #1 is tested per route, with the guard proven by deleting the matcher.
- Class 4: never log the lookup response, the work_item payload, the clerk's reasonText, or the reject body; exceptions carry ids only. Extend LogSafetyTest.
- At-least-once: processed_event and work_item commit together; the outbox row commits with the decision.
- Same image: no localhost or fixed URL in code.
- Test with `-pl services/mock-cis -am`. Use Testcontainers Postgres and Kafka; the lookup is stubbed by a JDK HttpServer serving 200/404/500/slow.

**Size band: L** (estimated 500-700 code lines). **Risk flag: flagged** (authz on ops, decide-once, the outbox, writes customer data). **Re-plan trigger:** 1,000 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): AC #10 moved here from NIS-16 (its plan; the run-id path is an ops endpoint). From NIS-16's counsel: Mock CIS /api/** is already gated in NIS-16 as aud account-api AND role ops-admin (fail closed); NIS-17 adds the routes under it. Reuse services/service-security and services/test-support (NIS-16). The lookup is proven by test only until NIS-14 merges (outgoing holder's caution).

2026-12-05 16:28 ET, seam note from NIS-33 (dev Service Bus namespace; Platform, nisource-interview-6a). For /ops/dead-letters/summary emails.count: the email-outbound queue has queue-scoped SAS rules send and listen (the Notification Worker's), and its guard forbids Manage rights and the namespace root key. Reading the count through the admin API needs Manage, so count by PEEKING the $DeadLetterQueue sub-queue (peek-only, never receive) with your OWN Listen rule. Adding it is one entry in infra/dev-servicebus.bicep's queueRules (and the same in NIS-25): ask Platform. Never borrow the Worker's listen string: it can consume live email commands, which carry email addresses.

2026-12-05 21:32 ET (Services, nisource-interview-4c), from NIS-14's counsel: (1) depends on NIS-14 (the /internal lookup; the dependency is added); (2) de-duplicate service-request.requested.v1 on its event id, because the relay can re-send it, and a second pass could produce a conflicting decision (NIS-14 also guards: a decided request stays decided); (3) reuse services/messaging (dead-letter handler with Topics.deadLetter, quiet producer listener, tolerant reader, outbox relay) from NIS-14, never a copy.

2026-12-05 22:06 ET (Services, nisource-interview-4c): correction to the 16:28 seam note from NIS-33. infra/ now belongs to the Deploy lane (NIS-51), so the DLQ peek-only Listen rule in infra/dev-servicebus.bicep's queueRules (and NIS-25) is asked of DEPLOY, not Platform.

2026-12-06 00:15 ET (Services, nisource-interview-60): Platform (nisource-interview-03) agreed in writing: Services may add to docker-compose.yml's mock-cis block, in NIS-17's PR, KAFKA_BOOTSTRAP_SERVERS, ACCOUNT_SERVICE_INTERNAL_URL, ACCOUNT_INTERNAL_TOKEN_URI, ACCOUNT_INTERNAL_CLIENT_ID, ACCOUNT_INTERNAL_CLIENT_SECRET, plus kafka (service_healthy) added to the existing depends_on map, keeping postgres. Names kept as planned. Counsel convened on plan v1 (Investigator first; seats: core four + Operator (schedulers) + Security (tokens, roles, customer data)).
<!-- SECTION:NOTES:END -->
