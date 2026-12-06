---
id: NIS-43
title: >-
  Payment file contract wording: business date at run start, in-file repeat
  text, file-name rule, malformed-account text
status: In Progress
assignee:
  - data
created_date: '2026-12-05 20:26'
updated_date: '2026-12-06 16:43'
labels:
  - later-ok
dependencies: []
priority: medium
ordinal: 24000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: flagged (the payment contract). Counsel: yes (contract). A change to the RATIFIED payment-file.md: gated, John's word before build; UI restates the texts.

From NIS-21's review round 3 /code-review over main (relayed by Platform, nisource-interview-95, 2026-12-05), reproduced by Data:
1. "Not after today's business date ... at processing": a run resumed after midnight would re-judge paid_on against a new day. NIS-19 pins it to the run's start (payment_run.started_at in America/New_York) and treats rows already quarantined in the run as final, so the behaviour is safe. Write that into the contract.
2. An in-file repeat of a sent row that the CIS then answered ACCOUNT_NOT_FOUND is quarantined as DUPLICATE_PAYMENT_ID with the text "Duplicate payment ID (already posted)", though nothing posted. The row has an outcome (no class-3 loss), but the text is wrong for that case. Reword it, e.g. "Duplicate payment ID"; the detail already says "Repeats row N" or "Already posted …".
3. No rule for a base file name that is not PAY-YYYYMMDD.csv or is over 255 characters (the CIS 422s a whole batch on a bad fileName). NIS-19 refuses such a file before creating a run (exit 1, logged). Write the rule down.
4. Nit: a malformed account id gets "Account not found in billing system". Consider "Account number is malformed or not found".

If we do nothing: the contract's wording lags NIS-19's (safe) behaviour, and ops reads "already posted" on a row that never posted.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:08 (Data, nisource-interview-ad): John's word on this gated contract change: "3. yes" to "Build NIS-43 …? … I recommend yes, after NIS-37". The go-ahead to build, in that order.

2026-12-06 11:34 ET (Data, nisource-interview-10): Owed from NIS-37's review (F4), to ride this card's PR: docs/journal.md's NIS-37 header says "2026-12-06 01:47 ET". The work started at 10:06 ET (board commit d8ae31f, "NIS-37: board – In Progress"). Change "01:47" to "10:06" in that header; it is one word.
<!-- SECTION:NOTES:END -->
