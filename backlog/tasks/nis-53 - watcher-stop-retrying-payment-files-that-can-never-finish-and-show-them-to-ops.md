---
id: NIS-53
title: >-
  watcher: stop retrying payment files that can never finish, and show them to
  ops
status: Later
assignee:
  - '@data'
created_date: '2026-12-06 03:43'
updated_date: '2026-12-06 03:44'
labels:
  - later
dependencies:
  - NIS-20
priority: low
ordinal: 32000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: flagged (payment-processor). Counsel: if M. Plan on this card before code.

From NIS-20's counsel (User advocate: the gap card for bad names) and review round 1 (inner finding 4, F2). Today the watcher retries every exit-1 blob every 2 s, forever, with a full drain/process pass and a WARN each time. Some never clear:
- a misnamed blob (not PAY-YYYYMMDD.csv): skipped silently, never shown to the clerk (no run row exists);
- CHANGED_FILE: a RUNNING run's name now holds different bytes. A plain sftp put overwrote the only copy of the original bytes, because they are archived only on exit 0. The run stays RUNNING until someone puts the original back. In Azure, blob soft delete (NIS-25 (e)) is the recovery path;
- a steady CIS 4xx.
Options to weigh: move a never-finishing blob aside (e.g. a `payments-held` container) with a reason, back off per name/ETag, keep a copy of the received bytes before the run, surface held files on the ops screen.

If we do nothing: a file that can never finish sits in the inbox, logged every 2 s, with no outcome a clerk can see.
<!-- SECTION:DESCRIPTION:END -->
