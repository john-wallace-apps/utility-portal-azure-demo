---
id: NIS-4
title: >-
  Account API contract: ratify the OpenAPI spec for customer, ops and internal
  endpoints
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 08:05'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-8, NIS-14, NIS-15, NIS-16, NIS-17, NIS-21, NIS-27.
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam UI ↔ Services. This card holds the contract; the UI lane restates it here before either side builds.

Turn `docs/contracts/account-api.md` (DRAFT) into `contracts/account-api.openapi.yaml` (OpenAPI 3.1): every endpoint, request and response schema, problem-details errors, the Idempotency-Key rule, security schemes (bearer JWT, role `ops-admin`, internal client credentials). Include examples matching the design's sample data. Generate the portal's TypeScript types and MSW handlers from it (script under `apps/portal`, wired into the build). Update the .md to point at the yaml as the source of truth.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 contracts/account-api.openapi.yaml validates (redocly or spectral lint in CI)
- [ ] #2 The UI lane has restated the contract on this card in its own words and every difference is resolved
- [ ] #3 Counsel convened; synthesis and John's decision on the card
- [ ] #4 Portal types and MSW handlers are generated from the spec by a script, not hand-written
- [ ] #5 docs/contracts/account-api.md marked RATIFIED and points at the yaml
<!-- AC:END -->
