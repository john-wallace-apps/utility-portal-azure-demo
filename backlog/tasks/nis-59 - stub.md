---
id: NIS-59
title: >-
  Compose: a lane stack that can post a payment file without the full stack
  (data profile or a payments profile)
status: In Progress
assignee:
  - platform
created_date: '2026-12-06 05:33'
updated_date: '2026-12-06 06:24'
labels:
  - mon
dependencies: []
priority: medium
ordinal: 38000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S). Plan on this card before code.
From the Coordinator (nisource-interview-9b, 2026-12-06), for Data: the `data` compose profile that tools/dev/lane-stack.sh starts (postgres, kafka, azurite) cannot post payments, because payment-watcher (NIS-20) needs keycloak (token) and mock-cis (the batch API). So Data ran `docker compose -p upd-data` with profile `all` instead (7 containers), outside lane-stack.sh.
Options: add keycloak and mock-cis to the `data` profile, or add a `payments` profile (postgres, kafka, azurite, keycloak, mock-cis, sftp, payment-watcher) that lane-stack.sh can start for data. Mind memory: Docker is 3.9 GiB and 2 CPUs (John), and keycloak is about 460 MiB.
Related, found in NIS-48 (asked John): `compose up --wait` exits 1 on any profile that includes payment-watcher ("has no healthcheck configured", Compose v5). A profile that adds the watcher hits it too, so do the two together or after that fix.
If we do nothing: Data keeps bypassing lane-stack.sh with a bigger stack than it needs, on a Docker already near its memory limit.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 lane-stack.sh up data (or a named payments stack) starts what a payment-file drop needs, and tools/dev/drop-file.sh posts a sample file to an outcome on it
- [ ] #2 That stack's memory is measured (docker stats) and written on the card; nothing beyond what posting needs
- [ ] #3 README's lane-stack section says which stack posts payments
- [ ] #4 compose up --wait succeeds on profile all and on the data stack (payment-watcher has a healthcheck)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 01:24 ET (Platform, 03): John, 2026-12-06: "1. yes" to taking NIS-59 next with the payment-watcher healthcheck fix (compose up --wait exits 1 on any profile with the watcher, found in NIS-48) folded in.
<!-- SECTION:NOTES:END -->
