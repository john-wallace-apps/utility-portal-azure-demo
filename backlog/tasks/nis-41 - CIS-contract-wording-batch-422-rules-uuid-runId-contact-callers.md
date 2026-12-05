---
id: NIS-41
title: 'CIS contract wording: batch 422 rules, uuid runId, /contact callers'
status: Later
assignee:
  - services
created_date: '2026-12-05 19:33'
updated_date: '2026-12-05 19:34'
labels:
  - contract
dependencies:
  - NIS-16
priority: low
ordinal: 22000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: unflagged (wording only; the code already enforces it). Counsel: yes (a ratified contract change). GATED: changing a ratified contract needs John's word.

Brings contracts/cis-internal.openapi.yaml in line with what NIS-16 enforces, and records two known gaps:
1. POST /internal/payments:batch whole-batch 422 rules, which today live only in PaymentBatchService: runId is a uuid; amount > 0 and at most 10 integer digits (numeric(12,2)); paidOn between 1900-01-01 and 9999-12-31; fileName 1-255 printable characters; no paymentId twice in one request. (From the NIS-16 counsel, the NIS-16 review R2-1, and Data's NIS-7 review round 2. payment-file.md is today the only written home of the 1900 bound.)
2. runId: the yaml says "opaque"; NIS-16 AC #8 makes a non-uuid a 422. Also original.runId comes back lowercase (NIS-16 review F3).
3. /contact says "Notification Worker only", but all three cis-internal clients share role cis.internal, so nothing enforces it. Either reword it, or plan per-caller roles (a realm and contract change). If we do nothing: a leaked Account Service or Payment Processor credential can read names and emails.
<!-- SECTION:DESCRIPTION:END -->
