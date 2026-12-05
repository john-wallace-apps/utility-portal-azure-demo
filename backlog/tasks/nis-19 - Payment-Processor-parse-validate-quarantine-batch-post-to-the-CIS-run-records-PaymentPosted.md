---
id: NIS-19
title: >-
  Payment Processor: parse, validate, quarantine, batch-post to the CIS, run
  records, PaymentPosted
status: Data
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
labels:
  - sat
dependencies:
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
