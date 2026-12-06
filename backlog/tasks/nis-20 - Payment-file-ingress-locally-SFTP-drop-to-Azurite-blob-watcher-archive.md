---
id: NIS-20
title: 'Payment file ingress locally: SFTP drop to Azurite blob, watcher, archive'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
updated_date: '2026-12-06 02:29'
labels:
  - sun
dependencies:
  - NIS-2
  - NIS-19
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Make the local pipeline real: a file dropped over SFTP lands in the `payments-inbox` blob container in Azurite (a small sync container or script), the processor's watcher picks it up, and processed files move to `payments-archive`. `tools/dev/drop-file.sh <file>` drives it for the demo.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 sftp put of a sample file results in a processed run without manual steps
- [ ] #2 Processed files move to the archive container
- [ ] #3 drop-file.sh documented in the README
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, from NIS-19's counsel): scope addition. No card owned the blob file source or the archive step when the processor runs as the Azure job (NIS-29 only starts it). Build ONE blob file source here: name, receivedAt (the blob's creation time) and bytes. Archive the blob on finish. Credentials come from config. Use it in both the local watcher and the job (PAYMENT_FILE then names a blob path). NIS-19 defines the seam: a FileSource interface, PAYMENT_FILE, and exit codes 0 (finished, duplicate run or no file) and 1 (work left undone: re-run the same bytes). Archive only on exit 0, never on exit 1.
<!-- SECTION:NOTES:END -->
