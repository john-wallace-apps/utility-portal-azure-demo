---
id: NIS-9
title: 'Sign-in, Overview and Billing screens'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 17:27'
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

Build the Account overview and Billing screens from the design, on the generated API client (MSW until the Account Service lands). The Sign-in screen moved to NIS-8 (John, 2026-12-05: "3. yes").

Also carries NIS-8's AC #1 live check if NIS-21 had not landed when NIS-8 merged (John, 2026-12-05: "4. yes"): sign in and out against the local Keycloak with the seeded jordan and ops users. NIS-8's closing note says whether it moved.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Screens match the design's layout and content
- [ ] #2 Loading, empty and error states exist for each data panel
- [ ] #3 Out-of-scope controls (Pay now, View PDF, Set up autopay) show the snackbar
- [ ] #4 Vitest tests for the activity feed and payment history rendering; screenshot in the PR
<!-- AC:END -->
