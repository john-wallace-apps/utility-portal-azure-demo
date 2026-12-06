---
id: NIS-13
title: 'Ops console: payment file runs, quarantined rows, dead-letter tiles'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 02:34'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:21 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens), John "2. yes": this card now carries part of NIS-8's live sign-in check: ops (Avery Patel) signs in through Keycloak and lands on the ops console — needs NIS-14 serving /me and NIS-21; NIS-8 never drove ops in a browser. Evidence: a written note plus app-viewport screenshots; no HAR, trace or devtools capture (counsel, NIS-9).

2026-12-05 21:08 ET (stamp corrected from a guessed 21:15; UI / nisource-interview-e2), from NIS-12 (ops work queue) review R2-4. When this card replaces the /ops/payment-files placeholder:
- Give guard.test.tsx's table-driven "an ops-admin opening %s sees the ops screen" a per-route expected heading. It accepts any h1 today.
- Drop the `/arrives with NIS-13/` check from expectNoOpsScreen, and add this screen's heading.
- Pin /ops/payment-files literally, as NIS-12 did for /ops/work-queue, with the no-/ops-request recorder.
<!-- SECTION:NOTES:END -->
