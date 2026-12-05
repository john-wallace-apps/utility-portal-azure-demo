---
id: NIS-8
title: >-
  Portal shell: theme, app bar with account menu, routing, OIDC sign-in, role
  gating, Not-in-this-demo snackbar
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 16:43'
labels:
  - sat
dependencies:
  - NIS-2
  - NIS-4
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-9, NIS-10, NIS-11, NIS-12, NIS-13.
Lane: UI. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The frame every portal screen sits in, matching the design (MUI default Material look, primary #1565C0, Roboto).

- OIDC Authorization Code + PKCE with `oidc-client-ts`; issuer, client id and scopes from config (Keycloak locally, Entra in Azure).
- App bar: logo, nav (Overview, Service requests, Billing), avatar menu with name, email, Profile (snackbar) and Sign out.
- Role gating: ops routes render only for `ops-admin`; a direct URL to an ops route without the role shows a not-authorised page.
- The shared "Not in this demo" snackbar.
- API client from the generated types; MSW in dev and tests until the services land.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Sign in and sign out work against Keycloak with the seeded users
- [ ] #2 A customer cannot reach any ops route, by nav or by URL (test, guard proven by deletion)
- [ ] #3 Account menu and snackbar behave as in the design
- [ ] #4 Screenshot in the PR
<!-- AC:END -->
