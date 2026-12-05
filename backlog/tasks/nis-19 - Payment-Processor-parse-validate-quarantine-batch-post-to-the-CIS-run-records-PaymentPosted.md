---
id: NIS-19
title: >-
  Payment Processor: parse, validate, quarantine, batch-post to the CIS, run
  records, PaymentPosted
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
updated_date: '2026-12-05 20:20'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
  - NIS-7
priority: medium
ordinal: 3000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-20, NIS-29.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Architecture §3.2. `processFile(path)` streams the CSV, validates each row against the ratified contract, posts valid rows to `/internal/payments:batch` in chunks, quarantines invalid and duplicate rows, records the run, publishes one `payment.posted.v1` per posted row through an outbox, and archives the file. Runs as a job (one file argument) or a watcher (local).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The 1,845-row sample yields 1,842 posted and 3 quarantined with the right reason codes
- [ ] #2 Re-dropping the same file is reported as a duplicate run and posts nothing (test)
- [ ] #3 A crash mid-file, then a rerun, posts every row exactly once (test)
- [ ] #4 rows_posted + rows_quarantined = rows_total for every finished run (constraint and test)
- [ ] #5 A bad header rejects the whole file and posts nothing
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-58): added NIS-4 as a dependency. NIS-19 calls POST /internal/payments:batch, which NIS-4's internal spec (contracts/cis-internal.openapi.yaml) ratifies with per-row outcomes POSTED | DUPLICATE | ACCOUNT_NOT_FOUND; a DUPLICATE carries the original runId and postedOn so the processor can recognise its own retries. Counsel finding (class 3), John agreed 2026-12-05.

2026-12-05 (Services, from NIS-4 review F1, class 3): the batch contract now says the processor removes repeats within the WHOLE file (across 500-row chunks) before batching, quarantining each later repeat as DUPLICATE_PAYMENT_ID. A DUPLICATE whose original.runId equals this run is then a lost-response resend and counts as POSTED; any other DUPLICATE is quarantined. The same id twice in one request is 422. original.runId is null for seeded history. See contracts/cis-internal.openapi.yaml postPaymentsBatch.

2026-12-05 (Services, from NIS-4 review round 2, class 3; for Data to adopt as ACs): (1) In-file dedupe compares only against the first occurrence actually SENT to the CIS. If the first occurrence was quarantined (BAD_AMOUNT and so on), a later valid repeat is sent, not quarantined as a duplicate, and an in-file repeat's detail never says 'already posted'. (2) On any 422 from the batch API, every row of that chunk gets an outcome (quarantined with a named reason, or the run ends REJECTED), so rows_posted + rows_quarantined = rows_total still holds.

2026-12-05 (Services, from NIS-5 counsel; John agreed): payment.posted.v1 ids come from contracts-java EventIds (UUID v5 of type + paymentId). On an existing outbox id use ON CONFLICT (id) DO NOTHING, never a fresh id. The topic list comes from contracts/events/topics.json; key = account id. postedAt fallback for a same-run resend: John said no to the NIS-4 change, so use original.postedOn at the run's start time.

2026-12-05 (Data, from Services after NIS-5 merged as a353805): use services/contracts-java for the payment event: PaymentPosted + CloudEvent; the event id from EventIds.paymentPosted(paymentId); the outbox insert ON CONFLICT (id) DO NOTHING; Topics.PAYMENTS keyed by account id; amount a positive decimal string with scale 2. services/pom.xml and services/Dockerfile are shared files: add our own module and COPY lines.

2026-12-05 (Data, from Services' NIS-16 review, relayed by nisource-interview-9d): (1) the batch echoes runId as sent, but original.runId comes back as Postgres's lowercase uuid. Compare run ids as UUIDs, or send them lowercase; otherwise own resends are quarantined as DUPLICATE. (2) Whole-batch 422 (was 500): an amount over 10 integer digits, a fileName with control characters or over 255 characters, a paidOn outside 1900..9999. NIS-7's contract now catches amount and paidOn in stage 1 (amounts sent as two-place strings); the base file name must also stay within 255 characters.
<!-- SECTION:NOTES:END -->
