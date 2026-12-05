---
id: NIS-33
title: >-
  Dev Service Bus namespace (Basic) with the email-outbound queue, for local
  runs
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T06:20:06Z'
updated_date: '2026-12-05 21:18'
labels:
  - sat
dependencies: []
priority: medium
ordinal: 3500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-18.
Lane: Platform. Risk flag: flagged (a secret: the connection string). Counsel: yes (Operator, Compliance and security). Plan on this card before code. GATED: creating the namespace spends money (pennies); John's word before the first create.

Replaces the Service Bus emulator for local runs (John, 2026-12-05: Docker Desktop stays at 8 GB; the emulator needs 8 GB or more on its own).

- A small Bicep module `infra/modules/servicebus.bicep` (namespace, Basic tier, queue `email-outbound` with max delivery count 5 and dead-lettering on expiry), deployed on its own now as a "dev" namespace and reused by NIS-25 for the Azure environment.
- Two shared access policies on the queue only: `send` for the Notification Worker's sender side and `listen` for its receiver side; no namespace-level `RootManageSharedAccessKey` in any config.
- The connection strings go in `.env` (gitignored), with placeholders in `.env.example`. In Azure (NIS-25) the worker uses managed identity instead.
- README: how to create, where the connection strings go, and how to delete the dev namespace after the demo.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 infra/modules/servicebus.bicep deploys a Basic namespace with the email-outbound queue (max delivery 5, dead-lettering on)
- [ ] #2 Only queue-scoped send and listen policies are used; no namespace root key in any config or doc
- [ ] #3 Connection strings live only in .env; .env.example has placeholders; secret scanning shows nothing
- [ ] #4 README documents create, configure and delete
- [ ] #5 John gave his word before the first create (on the card)
<!-- AC:END -->
