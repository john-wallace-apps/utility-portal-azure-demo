---
id: NIS-14
title: >-
  Account Service: service requests API, outbox relay, results consumer,
  activity feed
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-5
  - NIS-6
priority: medium
ordinal: 3000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The heart of the customer flow (architecture §3.1).

- `POST /api/service-requests` (Idempotency-Key), `GET` list and by id with the timeline; account always from the JWT.
- Insert request, timeline steps and an outbox row in one transaction; a relay publishes `service-request.requested.v1` and records SENT_TO_BILLING.
- Consume `service-request-results` and `payments` idempotently (processed_event); update status, timeline and the activity feed.
- `GET /api/account/activity`, `GET /api/me`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A customer can only read and create requests for the account in their token (test, guard proven by deletion)
- [ ] #2 Same Idempotency-Key and body returns the original request; different body returns 409
- [ ] #3 Killing the app between commit and publish still publishes once (outbox test)
- [ ] #4 A results event delivered twice changes status once (test)
- [ ] #5 Testcontainers tests with Postgres and Kafka
<!-- AC:END -->
