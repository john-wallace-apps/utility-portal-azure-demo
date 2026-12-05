---
id: NIS-12
title: 'Ops console: Mock CIS work queue with confirm, reject and auto-confirm'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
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
