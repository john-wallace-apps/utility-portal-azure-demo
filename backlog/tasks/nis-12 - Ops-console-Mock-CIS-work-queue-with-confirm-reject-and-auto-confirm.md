---
id: NIS-12
title: 'Ops console: Mock CIS work queue with confirm, reject and auto-confirm'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-05 17:59'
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
<!-- SECTION:NOTES:END -->
