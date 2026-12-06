---
id: NIS-29
title: >-
  Logic App: Event Grid BlobCreated starts the processor job; SFTP-on-blob
  runbook
status: Data
assignee:
  - data
created_date: '2026-12-05T05:35:01Z'
updated_date: '2026-12-06 17:30'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 22:44 (Data, from NIS-20): the job's blob side is built (PR #25). For this card:
- run the job with PAYMENT_SOURCE=blob and PAYMENT_FILE=<blob path> (the last segment is used);
- filter Event Grid to subjects under `/containers/payments-inbox/blobs/PAY-` ending in `.csv`, so archive writes and `.part` uploads never start a job;
- AZURE_CLIENT_ID on the job (user-assigned identity);
- NIS-52 (mixed Netty, blob error codes) comes first.
Env names: services/payment-processor/README.md.

2026-12-06 12:30 ET (Deploy, a4), from NIS-25 review round 4. Risk on exit 0: if the payment-processor job runs the PLACEHOLDER image (PAYMENT_PROCESSOR_IMAGE empty at a provision; see NIS-28's note), it exits 0 without reading the file. If this card's flow archives or deletes the inbox blob on exit 0, the file leaves the inbox unposted (close to never-exempt class 3). Archiving is the processor's own job (InboxRun archives on 0), so the Logic App should not move blobs itself.
<!-- SECTION:NOTES:END -->
