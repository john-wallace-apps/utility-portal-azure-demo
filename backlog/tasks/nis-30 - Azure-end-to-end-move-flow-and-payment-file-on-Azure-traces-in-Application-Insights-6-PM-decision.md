---
id: NIS-30
title: >-
  Azure end to end: move flow and payment file on Azure, traces in Application
  Insights, 6 PM decision
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:35:02Z'
labels:
  - mon
dependencies:
  - NIS-27
  - NIS-28
  - NIS-29
  - NIS-26
  - NIS-9
  - NIS-10
  - NIS-11
  - NIS-12
  - NIS-13
  - NIS-18
  - NIS-22
priority: medium
ordinal: 12000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-31, NIS-32.
Lane: Platform. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Prove it on Azure with evidence, not a green pipeline: sign in with Entra on the Static Web App, submit a move, confirm it on the ops console, see the status and the notification log, drop a payment file and see the run. Record on this card, by Monday 6 PM, whether the demo runs on Azure or switches to the tunnel fallback (ADR-006), and why.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Move flow and payment file both run end to end on Azure, with the evidence on the card
- [ ] #2 One trace visible in Application Insights across the services
- [ ] #3 The 6 PM decision is recorded on the card with John's word
<!-- AC:END -->
