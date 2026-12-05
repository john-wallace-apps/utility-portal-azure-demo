---
id: NIS-8
title: >-
  Portal shell: theme, app bar with account menu, routing, OIDC sign-in, role
  gating, Not-in-this-demo snackbar
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 16:45'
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

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05, UI / nisource-interview-2d)

**John's word (2026-12-05):** "1. yes", answering "while NIS-4 is being settled, plan NIS-8 and build the parts that don't call the API (theme, routing, sign-in, role gating)". The API client and mocks wait for NIS-4.

**Still wanted?** Yes. If we do nothing, no portal screen has a frame, a sign-in or role gating, and NIS-9 to NIS-13 cannot start.

**Scope.** The smallest frame every portal screen sits in:
- the theme (MUI default look, primary #1565C0, Roboto);
- the customer and ops layouts (app bar, nav, avatar menu);
- every route, with placeholder pages for NIS-9 to NIS-13 to fill;
- OIDC Authorization Code + PKCE sign-in and sign-out, with oidc-client-ts;
- a route guard that renders ops routes only for `ops-admin`, and a not-authorised page;
- the shared "Not in this demo" snackbar;
- the API client and the `/me` session, once NIS-4 is ratified.

**Done** = the four acceptance criteria, in two phases, on one branch and one PR:
- **Phase A (now, John's word):** everything that does not cross the account API contract.
- **Phase B (after NIS-4 is ratified and NIS-21 is merged):**
  - the API client on the generated types;
  - `/api/me` → session;
  - the generated MSW handlers wired into dev and tests;
  - sign-in driven against the real Keycloak with jordan and ops (AC #1);
  - the screenshot (AC #4).

**Goal it serves.** Saturday's foundation. It also carries the demo's auth story: the same build signs in with Keycloak locally and Entra in Azure, by configuration only (NIS-26 AC #3).

**Approach** (all under `apps/portal/`, the UI lane's path):
1. **Runtime config, not build-time env.** `public/config.json` (gitignored; a `config.example.json` is committed) holds `apiBaseUrl`, `oidc.authority`, `oidc.clientId`, `oidc.scopes` and `identityProviderLabel`. It is fetched once before the app renders and validated, failing loudly with a clear page if a key is missing. That gives one build artifact for Keycloak and Entra; Static Web Apps (NIS-25/28) only writes the file. `VITE_API_BASE_URL` moves into it, and `src/vite-env.d.ts` and `.env.example` lose that line. A small edit to `.env.example` (Platform's file) is agreed on this card with Platform before the edit.
2. **Auth** (`src/auth/`):
   - `UserManager` from the config: `response_type=code`, PKCE (the oidc-client-ts default), `redirect_uri` = `<origin>/auth/callback`, `post_logout_redirect_uri` = `<origin>/`, `automaticSilentRenew`.
   - `AuthProvider` exposes `{status, signIn(returnTo), signOut(), accessToken()}`.
   - The `/auth/callback` route completes the sign-in and returns to `returnTo`. The return path is checked to be same-origin and to start with `/`, so it cannot be an open redirect.
   - Tokens are kept in sessionStorage (the library default); see Options.
3. **Session** (`src/auth/session.ts`): the portal's own view model `{name, givenName, email, accountId | null, roles}`, provided by `SessionProvider`.
   - Phase A: the provider takes a loader function, and tests inject sessions directly.
   - Phase B: the loader maps the generated `/api/me` response into it. That mapping is the only place the API shape touches the session.
   - It is a view model, not a hand-written API type.
4. **Guard** (`src/routing/RequireRole.tsx`):
   - `RequireAuth` wraps every route except `/sign-in` and `/auth/callback`; signed out, it sends the user to sign-in with `returnTo`.
   - `RequireRole role="ops-admin"` wraps the `/ops` parent route, so every ops child route inherits it. Without the role, the not-authorised page renders in place of the outlet, and no ops page component mounts, so no ops call is made.
   - Nav items for ops are hidden for customers. Hiding them is cosmetic; the guard is what blocks.
5. **Routes** (`src/routing/routes.tsx`): `/sign-in`, `/auth/callback`, `/` (sends to `/overview` for a session with an account, else `/ops/payment-files` for ops-admin), `/overview`, `/billing`, `/requests/new`, `/requests/:id`, `/ops/payment-files`, `/ops/work-queue`, and `*` (not found). The pages are placeholders named for the card that fills them.
6. **Layouts:**
   - `CustomerLayout` (`src/layout/`): logo, nav (Overview, Service requests, Billing), and the avatar menu with initials, name, email, "Profile & settings" (snackbar) and Sign out.
   - `OpsLayout`: "Demo Utility Co. · Operations"; nav Payment files, Dead-letter queue (snackbar), Service requests; sign out.
   - A user with both roles gets a link between the two (D17 pending on NIS-4).
7. **Sign-in page** (from the design's Main screen): the brand panel and a card. The button reads `Sign in with <identityProviderLabel>` from config (Microsoft in Azure, Keycloak locally), so the copy is never untrue. "Create an account" opens the snackbar.
8. **Snackbar** (`src/feedback/NotInDemo.tsx`): a context with `notInDemo()`; one MUI Snackbar with an OK action.
9. **Phase B, the API client** (`src/api/client.ts`):
   - a fetch wrapper that adds the bearer token and parses problem details into a typed `ApiError`;
   - on a 401 it does one silent renew and one retry, then sends the user to sign-in;
   - TanStack Query hooks on the generated types; MSW handlers from the generator in `src/test/server.ts` and a dev worker.
   - It follows the error handling in my NIS-4 restatement.

**Options considered.**
- Config: (a) **runtime `config.json` (chosen)**: one artifact everywhere, matching the project's "same image" rule, for about 40 lines. (b) `VITE_*` build-time variables: zero code, but the Azure build differs from the local one, and switching identity providers means a rebuild.
- Token storage: (a) **sessionStorage (chosen)**, the library default: a reload keeps the session, which matters for a live demo. An XSS bug could read the token, so there is no third-party script in the portal and no `dangerouslySetInnerHTML`. (b) In-memory: safer against XSS, but every reload goes through a silent sign-in round trip, which is visible and fragile in a demo. This goes to the Compliance and security seat.
- Splitting the card into Phase A and Phase B cards: rejected. NIS-9 to NIS-13 need the API client anyway, so an early merge of Phase A unblocks nothing. One PR keeps one review.

**Reversibility.** Easy: all portal code, no persisted format. The one thing other lanes rely on is the `config.json` keys, which Platform writes at deploy (NIS-28) and NIS-26's redirect URIs must match (`/auth/callback`). I'll tell Platform the keys and the callback path when Phase A is pushed.

**What already knows this.**
- Sources:
  - who is signed in: the OIDC id token;
  - roles and account: the token claims, normalised by `/api/me` (NIS-4 D17);
  - the IdP endpoints and client id: Keycloak's realm (NIS-21) and Entra's registration (NIS-26).
  - The guard reads `/me.roles`, not raw token claims, because Keycloak and Entra put roles in different claims.
- Holders: the session view model (one); the route table (one, which also drives the nav); `config.json`, whose keys must match NIS-21/26's client and redirect URIs.
- Inherited rules: the account from the token (the portal never sends one); `ops-admin` for ops screens (class 2); fake brand only; no names or emails in logs (the portal logs nothing about the user); the same build locally and in Azure.

**Forest signals and grade.** The forest tool is not ported to this repo, and there is no history to measure. Grade: NONE, a new frame with one holder per fact.

**Debt.** Removes the scaffold's placeholder App, its theme colours and `VITE_API_BASE_URL`. Adds placeholder pages, which NIS-9 to NIS-13 replace.

**NOT DOING.**
- Profile and settings, account creation, the dead-letter queue page: snackbars. If we do nothing, the controls say "Not in this demo", as designed.
- Refresh-token rotation tuning and session-timeout UI. If we do nothing, a token that expires and cannot renew silently sends the user to sign-in.
- A mobile nav drawer. If we do nothing, the nav wraps at phone width; the demo is on a laptop.
- i18n. If we do nothing, the portal is English only.

**The way out.**
- A customer on an ops URL sees the not-authorised page, with a "Back to your account" link to `/` (tested).
- A failed sign-in callback (IdP error or state mismatch) shows an error with "Try again" back to `/sign-in` (tested).
- A missing config key shows a config error page naming the key, not a blank screen.

**Other handlers on the same event.** None: a new frame, with no existing input handling.

**Conflicts with principles.** One: the card says the API client comes "from the generated types", but NIS-4 is not ratified. Phase B handles it, on John's word. "Same image" moves the portal off build-time env (Approach 1).

**For the implementer.**
- Class 2: the ops guard sits on the parent route, so no ops child can render without the role. The test asserts no ops page component mounts and no `/api/ops` request is sent. The guard is proven by deleting it and watching the test fail.
- Class 1: no client secret (a public PKCE client); `config.json` holds no secrets and is gitignored anyway.
- Class 4: never log the user's name or email; `console` stays quiet.
- No `dangerouslySetInnerHTML`, no third-party scripts.
- The return path after sign-in is same-origin only.

**Tests (flagged).** Vitest + RTL, written before or alongside the code:
- the guard: a customer, by nav and by direct URL to every ops route → not-authorised, with no ops page mounted and no `/api/ops` request; ops-admin → renders; signed out → sign-in with `returnTo`;
- `returnTo` rejects an absolute or protocol-relative URL;
- the callback: success, and an error showing Try again;
- the avatar menu shows name and email; Profile opens the snackbar; Sign out calls `signOut`;
- the config loader: a missing key shows the error page.
- The guard is proven by deletion: `RequireRole` removed → the customer test fails (command and output recorded on the card).
- Phase B adds: the API client (401 renew-then-redirect, problem-details parsing), and `/me` → session, on the generated mocks.

**Size band.** L (301-1,000 code lines). Estimate about 550-750: Phase A about 450, Phase B about 200. **Re-plan trigger:** about 1,500 code lines, or review round 3.

**Counsel:** yes (the card says so; role gating is the UI half of class 2). Situational seat: **Compliance and security** (auth, tokens, roles).
<!-- SECTION:PLAN:END -->
