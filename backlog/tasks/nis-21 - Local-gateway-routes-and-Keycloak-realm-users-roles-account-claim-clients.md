---
id: NIS-21
title: 'Local gateway routes and Keycloak realm: users, roles, account claim, clients'
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T05:34:57Z'
updated_date: '2026-12-05 18:34'
labels:
  - sat
dependencies:
  - NIS-2
  - NIS-4
priority: medium
ordinal: 3400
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
From NIS-2 (John, 2026-12-05): `tools/dev/lane-stack.sh down` stops the process group of the listener on the stack's portal port. Before killing that group, check that the listener's command line contains `vite`, and refuse otherwise (name the holder). NIS-2 review round 2, R2-F1: a hand-run Vite sharing a group with a task runner or shell would take that group with it.

2026-12-05 from NIS-4 (Account API contract) counsel and John's decision, relayed by Services; details on the NIS-4 card (backlog/tasks/nis-4 - Account-API-contract-ratify-the-OpenAPI-spec-for-customer-ops-and-internal-endpoints.md). Keycloak: account_id attribute admin-only (not editable in the account console); a second audience cis-internal for service clients, with role cis.internal; user tokens use audience account-api; realm users' name, given_name and email match the CIS seed (Jordan Rivera, j.rivera@example.com).

2026-12-05 from NIS-8 (portal shell) counsel, relayed by UI; details in NIS-8's counsel note on main at b4dd7e5. (1) Register two redirect URIs for every portal origin: <origin>/auth/callback (sign-in) and <origin>/ (post-logout). Origins: each lane's port-block portal per tools/dev/ports.sh (5183, ui.localhost:5184, ...). (2) Set the access-token lifespan to about 30 minutes for the demo, or enable refresh tokens on the public portal client. The portal renews with the refresh token and has no silent-renew iframe, so a 5-minute default without refresh signs the presenter out mid-demo. (3) Phase B portal config is build-time VITE_OIDC_AUTHORITY, VITE_OIDC_CLIENT_ID, VITE_OIDC_SCOPES and VITE_IDP_LABEL; UI will ask Platform to add them to .env.example and lane-stack.sh.

2026-12-05 13:05 ET, seam note from NIS-5 (event contracts; Services, nisource-interview-58; John agreed its counsel). The one home for these identities is architecture.md §5 (internal-audience table), landing in NIS-5's PR: build from it.
- A `mock-cis` client is the ONLY holder of role `account.internal`, audience `account-internal`. Its secret comes from .env and is never in the realm export. It joins the existing `cis-internal` audience from NIS-4.

2026-12-05 12:52 ET, seam note from NIS-8 (portal shell, merged fa549f2; UI, nisource-interview-2d). The portal reads four build-time keys and shows a "portal isn't configured" page if any is missing:
- VITE_OIDC_AUTHORITY: the Keycloak realm URL, per lane from that stack's KEYCLOAK_PORT.
- VITE_OIDC_CLIENT_ID: the public PKCE client from this card.
- VITE_OIDC_SCOPES: "openid profile email" locally; Azure adds the API scope and offline_access (NIS-26).
- VITE_IDP_LABEL: "Keycloak" locally, "Microsoft" in Azure.
Add them to .env.example and, per lane, to tools/dev/lane-stack.sh. The client's redirect URIs are <portal origin>/auth/callback and <portal origin>/. Optional: VITE_API_MOCKS=true serves /api from the generated mocks, in dev builds only.
<!-- SECTION:NOTES:END -->
