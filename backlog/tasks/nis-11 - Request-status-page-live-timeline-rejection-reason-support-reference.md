---
id: NIS-11
title: 'Request status page: live timeline, rejection reason, support reference'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

The status timeline from the design, driven by `GET /api/service-requests/{id}`: polls every 3 s while not final, stops at CONFIRMED or REJECTED, shows a rejection's customer-facing reason, and shows the correlation id as the support reference.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Timeline advances without a reload as status changes (MSW-driven test)
- [ ] #2 Polling stops at a final status
- [ ] #3 Rejected requests show the reason text
- [ ] #4 Screenshot in the PR
<!-- AC:END -->
