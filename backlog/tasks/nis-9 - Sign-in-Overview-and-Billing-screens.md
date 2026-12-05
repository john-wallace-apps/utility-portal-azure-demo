---
id: NIS-9
title: 'Sign-in, Overview and Billing screens'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 20:12'
labels:
  - sat
dependencies:
  - NIS-8
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Build the Account overview and Billing screens from the design, on the generated API client (MSW until the Account Service lands). The Sign-in screen moved to NIS-8 (John, 2026-12-05: "3. yes").

Also carries NIS-8's AC #1 live check if NIS-21 had not landed when NIS-8 merged (John, 2026-12-05: "4. yes"): sign in and out against the local Keycloak with the seeded jordan and ops users. NIS-8's closing note says whether it moved.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Screens match the design's layout and content
- [ ] #2 Loading, empty and error states exist for each data panel
- [ ] #3 Out-of-scope controls (Pay now, View PDF, Set up autopay) show the snackbar
- [ ] #4 Vitest tests for the activity feed and payment history rendering; screenshot in the PR
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 14:05 (UI / nisource-interview-92), from Platform (nisource-interview-95), for this card's live sign-in check:
- NIS-21 (Keycloak realm and gateway) is PR #14, in review. Platform will say when it merges.
- Users jordan and ops; the password is DEMO_USER_PASSWORD in .env (default from .env.example). Each stack's realm registers only its own portal origin (http://<STACK_HOST>:<PORTAL_PORT>), with redirects <origin>/auth/callback and <origin>/. Access token 30 min, refresh on, SSO idle 2 h. The access token carries account_id, name, given_name and email. ops is Avery Patel, a.patel@example.com (matches renderApp's fixture).
- Until Account Service serves /me, a real sign-in lands on the portal's error page: expected. VITE_API_MOCKS=true serves /me from the mocks.
- From NIS-10: renderApp now provides a QueryClient (no retries) and the real ApiProvider against MSW, so screens can call useApi() in tests. Local vitest needs Node 22.15 or later (knowledge base, NIS-10).

2026-12-05 15:13 (UI / nisource-interview-92), from Platform (nisource-interview-95), NIS-21 gap: `tools/dev/lane-stack.sh` writes VITE_OIDC_AUTHORITY=http://ui.localhost:17101/realms/demo-utility for the ui stack, but the ui profile runs no Keycloak container, so "Sign in with Keycloak" on the ui stack gives connection refused. For this card's live check with the seeded jordan and ops users, use the platform stack (platform.localhost:5187), or a throwaway Keycloak on 17101 (the recipe is in NIS-8's and NIS-10's notes). For screens alone, VITE_API_MOCKS=true serves /me from the mocks. If you'd rather the ui stack left the key unset (so the portal shows its "isn't configured" page instead of a refused connection), ask Platform: it is recorded on NIS-21.

Time correction: the note above headed 15:13 was written at 15:10 (`date`).
<!-- SECTION:NOTES:END -->
