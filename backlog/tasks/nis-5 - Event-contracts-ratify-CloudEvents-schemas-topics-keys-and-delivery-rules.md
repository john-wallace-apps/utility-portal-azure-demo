---
id: NIS-5
title: 'Event contracts: ratify CloudEvents schemas, topics, keys and delivery rules'
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 17:18'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-14, NIS-17, NIS-18, NIS-19, NIS-22.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Services ↔ Data ↔ Notification Worker. This card holds the contract; the Data lane restates it here.

Turn `docs/contracts/events.md` (DRAFT) into JSON Schemas under `contracts/events/` for `service-request.requested.v1`, `.confirmed.v1`, `.rejected.v1` and `payment.posted.v1`, with valid and invalid example fixtures. A small shared Java module (`services/contracts-java`) with the event records and a schema-validation test, used by every producer and consumer. Topic names, keys, partitions and the dead-letter topic naming as in the draft.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 JSON Schemas and fixtures exist; a test validates every fixture (valid pass, invalid fail)
- [ ] #2 services/contracts-java exposes the event types; producers and consumers use it
- [ ] #3 The Data lane has restated the contract on this card; differences resolved
- [ ] #4 Counsel convened; synthesis and John's decision on the card
- [ ] #5 No customer name, address or email field in any event (never-exempt class 4)
- [ ] #6 docs/contracts/events.md marked RATIFIED
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 Taken by Services (nisource-interview-58) on John's word: "1. yes" (take NIS-5 next). John on the class-4 question, verbatim "2. agreed": service-request.requested.v1 carries no address or phone. It carries a reference, and the Mock CIS looks the details up through an internal API.
<!-- SECTION:NOTES:END -->
