---
id: NIS-58
title: >-
  Postgres driver: logServerErrorDetail off in account-service and
  payment-processor (class 4, from NIS-17 counsel)
status: In Progress
assignee:
  - '@services'
created_date: '2026-12-06 05:28'
updated_date: '2026-12-06 16:34'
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
- [ ] #1 account-service and payment-processor datasources set logServerErrorDetail=false
- [ ] #2 A test forces a constraint failure with a marker value and asserts the marker is in no log line; deleting the property makes it fail
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 (Services, nisource-interview-60), folded in from NIS-17's review (GAPs, same area). Do them in this card:
(1) docs/knowledge-base.md, NIS-17 section: the DLT bullet should say EX_MSG and EX_STACKTRACE are dropped while EX_CAUSE (the root cause's class name, no data) is KEPT as the "why". The reset bullet should say spring-kafka 3.3.16 already defaults resetStateOnExceptionChange to true and DeadLetters' explicit line pins it. The back-off function receives the ROOT cause (FailedRecordTracker → findRootCause), not the wrapper.
(2) docs/journal.md: one line on the reversal of counsel's "exclude EX_CAUSE".
(3) services/mock-cis RequestConsumer.refused(): it logs "dead-lettered after 3 attempts" on every attempt; reword as a per-attempt line.

(4) From NIS-17 review round 3 (R3-F1): RequestConsumer should refuse a requestId that is not ^SR-[0-9]{5,}$ BEFORE the lookup (Refused → DLT), with a test. An empty id otherwise gets a bare 404, which retries forever and stalls the consumer.

(5) From NIS-17 review round 5 (R5-F1): mock-cis now runs in the data compose profile (NIS-59), where account-service (its lookup target) does not. Add a comment line saying the work-queue lookup has no target on the data stack, or agree with Data to add account-service to that profile.

(6) From Data after NIS-37 merged (82cc5aa): mock-cis PaymentRunsTest.paymentOps() applies only payment_ops V1__ and inserts quarantined_row.reason_text. Since NIS-37's V2 that column is gone and started_at is NOT NULL, so the test passes against a schema that no longer exists. Apply every payment-processor migration file in version order, and drop reason_text from the inserts.
<!-- SECTION:NOTES:END -->
