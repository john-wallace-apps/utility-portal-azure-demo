---
id: NIS-18
title: >-
  Notification Worker: events to email commands on Service Bus, dead-letter
  queue, SMTP sender
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:55Z'
updated_date: '2026-12-05 21:28'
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

2026-12-05 16:28 ET, seam note from NIS-33 (dev Service Bus namespace; Platform, nisource-interview-6a; counsel Operator and Security). (1) Basic tier has no scheduled delivery: an abandoned message is redelivered at once, so 5 deliveries burn through in seconds and a short SMTP blip dead-letters what is in flight; plan your retry/backoff for that. (2) Your integration test skips when no connection string is set: the PR evidence must show it RAN. (3) Get the strings with tools/dev/servicebus-dev.sh env <your worktree's .env> (it prints no key); check with grep -c, never cat/grep the value, never docker compose config or docker inspect into a log. (4) The queue-scoped strings carry EntityPath=email-outbound. For Azure (NIS-25, managed identity) the worker needs the namespace host and the queue name instead: agree the env names with Platform (e.g. SERVICEBUS_NAMESPACE, SERVICEBUS_QUEUE). (5) Volume: about 1,842 commands per demo drop is well inside Basic (fractions of a cent). (6) One worker per queue at a time: two stacks with the listen string compete.
<!-- SECTION:NOTES:END -->
