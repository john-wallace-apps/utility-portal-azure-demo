---
id: NIS-10
title: 'Service request wizard: type, Start, Stop, Move, review and submit'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
updated_date: '2026-12-05 18:26'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 1500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-30.
Lane: UI. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The three-step wizard from the design. One form model per type; the review step renders whichever type was chosen (unlike the static design). Submit sends `POST /api/service-requests` with an `Idempotency-Key` generated once per wizard session, so a double click or retry cannot create two requests.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Start, Stop and Move each validate their fields and reach review
- [ ] #2 Address check result shown inline (serviceable or not)
- [ ] #3 A double submit sends one Idempotency-Key and yields one request (test)
- [ ] #4 On success navigates to the request's status page; screenshot in the PR
<!-- AC:END -->
