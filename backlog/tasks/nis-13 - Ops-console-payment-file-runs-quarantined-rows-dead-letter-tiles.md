---
id: NIS-13
title: 'Ops console: payment file runs, quarantined rows, dead-letter tiles'
status: UI
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
labels:
  - sun
dependencies:
  - NIS-8
  - NIS-7
priority: medium
ordinal: 6000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

The Admin screen from the design, on `/api/ops/payment-runs`, `/quarantine` and `/dead-letters/summary`. Reason texts from the ratified payment-file contract. Download and Reprocess show the snackbar.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Runs table, KPI tiles and quarantined rows match the design
- [ ] #2 Reason texts match docs/contracts/payment-file.md exactly
- [ ] #3 Screenshot in the PR
<!-- AC:END -->
