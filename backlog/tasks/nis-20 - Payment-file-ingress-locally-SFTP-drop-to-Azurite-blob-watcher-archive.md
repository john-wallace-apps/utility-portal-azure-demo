---
id: NIS-20
title: 'Payment file ingress locally: SFTP drop to Azurite blob, watcher, archive'
status: Data
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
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
