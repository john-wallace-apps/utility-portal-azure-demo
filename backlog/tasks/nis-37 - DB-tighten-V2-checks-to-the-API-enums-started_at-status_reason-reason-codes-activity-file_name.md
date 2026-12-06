---
id: NIS-37
title: >-
  DB: tighten V2 checks to the API enums (started_at, status_reason, reason
  codes, activity file_name)
status: In Progress
assignee:
  - data
created_date: '2026-12-05 17:16'
updated_date: '2026-12-06 15:06'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data): added from NIS-6 review round 2 (DEFERs):
- F3: the cross-schema catalog test misses column-level grants and materialized or foreign relations. Add has_any_column_privilege, and relkind 'm' and 'f'. If we do nothing: a column grant into payment_ops goes unseen.
- F4: cis.work_item accepts REJECTED with no reason_code/reason_text, and a cis_order_number while not CONFIRMED. Add a CHECK and 2 tests.
- F5: the seeded SR-10311 correlation_id 'corr-2b81d0e4-5c1a' breaks the API's '^[0-9a-f]{32}$'. Change the seed value (account R__seed.sql).
- F6: the second clause of service_request_rejection (code and text both null or both set) has no refused case and no deletion proof.

2026-12-05 (Data, from NIS-7 counsel, Architect): also consider `payment_ops.quarantined_row.reason_text NOT NULL`. It is a third copy of payment-file.md's reason texts, and nothing reads it: the API serves reasonCode only, and the portal maps the texts. Drop the column or make it nullable here. Same gate: a ratified database-contract change, so John's word first.

2026-12-05 (Data, from NIS-21's review via Platform): payment_run.amount_posted is numeric(14,2), but payment-file.md allows amounts up to 10 integer digits (CIS numeric(12,2)). About 100 maximum-size valid rows would overflow the run total after the CIS has posted them. The local transaction would then fail, and the run stays RUNNING with every retry failing the same way (class 3: rows without an outcome). Widen amount_posted, e.g. to numeric(18,2), in the same V2. Likelihood in the demo: nil (the samples total 171306.18).

2026-12-05 23:14 ET (Services, nisource-interview-4c): NIS-14 (PR #26) makes SR-10311 reachable: GET /api/service-requests/SR-10311, with SEED=true in compose. Today it serves correlationId 'corr-2b81d0e4-5c1a' (breaks ^[0-9a-f]{32}$) and START details without meterAccess, so the account-api contract fails on the demo's seeded request. This card owns both fixes (lanes.md: seed data is Data's). If it cannot land before the demo, NIS-14's plan says Services fixes the row with Data's written word.

2026-12-06 00:08 (Data, nisource-interview-ad): John's word on this gated contract change: "2. yes" to "Build NIS-37 …? … I recommend yes, after NIS-52 and NIS-40". The go-ahead to build, in that order.
<!-- SECTION:NOTES:END -->
