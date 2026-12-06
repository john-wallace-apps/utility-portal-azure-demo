---
id: NIS-29
title: >-
  Logic App: Event Grid BlobCreated starts the processor job; SFTP-on-blob
  runbook
status: Data
assignee:
  - data
created_date: '2026-12-05T05:35:01Z'
updated_date: '2026-12-06 03:44'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-19
  - NIS-52
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Data. Risk flag: unflagged. Counsel: yes. Plan on this card before code.

ADR-003 in Azure: Event Grid subscription on `payments-inbox` BlobCreated → Logic App (Consumption, in Bicep) → start the Container Apps job with the blob path, using the Logic App's managed identity. Runbook to enable Blob SFTP for the demo and disable it after (billed hourly).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Uploading a sample file to the container starts a job execution that processes it
- [ ] #2 The Logic App authenticates with managed identity
- [ ] #3 Runbook in docs/runbooks/sftp-on-blob.md
<!-- AC:END -->
