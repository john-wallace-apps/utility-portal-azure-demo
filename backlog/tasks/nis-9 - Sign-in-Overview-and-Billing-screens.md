---
id: NIS-9
title: Sign-in, Overview and Billing screens
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
labels:
  - sat
dependencies:
  - NIS-8
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Build the Sign-in, Account overview and Billing screens from the design, on the generated API client (MSW until the Account Service lands).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Screens match the design's layout and content
- [ ] #2 Loading, empty and error states exist for each data panel
- [ ] #3 Out-of-scope controls (Pay now, View PDF, Set up autopay) show the snackbar
- [ ] #4 Vitest tests for the activity feed and payment history rendering; screenshot in the PR
<!-- AC:END -->
