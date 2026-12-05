---
id: NIS-37
title: >-
  DB: tighten V2 checks to the API enums (started_at, status_reason, reason
  codes, activity file_name)
status: Data
assignee:
  - data
created_date: '2026-12-05 17:16'
updated_date: '2026-12-05 17:16'
labels:
  - later-ok
dependencies:
  - NIS-6
priority: low
ordinal: 18000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged (tightening, no money path). Counsel: no (S). Changing the ratified contract makes this a contract card and a gated step: John's word before build.

From NIS-6 review round 1, finding 4 (a DEFER). These columns allow values the account API (NIS-4) declares impossible:
- `payment_ops.payment_run.started_at` is nullable, but `PaymentRun.startedAt` is required.
- `status_reason` has no CHECK against the API's file-level codes (`BAD_HEADER`).
- `account.activity`'s PAYMENT branch does not require `file_name` (`PaymentActivity.fileName` is required).
- `account.service_request.reject_reason_code` and `cis.work_item.reason_code` have no CHECK against `RejectReasonCode`.
- The seeded SR-10311 payloads lack `meterAccess`, which `NewStartRequest` requires.

If we do nothing: Services maps around the nulls, and a strict validator could reject the seeded SR-10311 on the Status page.

Fix: one `V2__` per affected schema (about 6 lines), with tests, and the seed payload filled in.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 V2 migrations add the checks; tests refuse each impossible value (guards proven by deletion)
- [ ] #2 Seeded SR-10311 payload validates as a NewStartRequest
- [ ] #3 database.md updated; John's word recorded (contract change)
<!-- AC:END -->
