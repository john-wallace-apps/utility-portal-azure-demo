---
id: NIS-23
title: End-to-end Playwright test of the move flow, in CI, with video
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:58Z'
labels:
  - sun
dependencies:
  - NIS-10
  - NIS-11
  - NIS-14
  - NIS-17
  - NIS-21
priority: medium
ordinal: 6000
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
