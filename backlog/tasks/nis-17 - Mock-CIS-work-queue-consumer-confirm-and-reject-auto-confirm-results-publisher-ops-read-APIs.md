---
id: NIS-17
title: >-
  Mock CIS: work-queue consumer, confirm and reject, auto-confirm, results
  publisher, ops read APIs
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
labels:
  - sun
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
priority: medium
ordinal: 6000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

ADR-007. Consume `service-request.requested.v1` into `cis.work_item` (idempotent). Ops endpoints to list, confirm and reject (role ops-admin); each decision publishes the result through an outbox. Auto-confirm scheduler with the configured delay. Ops settings, payment-runs and quarantine read endpoints (reading payment_ops), dead-letter summary.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A non-ops-admin token gets 403 on every ops endpoint (test, guard proven by deletion)
- [ ] #2 Confirm or reject publishes exactly one result event, even on retry
- [ ] #3 Auto-confirm confirms after the delay when on, and never when off
- [ ] #4 Duplicate requested-event delivery creates one work item
<!-- AC:END -->
