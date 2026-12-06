---
id: NIS-58
title: >-
  Postgres driver: logServerErrorDetail off in account-service and
  payment-processor (class 4, from NIS-17 counsel)
status: Done
assignee:
  - '@services'
created_date: '2026-12-06 05:28'
updated_date: '2026-12-06 16:57'
labels:
  - mon
dependencies: []
priority: high
ordinal: 37000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services (account-service); payment-processor is the Data lane's module, so its line needs Data's word on this card. Never-exempt class 4, from NIS-17's counsel (Risk F1), carded at high on John's word, 2026-12-06 ("2. yes").

The Postgres JDBC driver (42.7.x, logServerErrorDetail on by default) puts the server's Detail, e.g. "Failing row contains (...)", in the SQLException message. On a constraint failure that row can hold customer data (account.service_request.payload holds addresses and a phone number), and the message reaches logs and the dead-letter topic's headers. NIS-17 sets spring.datasource.hikari.data-source-properties.logServerErrorDetail=false for the Mock CIS and drops the exception headers from DLT records in services/messaging DeadLetters (every consumer). This card does the datasource property for account-service and payment-processor, each proven with a marker in a log-safety test, deleting the line to watch it fail.
If we do nothing: a constraint failure in account-service or payment-processor can quote a customer's row into a log.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 account-service and payment-processor datasources set logServerErrorDetail=false
- [x] #2 A test forces a constraint failure with a marker value and asserts the marker is in no log line; deleting the property makes it fail
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (Services, nisource-interview-60, 2026-12-06), S, flagged (class 4)

**Still wanted?** Yes. If we do nothing: a constraint failure in account-service or payment-processor can quote a customer's row into a log. The six folded-in items close NIS-17's review gaps (see notes 1-6).

