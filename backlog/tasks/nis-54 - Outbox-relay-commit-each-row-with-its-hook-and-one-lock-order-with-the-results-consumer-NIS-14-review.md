---
id: NIS-54
title: >-
  Outbox relay: commit each row with its hook, and one lock order with the
  results consumer (NIS-14 review)
status: Services
assignee:
  - services
created_date: '2026-12-06 04:13'
updated_date: '2026-12-06 04:14'
labels: []
dependencies:
  - NIS-14
priority: medium
ordinal: 33000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: flagged (outbox: events lost or applied twice). Counsel: no (S, unless the plan grows).

From the NIS-14 review, round 1, findings 1 and 2 (DEFER).
1. services/messaging OutboxRelay runs the Published hook inside the batch transaction (up to 100 rows). A hook that keeps throwing for one row rolls back published_at for every row already acked in that batch. Those rows are re-sent to Kafka every OUTBOX_POLL_MS without end, and every later request stays CHECKED. Fix: commit each row's published_at and its hook in their own transaction, or quarantine the failing row (log its id) so it cannot loop the batch. Keep drain()'s no-throw contract and Drained.pending: payment-processor's PaymentPass reads them (Data's ask).
2. ServiceRequestStore.sentToBilling inserts the step and then updates service_request; decide() takes the two locks in the opposite order. A concurrent confirmation can deadlock, and Postgres aborts one side (no loss: retried or deduped). Fix: do the conditional UPDATE first in sentToBilling (about 2 lines).
If we do nothing: one repeatedly failing hook floods the Mock CIS with duplicates and stops the flow, unalerted. A rare deadlock costs a 1 s stall and a duplicate event.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A hook that throws for one row leaves the other rows published once, and the failing row pending (test, proven by deletion)
- [ ] #2 sentToBilling and decide take their locks in the same order
- [ ] #3 payment-processor's full suite stays green; drain() still never throws
<!-- AC:END -->
