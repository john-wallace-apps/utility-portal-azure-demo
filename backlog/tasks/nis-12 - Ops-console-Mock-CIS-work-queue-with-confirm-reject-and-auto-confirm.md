---
id: NIS-12
title: 'Ops console: Mock CIS work queue with confirm, reject and auto-confirm'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 01:41'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

A new screen (not in the design; follow its ops look): the pending work-queue items with type, account, submitted time and details; Confirm; Reject with a reason code and customer-facing text; the auto-confirm switch and delay. Refreshes every 3 s.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Confirm and reject call the ops endpoints and the row leaves the pending list
- [ ] #2 Reject requires a reason
- [ ] #3 Auto-confirm switch reflects and changes the CIS setting
- [ ] #4 Only ops-admin can reach it (covered by the shell's gating test); screenshot in the PR
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Note (2026-12-05, UI / nisource-interview-2d): from NIS-5, ratified as a353805
Rejections that reach the Status page always carry the standard text for their reasonCode. John: no free text from clerks. Read docs/contracts/ (events) for the code-to-text list before planning.
For this card: the description's "Reject with a reason code and customer-facing text" no longer holds. The clerk picks a reason code only; check RejectDecision in the ratified yaml before building the form.

2026-12-05 20:37 (UI / nisource-interview-77), from NIS-11 (request status page) counsel, for planning this card:
- The ratified yaml still has `RejectDecision.reasonText` required, free text of 1-500 characters (account-api.openapi.yaml), while the rejected event pins the standard text per reasonCode. NIS-5 R2-F3 routed the difference to NIS-17 (Services): the clerk's reasonText is stored for ops only and never enters the event. The customer always sees the canned text. So this form must still send a reasonText the contract accepts. Settle in the plan whether it is pre-filled from the code's standard text or hidden, without changing the contract (a contract change is its own gated card).
- QueryPanel (pages/shared/panels.tsx) now has a `notFound` option and NIS-44's refresh-failed notice. Use it for the queue's loading, error and empty states rather than writing new ones.
- The ops landing check (Avery signs in through Keycloak and lands on the console) is NIS-13's, not this card's (NIS-13's note).
<!-- SECTION:NOTES:END -->
