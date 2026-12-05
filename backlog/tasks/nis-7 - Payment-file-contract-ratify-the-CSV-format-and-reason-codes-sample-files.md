---
id: NIS-7
title: 'Payment file contract: ratify the CSV format and reason codes; sample files'
status: Data
assignee:
  - data
created_date: '2026-12-05T05:34:49Z'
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
Blocks: NIS-13, NIS-19.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Data ↔ UI (the ops screen's reason texts). This card holds the contract; the UI lane restates the reason texts here.

Ratify `docs/contracts/payment-file.md`. Write `local/sample-files/` with a generator script: a clean file, the 1,845-row file with exactly three bad rows (account not found, duplicate payment id, bad amount), and a bad-header file.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 docs/contracts/payment-file.md marked RATIFIED
- [ ] #2 Generator produces the three sample files deterministically
- [ ] #3 The UI lane has restated the reason codes and texts on this card
- [ ] #4 Counsel convened; synthesis and John's decision on the card
<!-- AC:END -->
