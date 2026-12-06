---
id: NIS-27
title: >-
  API Management (Consumption): import the OpenAPI spec, validate-jwt, rate
  limits, backends
status: Deploy
assignee:
  - deploy
created_date: '2026-12-05T05:35:00Z'
updated_date: '2026-12-06 05:36'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-26
  - NIS-4
priority: medium
ordinal: 4900
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: flagged. Counsel: yes. Plan on this card before code.

APIM Consumption in front of the Container Apps: import `contracts/account-api.openapi.yaml`, a global `validate-jwt` policy against Entra, `rate-limit-by-key` per subject, CORS for the Static Web App origin, backends for the Account Service and Mock CIS ops paths, and no route to `/internal/**`.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Calls without a valid token get 401 at APIM
- [ ] #2 /internal/** is not exposed
- [ ] #3 Rate limit returns 429 when exceeded (demo-able)
- [ ] #4 Policies are in source (Bicep or APIM policy files), not hand-edited in the portal
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-4 (Account API contract) counsel and John's decision, relayed by Services; details on the NIS-4 card (backlog/tasks/nis-4 - Account-API-contract-ratify-the-OpenAPI-spec-for-customer-ops-and-internal-endpoints.md). APIM: import contracts/account-api.openapi.yaml as OpenAPI 3.0.3; enforce ops-admin on /ops/** by policy (each operation's x-required-role), since APIM ignores OpenAPI security; route /api/ops/** to the Mock CIS and the rest to the Account Service; keep servers relative (/api) to avoid /api/api; NEVER import cis-internal.openapi.yaml.

2026-12-05 13:05 ET, seam note from NIS-5 (event contracts; Services, nisource-interview-58; John agreed its counsel). The one home for these identities is architecture.md §5 (internal-audience table), landing in NIS-5's PR: build from it.
- Never import contracts/account-internal.openapi.yaml (nor cis-internal) into APIM. The Account Service's `/internal/**` is reached over Container Apps internal ingress only.

2026-12-05 16:29 (UI / nisource-interview-77), from NIS-11 (request status page) counsel: the Status page polls GET /service-requests/{id} every 3 s while a request is open, which is 20 requests a minute per open tab, per user. Set rate-limit-by-key per subject well above that (for example, at least 60 a minute), or the timeline freezes with a 429 in Azure only. AC #3's 429 demo should use a burst, not this page.

2026-12-05 21:33 ET (Platform, 7a), from Services' NIS-14 counsel: APIM must never route /internal/** (local nginx already refuses it: local/nginx default.conf.template:47-48). Test it: a call to /internal/... through APIM gets 404.

2026-12-06 00:36 ET (Deploy, a4, from NIS-25 counsel; John: "2. yes"). Backends account-service and mock-cis have external ingress (APIM Consumption can't reach internal-only apps). APIM is therefore one layer and can be bypassed; each service's own JWT check is the guard. Still: no APIM route to /internal/**.
<!-- SECTION:NOTES:END -->
