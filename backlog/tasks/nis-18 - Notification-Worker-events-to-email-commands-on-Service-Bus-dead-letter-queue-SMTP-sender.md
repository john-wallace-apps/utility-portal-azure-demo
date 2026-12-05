---
id: NIS-18
title: >-
  Notification Worker: events to email commands on Service Bus, dead-letter
  queue, SMTP sender
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:55Z'
updated_date: '2026-12-05 19:11'
labels:
  - sun
dependencies:
  - NIS-2
  - NIS-5
  - NIS-33
priority: medium
ordinal: 7000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Services. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

Consume confirmed, rejected and posted events; look up the contact email from the CIS internal API; enqueue an email command on Service Bus queue `email-outbound` (locally the real dev namespace from NIS-33, Basic tier; the emulator is only an optional profile); a receiver sends via SMTP (Mailpit locally, log-only in Azure). Max 5 deliveries then dead-letter.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A duplicate event sends one email (test)
- [ ] #2 SMTP down queues messages and they send when it returns; after 5 failures they dead-letter
- [ ] #3 No email address or name appears in logs (test on log output)
- [ ] #4 Works against the dev Service Bus namespace (connection from .env); unit tests mock the Service Bus client and one integration test runs against the namespace, skipped when no connection string is set
- [ ] #5 The Service Bus email command is the one deliberate carrier of the email address (from GET /internal/accounts/{id}/contact); message bodies and dead-lettered bodies are never logged; consumes with contracts-java, tolerant reader, de-duplicates on event id (NIS-5)
- [ ] #6 Consumers read events with FAIL_ON_UNKNOWN_PROPERTIES off (tolerant reader; NIS-5 review)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): for the plan, from Data (NIS-7): one demo drop (PAY-20261204) posts 1,842 payments, so about 1,842 payment emails, with Jordan's buried in Mailpit. Decide at plan time: send payment emails only for the demo account or a configured allowlist locally, or accept the volume and show Mailpit's search. Also mind the Service Bus Basic namespace's quota and throughput for 1,842 commands.
<!-- SECTION:NOTES:END -->
