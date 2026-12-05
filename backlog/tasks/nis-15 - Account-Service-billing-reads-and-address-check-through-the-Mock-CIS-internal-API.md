---
id: NIS-15
title: >-
  Account Service: billing reads and address check through the Mock CIS internal
  API
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-05 20:13'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-6
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

`GET /api/account/summary`, `/statements`, `/payments`, `/service-addresses` and `POST /api/addresses/check`, served by calling the Mock CIS internal endpoints with a client-credentials token. WireMock stands in for the CIS in tests until the CIS card lands.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every billing read is scoped to the token's account (test)
- [ ] #2 CIS unavailable returns a problem response the portal can show, not a 500 stack trace
- [ ] #3 Contract tests against the OpenAPI spec
- [ ] #4 An unknown serviceAddressId and another account's serviceAddressId get the identical 422 (no existence oracle; NIS-4 review F9)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 13:45 ET, seam note from NIS-21 (Keycloak realm; Platform, nisource-interview-95): the Account Service's Keycloak client is account-service (aud cis-internal, realm role cis.internal). Its secret is in .env as ACCOUNT_SERVICE_CLIENT_SECRET. The one home for client ids and secret keys is architecture.md §5 (lands with NIS-21): restate from there. Open for Azure (with NIS-26): the token source is managed identity or a Key Vault-referenced secret. Choose it by configuration so one image works. If we do nothing: the token code works only against Keycloak on Monday.
<!-- SECTION:NOTES:END -->
