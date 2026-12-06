---
id: NIS-50
title: >-
  Account API contract: RejectDecision.reasonText is called customer-facing but
  stored as an ops-only note
status: Later
assignee:
  - services
created_date: '2026-12-06 02:33'
updated_date: '2026-12-06 02:33'
labels: []
dependencies: []
ordinal: 30000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services (seam with UI). Risk flag: unflagged. Counsel: yes (a change to a ratified contract). Gated: changing a ratified contract needs John's word.

`contracts/account-api.openapi.yaml` RejectDecision makes `reasonText` required, 1-500 characters, and calls it "Customer-facing". After NIS-5 (John: no clerk free text), the customer always sees the canned text per reasonCode. NIS-17 stores the clerk's reasonText for ops only and never puts it in the event. The portal (NIS-12) sends the code's canned text, generated from the rejected event's schema, which is correct under either reading.

Options: drop reasonText from RejectDecision; make it optional and describe it as an ops note; or describe it as "must equal the canned text for reasonCode".

If we do nothing: the yaml keeps telling readers that clerks write customer-facing text, a trap for the next client written against it. Nothing breaks today.

Filed on John's "3. yes" (2026-12-05), from NIS-12's counsel (Architect).
<!-- SECTION:DESCRIPTION:END -->
