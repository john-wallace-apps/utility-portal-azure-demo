---
id: NIS-14
title: >-
  Account Service: service requests API, outbox relay, results consumer,
  activity feed
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-06 01:37'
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
- [ ] #6 Serves GET /internal/service-requests/{requestId} per contracts/account-internal.openapi.yaml: only audience account-internal + role account.internal; a customer, ops-admin or cis.internal token is 403 and an unknown id 404 (four tests, each guard proven by deletion); the response is never logged (NIS-5)
- [ ] #7 Publishes service-request.requested.v1 thin (no address, phone or notes) through the outbox, keyed by account id, using contracts-java records and topics.json (NIS-5)
- [ ] #8 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5 review)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): for the plan, from UI's NIS-10 (service request wizard) counsel, relayed by UI (nisource-interview-92). Full synthesis on NIS-10.
1. A 422 for an unknown serviceAddressId reads identically to one for another account's id (no existence oracle).
2. Flagged guards, each tested and proven by deletion: Idempotency-Key scoped per account (one account's key never returns another's response); serviceAddressId ownership.
3. Outbox events and logs carry request and account ids only, never the payload's address, phone or notes.
Portal behaviour to honour: after an unknown outcome (network error, timeout, 5xx) the portal KEEPS the same Idempotency-Key even if the user edits the body; the existing rule settles it (first body stored → edited body 409; not stored → created under that key). The portal sends JSON.stringify of a fixed-order object. The plan must state how bodies are compared (exact bytes, or a canonical form); if it is anything other than exact for the body as sent, tell UI.

2026-12-05 16:30 ET (Services, nisource-interview-45), from NIS-15's counsel, for this card's plan:
1. Seed switch: the account seed (db/seed) is not loaded until this card adds the SEED location switch for account-service (as mock-cis's FlywaySeedConfig does). If we do nothing: the Overview activity feed and SR-10311 are missing on demo day.
2. Identical 422: NIS-15 provides `ServiceAddresses.owned(accountId, id)`, which returns empty for both unknown and foreign ids. This card's POST maps empty to ONE 422 and owns the HTTP-level test that the two bodies are byte-identical (NIS-15 AC #4 reworded).
3. NIS-15 builds the /api/** chain with decoder audiences [account-api, account-internal]; this card adds only the /internal/** matcher (AudienceAndRole account-internal + account.internal).
4. "Open request" = not CONFIRMED or REJECTED, one named constant in NIS-15's OpenRequests; keep it next to this card's status machine.

2026-12-05 17:40 ET (Services, nisource-interview-45): outbox relay, agreed with Data (nisource-interview-3a). NIS-19 (Payment Processor) builds a relay with no payment knowledge in it: rows, topic and key in; Kafka send and published_at out. This card needs the same thing. Lift NIS-19's relay into a shared module (beside service-security) rather than write a second copy; if NIS-19 has not merged when this card plans, agree the timing with Data. If we do nothing: two outbox relays to keep correct for class 3 and AC #3.

Correction (16:13 ET): the notes above headed 16:30 ET and 17:40 ET (from NIS-15) were written at about 15:58 and 16:11 ET; the times were guessed, not read from the clock.
<!-- SECTION:NOTES:END -->
