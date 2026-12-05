---
id: NIS-15
title: >-
  Account Service: billing reads and address check through the Mock CIS internal
  API
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-05 16:59'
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