**Scope.**
1. `logServerErrorDetail: false` on the account-service and payment-processor datasources (AC #1).
2. One test per service through the APP's own DataSource: a test-only CHECK on the service's outbox, a marker row, the SQLException names the constraint and never the marker; proven by deleting the property (AC #2).
3. NIS-17 follow-ups:
   - (1) the KB's NIS-17 bullets: EX_CAUSE kept as the why; the reset flag is spring-kafka's default, pinned; the back-off function gets the root cause;
   - (2) a journal line on the reversal;
   - (3) RequestConsumer.refused() worded per attempt;
   - (4) refuse a requestId not matching `^SR-[0-9]{5,}$` before the lookup (Refused → DLT), with a test;
   - (5) a compose comment: on the data profile mock-cis's lookup has no target;
   - (6) PaymentRunsTest applies every payment-processor migration in version order and stops inserting reason_text.

**Approach.** yml lines in each service; the account-service test goes in its existing LogSafetyTest (AccountServiceTest context); payment-processor's in PaymentProcessorApplicationTest (the booted app context). Mock-cis edits are in RequestConsumer and its test, and PaymentRunsTest. One comment line in docker-compose.yml's mock-cis block (Platform's path: an NIS-17 follow-up on the block they agreed; told on the card).

**Reversibility.** Config and tests only; nothing persisted.
**What already knows this.** The driver property is set in mock-cis (NIS-17); this makes three services consistent. The request-id pattern is the contract's (account-api.openapi.yaml `^SR-[0-9]{5,}$`), one regex constant in RequestConsumer.
**Forest:** same area as NIS-17 (no signals then). Grade CLEAN.
**Debt.** Removes: three stale doc statements and one misleading log line. Adds: the request-id regex is a second copy of the contract's pattern. If we do nothing it's a two-place change if the pattern ever changes; a contract test isn't worth it for one regex. Recorded.
**NOT DOING.** notification-worker has no datasource (nothing to set).
**The way out:** n/a.
**For the implementer.** Class 4: the marker never in a log or an exception message. Never log request bodies. Payment-processor is Data's module: Data's word on the card before merge.
**Size band: S** (about 30 code lines). **Re-plan trigger:** 200 code lines or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 (Services, nisource-interview-60), folded in from NIS-17's review (GAPs, same area). Do them in this card:
(1) docs/knowledge-base.md, NIS-17 section: the DLT bullet should say EX_MSG and EX_STACKTRACE are dropped while EX_CAUSE (the root cause's class name, no data) is KEPT as the "why". The reset bullet should say spring-kafka 3.3.16 already defaults resetStateOnExceptionChange to true and DeadLetters' explicit line pins it. The back-off function receives the ROOT cause (FailedRecordTracker → findRootCause), not the wrapper.
(2) docs/journal.md: one line on the reversal of counsel's "exclude EX_CAUSE".
(3) services/mock-cis RequestConsumer.refused(): it logs "dead-lettered after 3 attempts" on every attempt; reword as a per-attempt line.

(4) From NIS-17 review round 3 (R3-F1): RequestConsumer should refuse a requestId that is not ^SR-[0-9]{5,}$ BEFORE the lookup (Refused → DLT), with a test. An empty id otherwise gets a bare 404, which retries forever and stalls the consumer.

(5) From NIS-17 review round 5 (R5-F1): mock-cis now runs in the data compose profile (NIS-59), where account-service (its lookup target) does not. Add a comment line saying the work-queue lookup has no target on the data stack, or agree with Data to add account-service to that profile.

(6) From Data after NIS-37 merged (82cc5aa): mock-cis PaymentRunsTest.paymentOps() applies only payment_ops V1__ and inserts quarantined_row.reason_text. Since NIS-37's V2 that column is gone and started_at is NOT NULL, so the test passes against a schema that no longer exists. Apply every payment-processor migration file in version order, and drop reason_text from the inserts.

2026-12-06 11:35 ET (Services, nisource-interview-60): taken on John's "yes" (follow-on to NIS-17). Plan written; S, so no counsel (counsel.md: M+, seams, contracts, rules). Asked Data (nisource-interview-10) for its word on the payment-processor yml line and test.

2026-12-06 11:49 ET (Services, nisource-interview-60):
- Data (nisource-interview-10) agreed in writing to both payment-processor changes: (a) logServerErrorDetail: false in application.yml; (b) the PaymentProcessorApplicationTest method with the test-only test_refuse_marker CHECK on payment_ops.outbox, proven by deleting (a). Their check: the job never reads a Postgres error's detail. Their ask (drop the CHECK in a finally) is done.
- Small addition to the plan: the "compose creates none" topic comments in account-service's and mock-cis's application.yml are reworded now that NIS-62 (#37) creates the topics (Platform's ask).
- PR #38 open at e7f5961, review round 1 running. Tests 40/3/4/100/78/67 green. 3 guard proofs (docs/evidence/NIS-58/guard-proofs.md). Driven (drive.md). Size S, 12 code.
- Told Platform on NIS-22 (OTel): agreed to its Dockerfile and OutboxRelay edits, with two notes (scope per send; read only the traceparent, never log the payload). Promised: reword Trace.java's NIS-22 comment when next in that file.

## Review dispositions — round 1 (origin/main...e7f5961)
- F1 RequestConsumer's pattern comment cites account-api.openapi.yaml; the regex lives in contracts/events/envelope.schema.json (and account's V1 CHECK): GAP. If we do nothing: someone widening the id format checks the wrong file and misses this third copy, and mock-cis dead-letters new ids. Fix at the next RequestConsumer edit (one word).
- F2 PaymentRunsTest's migration filter skips non-integer Flyway versions (V2_1__): GAP. If we do nothing: a dotted-version migration would be left out of the test schema silently (the repo uses whole numbers only).
- F3 The empty-id no-lookup check relies on the trailing "/" URL: GAP. If we do nothing: the empty-id branch is under-tested if the client drops the slash; the SR-12 case and the guard proof still cover the regex.
- F4 DeadLetters.causedBy's Javadoc still says the exception arrives wrapped (outside the range; the KB is now correct): GAP, fix at the next services/messaging edit (one line; NIS-22 is about to touch OutboxRelay, not this file). If we do nothing: the comment and the KB disagree about harmless belt-and-braces code.
- F5 PaymentRunsTest Javadoc still says "V1 migration": DROPPED (misleads only a fixture writer; a dropped column fails loudly).
- F6 AC #2 is met as plan item 2 worded it: the tests assert the SQLException messages (what any log line or stack trace carries) carry no marker: DROPPED, noted.
- The reviewer's first account-service run had one ConsumersTest failure (empty DLT poll after "coordinator is not available"); it reran 11/11 green, and that test is untouched since NIS-14: a broker flake.
- CodeQL: 0 open alerts on refs/pull/38/merge; all checks pass.
- examined: every file in the diff; RequestConsumer, AccountLookup, AccountServiceTest, PaymentProcessorApplicationTest setup, both application.yml, the payment-processor db folders, ConsumersTest 195-216, account-api.openapi.yaml 340-355, envelope.schema.json:23, ServiceRequests:110, PaymentBatchService:123; the card and review docs; javap on pgjdbc 42.7.11 (PSQLException, BatchResultHandler: the flag also covers batch messages and leaves getConstraint() intact); three Maven runs; gh pr view/checks, CodeQL; /code-review high.

## Closing note (2026-12-06 11:57 ET, Services, nisource-interview-60) — merged PR #38 (squash df764b8)
Shipped:
- logServerErrorDetail: false on account-service and payment-processor (mock-cis already had it): all three datasources now keep a refused row out of SQLException messages. Proven through each app's own datasource with a test-only CHECK and a marker; Data agreed to the payment-processor lines.
- NIS-17 follow-ups closed:
  - the KB corrected (EX_CAUSE kept as the why; the reset flag is spring-kafka's default, pinned; the back-off gets the root cause), and a journal line;
  - the refused log line reads per attempt;
  - a requestId outside ^SR-[0-9]{5,}$ is refused before the lookup;
  - a compose comment on the data profile's missing lookup target;
  - PaymentRunsTest builds the processor's real schema (every migration);
  - the topic comments updated after NIS-62.
- Driven on the lane stack (docs/evidence/NIS-58/drive.md). 3 guard proofs (guard-proofs.md).
Size: planned S -> actual 12 code / 18 comment / 87 test.
Review: 1 round, clean (4 GAPs, 2 DROPs). Checks: CI and CodeQL green at e7f5961.
<!-- SECTION:NOTES:END -->
