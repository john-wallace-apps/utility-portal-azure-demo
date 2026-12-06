---
id: NIS-57
title: 'Ops dead-letter summary: GET /api/ops/dead-letters/summary (emails and events)'
status: Services
assignee:
  - '@services'
created_date: '2026-12-06 05:28'
updated_date: '2026-12-06 05:28'
labels:
  - mon
dependencies:
  - NIS-17
  - NIS-18
ordinal: 36000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Split off NIS-17 (Mock CIS work queue) on John's word, 2026-12-06 ("1. yes"): its headline number, DEAD-LETTERED EMAILS (NIS-13's tile), cannot exist before NIS-18 (Notification Worker) sends email.

Serve GET /api/ops/dead-letters/summary (contracts/account-api.openapi.yaml, ratified) from the Mock CIS, role ops-admin under the NIS-16 gate:
- events: records on the three <topic>.dlt topics in the trailing window (e.g. Kafka admin offsetsForTimes vs end offsets; no record is read).
- emails: messages in the email-outbound queue's dead-letter sub-queue. Two candidates for the plan: (a) peek-only with Mock CIS's OWN Listen rule (Deploy adds it to infra/dev-servicebus.bicep and NIS-25; never the Worker's listen string, which can consume live email commands carrying addresses); (b) Architect's suggestion, Azure Monitor's dead-lettered-messages metric with the managed identity: no secret, never reads a message.
- From NIS-17's counsel (User advocate): until this lands, the tile shows "couldn't load"; the UI lane may pass a notFound message to that panel (one line) if this card misses Tuesday.
If we do nothing: the ops console's dead-letter tile shows its error state.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 GET /api/ops/dead-letters/summary returns emails and events counts with windowHours, per the contract
- [ ] #2 A non-ops-admin token gets 403 (tested)
- [ ] #3 Counting never consumes or reads a message body (email commands carry addresses)
<!-- AC:END -->
