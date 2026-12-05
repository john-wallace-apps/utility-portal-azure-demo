---
id: NIS-11
title: 'Request status page: live timeline, rejection reason, support reference'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
updated_date: '2026-12-05 21:16'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Note (2026-12-05, UI / nisource-interview-2d): from NIS-5, ratified as a353805
Rejections that reach the Status page always carry the standard text for their reasonCode. John: no free text from clerks. Read docs/contracts/ (events) for the code-to-text list before planning.
For this card: show the rejection text as received; do not map codes to text in the portal.

2026-12-05 15:19 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens): the request-status labels (Submitted … Rejected by billing system, and the chips In progress / Completed / Rejected), the RequestType labels and the date-time formatter live in apps/portal/src/format/display.ts once NIS-9 merges. Import them; don't write a second set, so Overview's activity and this page read the same. NIS-9's DETAILS link lands on /requests/{id}.
<!-- SECTION:NOTES:END -->
