---
id: NIS-27
title: >-
  API Management (Consumption): import the OpenAPI spec, validate-jwt, rate
  limits, backends
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:35:00Z'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-26
  - NIS-4
priority: medium
ordinal: 10000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Platform. Risk flag: flagged. Counsel: yes. Plan on this card before code.

APIM Consumption in front of the Container Apps: import `contracts/account-api.openapi.yaml`, a global `validate-jwt` policy against Entra, `rate-limit-by-key` per subject, CORS for the Static Web App origin, backends for the Account Service and Mock CIS ops paths, and no route to `/internal/**`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Calls without a valid token get 401 at APIM
- [ ] #2 /internal/** is not exposed
- [ ] #3 Rate limit returns 429 when exceeded (demo-able)
- [ ] #4 Policies are in source (Bicep or APIM policy files), not hand-edited in the portal
<!-- AC:END -->
