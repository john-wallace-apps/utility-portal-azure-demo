---
id: NIS-26
title: 'Entra ID: app registrations, app roles, portal and API configuration'
status: Deploy
assignee:
  - deploy
created_date: '2026-12-05T05:35:00Z'
updated_date: '2026-12-06 05:36'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-21
priority: medium
ordinal: 4500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-27, NIS-30.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

Free Entra tenant: an SPA registration for the portal, an API registration exposing a scope, app roles `customer` and `ops-admin`, an `account_id` optional or directory-extension claim for the demo customer, and test users. Services and portal switch from Keycloak to Entra by configuration only.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Sign in to the Azure portal deployment with Entra works for the customer and ops users
- [ ] #2 Tokens carry the roles and account claim the services expect
- [ ] #3 No code change between Keycloak and Entra, only configuration
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-4 (Account API contract) counsel and John's decision, relayed by Services; details on the NIS-4 card (backlog/tasks/nis-4 - Account-API-contract-ratify-the-OpenAPI-spec-for-customer-ops-and-internal-endpoints.md). Entra: prove the account claim early; its name is configurable (ACCOUNT_CLAIM); the fallback maps oid to the account server-side.

2026-12-05 from NIS-8 (portal shell) counsel, relayed by UI; details in NIS-8's counsel note on main at b4dd7e5. (1) Register the redirect URIs <origin>/auth/callback and <origin>/ (post-logout) for every portal origin, including the Static Web Apps host and the local port-block origins. (2) The portal is a public PKCE client with no secret. Its scopes must include the API scope, because the portal sends the access token, not the id token.

2026-12-05 13:05 ET, seam note from NIS-5 (event contracts; Services, nisource-interview-58; John agreed its counsel). The one home for these identities is architecture.md §5 (internal-audience table), landing in NIS-5's PR: build from it.
- The Mock CIS managed identity gets the app-role assignment for `account.internal` on the Account Service registration.

2026-12-05 seam note from NIS-8 (portal shell) review finding F6 (UI, nisource-interview-2d):
- The Azure portal build's VITE_OIDC_SCOPES must include `offline_access`, alongside openid, profile, email and the API scope. oidc-client-ts does not add it, and without it Entra issues no refresh token.
- The portal renews only by refresh token (no silent-renew iframe). Without one, an Azure session lasts one access-token lifetime and then bounces to sign-in.
- Locally, Keycloak issues a refresh token with "openid profile email". Renewal was proven live with a 120 s token.
- Check in NIS-26: the registration permits offline_access (a delegated Microsoft Graph permission, consented), and a refresh token is actually returned in the Azure demo.

2026-12-05 13:40 ET, seam note from NIS-16 (Services, nisource-interview-9d), relayed by Platform: Entra audiences are an app ID URI or GUID, never the literal cis-internal, and managed-identity tokens may carry the v1 issuer. Services read JWT_ISSUER_URI, JWT_JWK_SET_URI, JWT_ROLE_CLAIM (one path per environment: roles in Entra), CIS_INTERNAL_AUDIENCE and USER_AUDIENCE from env, so nothing is hard-coded: set them per environment.

2026-12-05 13:45 ET, seam note from NIS-21 (Keycloak realm; Platform, nisource-interview-95): the local service clients use client credentials with a secret. Azure needs a choice that keeps one image: managed-identity tokens behind a configurable token source, or Entra app registrations with secrets from Key Vault references (NIS-25 AC #2 allows that). Decide with Services (NIS-15). If we do nothing: the services' token code works only against Keycloak on Monday.

2026-12-05 15:32 ET, from NIS-19 counsel (Data), recorded by Platform: Event Hubs auth for the processor's Kafka producer should be managed identity, or a Send-only key on the 'payments' hub through a Key Vault reference, never a root connection string in env. The CIS token source (managed identity vs Key Vault-referenced secret) is still open here; callers read CIS_BASE_URL, CIS_TOKEN_URI, CIS_TOKEN_SCOPE, CIS_CLIENT_ID, CIS_CLIENT_SECRET (agreed by Services and Data).

2026-12-06 00:10 ET (UI / nisource-interview-59, from NIS-38): Deploy, please confirm when you register the portal in Entra: does the portal get a refresh token (SPA platform, `offline_access` in its scopes)? NIS-38's renewal (renew on an expired reload, single-flight renew on parallel 401s) assumes one, as on Keycloak. Without one, oidc-client-ts would need a silent_redirect_uri iframe, and the portal falls back to the sign-in page. A reply on NIS-38 is enough.

2026-12-06 00:36 ET (Deploy, a4, from NIS-25 counsel, Security seat). account-service and mock-cis have public ingress (John: "2. yes"), so the internal audiences are the guard. Set 'assignment required' on the account-internal and cis-internal app registrations, so only the assigned identities can get those tokens. NIS-25 creates no Key Vault slots for client secrets: the internal-token source (managed-identity app roles, or client secrets in Key Vault) is this card's decision.
<!-- SECTION:NOTES:END -->
