---
id: NIS-23
title: 'End-to-end Playwright test of the move flow, in CI, with video'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:58Z'
updated_date: '2026-12-06 02:42'
labels:
  - sun
dependencies:
  - NIS-10
  - NIS-11
  - NIS-14
  - NIS-17
  - NIS-21
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Sign in as jordan, submit a move, auto-confirm on, watch the status reach CONFIRMED, and find the email in Mailpit. Runs against docker compose in CI; the video is a workflow artifact and attached to the PR.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Test passes locally and in CI
- [ ] #2 Video artifact uploaded
- [ ] #3 Flaky waits use web-first assertions, no fixed sleeps
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:21 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens), John "2. yes": this card now carries part of NIS-8's live sign-in check: jordan signs in through Keycloak and lands on Overview (not the error page) — needs NIS-14 serving /me and NIS-21. Evidence: a written note plus app-viewport screenshots; no HAR, trace or devtools capture (counsel, NIS-9).

2026-12-05 21:45 (Coordinator): moved from Platform to the UI lane (John: "move it to UI"). The test drives the portal and UI is free after NIS-13. The CI part touches .github/ (Platform's path): agree the workflow change with Platform on this card before building it. UI ordinal 1000, so it is taken as soon as NIS-14 and NIS-17 are Done. The description's "Lane: Platform" line is superseded by this note.
<!-- SECTION:NOTES:END -->
