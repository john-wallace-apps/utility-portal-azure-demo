---
id: NIS-21
title: 'Local gateway routes and Keycloak realm: users, roles, account claim, clients'
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:57Z'
labels:
  - sat
dependencies:
  - NIS-2
  - NIS-4
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-24, NIS-26.
Lane: Platform. Risk flag: flagged. Counsel: yes. Plan on this card before code.

nginx routes `/api/**` per the ratified contract (customer paths to the Account Service, `/api/ops/**` to the Mock CIS), CORS for the portal, and never routes `/internal/**`. Keycloak realm export: users `jordan` (customer, `account_id` claim 0000-1234-56) and `ops` (ops-admin), a public PKCE client for the portal, confidential clients for service-to-service calls.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 /internal/** is not reachable through the gateway (test)
- [ ] #2 Tokens for jordan carry account_id and role customer; ops carries ops-admin
- [ ] #3 Realm imports automatically on docker compose up
<!-- AC:END -->
