---
id: NIS-8
title: >-
  Portal shell: theme, app bar with account menu, routing, OIDC sign-in, role
  gating, Not-in-this-demo snackbar
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 17:45'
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
- [x] #1 Sign in and sign out work against Keycloak with the seeded users
- [x] #2 A customer cannot reach any ops route, by nav or by URL (test, guard proven by deletion)
- [x] #3 Account menu and snackbar behave as in the design
- [x] #4 Screenshot in the PR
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

## Plan revision after counsel (2026-12-05) — supersedes the items it names

1. **Config: build-time `VITE_*` in one module, `src/config.ts`** (replaces Approach 1's runtime `config.json`).
   - Keys: `VITE_API_BASE_URL` (kept), `VITE_OIDC_AUTHORITY`, `VITE_OIDC_CLIENT_ID`, `VITE_OIDC_SCOPES`, `VITE_IDP_LABEL`.
   - The module validates them and shows a config error page naming any missing key.
   - No Platform file changes in Phase A. In Phase B, the OIDC lines in `.env.example` and `lane-stack.sh` go to Platform as an ask.
   - Why: "same image" in architecture §4 means the containers; the portal is static files (ADR-004); runtime config would open a seam with no owning card. If we do nothing more: a change of identity provider needs a rebuild, and the Azure build already uses Entra's values.
2. **The guard fails closed.**
   - While the session is loading, a centred spinner shows: never the ops page, and never a redirect to sign-in.
   - If `/me` fails or has no roles, the user gets not-authorised or sign-in.
   - The check reads `session.roles.includes('ops-admin')` only, never token claims. In Phase B the constant comes from the generated `Me.roles` enum.
   - **Every route in the route table declares its required role** (`customer-account` or `ops-admin`). The guard reads it, and the test visits every route that needs `ops-admin` from the table by URL, so a future ops route outside `/ops` is still covered.
   - A marker ops component proves nothing mounted; MSW fails any unhandled request. This replaces the "no /api/ops request" assertion.
3. **`RequireAccount`** wraps the customer routes (D2: the portal never calls customer endpoints when `accountId` is null). `/` has three branches:
   - an account → `/overview`;
   - else ops-admin → `/ops/payment-files`;
   - else a **"No account is linked to this sign-in"** page with Sign out.
   - Not-authorised links to the user's own home, worked out by role, and every error page has Sign out, so nothing loops.
   - D17 is resolved (both roles gives both), so the link between the customer and ops layouts is built now.
4. **The return path rides in the OIDC `state`, not a query parameter.**
   - It is checked with `new URL(v, location.origin)`: same origin, and the raw value starts with `/` but not `//` or `/\`.
   - Tests: `//x`, `/\x`, `https://x`, `javascript:x`.
   - The callback navigates with `replace`, so the code and state leave the browser history.
5. **Sign-out clears everything:** `removeUser()`, then `signoutRedirect({id_token_hint})`, which ends the identity provider's session too. Phase B also clears the TanStack Query cache on sign-out and on any change of user, with a test that user A's cached data never shows for user B.
6. **No fallback or mock session in production code.** Sessions are injected only in tests, and the MSW worker starts only when `import.meta.env.DEV`. oidc-client-ts logging stays off.
7. **Renewal relies on refresh tokens.** No silent-renew page, no `silent_redirect_uri`; `automaticSilentRenew` is the library default and is not restated. Phase B check: still signed in after the access token expires, proved once with a short lifespan. Ask to NIS-21: an access-token lifespan of about 30 minutes for the demo.
8. **Sign-in screen: NIS-8 owns it,** as designed (pending John's answer). AC #1 can't be shown without it, and it is the first screen the audience sees. NIS-9's description loses it.
9. **Smaller items:**
   - Roboto is self-hosted with `@fontsource/roboto`, not the Google Fonts CDN.
   - The "Service requests" nav item goes to the wizard (`/requests/new`); there is no list page in the design.
   - The avatar menu stays on screen at phone width.
   - Phase B uses the access token, not the id token, and Entra's scopes must include the API scope (an ask to NIS-26).
   - NOT DOING gains the App Insights browser SDK (if we do nothing: no browser traces; whoever adds it must never set the user id to a name or email).
10. **Branch hygiene.** `oidc-client-ts` and `@fontsource/roboto` go in their own commit, and I rebase onto NIS-4's merge (PR #6) before Phase B, regenerating the lock file rather than hand-merging it.
11. **Merge timing (pending John's answer).** The PR merges once NIS-4 is merged and Phase B is done. If NIS-21 (Keycloak realm) is not merged by then, AC #1's live Keycloak check moves to NIS-9, so NIS-9 to NIS-13 are not held up.

**Size band:** L, about 450-650 code lines (runtime config dropped; states and tests added). Re-plan trigger unchanged: about 1,500 lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Senior Counsel — plan (2026-12-05)

**Seats:** the Investigator; the core four; Compliance and security (trigger: auth, tokens, roles). All are this session's own agent types. Reports: `docs/evidence/NIS-8/counsel/*.md` (they ride in the PR).

**Facts that changed the plan (Investigator):**
- D17 is already resolved.
- The repo's theme is still `#1f5f8b`, with no Roboto.
- Removing `VITE_API_BASE_URL` would break `tools/dev/test-ports.sh` (run in CI) and `lane-stack.sh`.
- No card writes a portal `config.json` to Static Web Apps.
- NIS-9 also claims the Sign-in screen.
- NIS-4's worktree edits `package.json`, the lock file and `.gitignore`.
- The `/` route had no case for a user with no account and no ops role.

**Agreement (all seats):** the frame is needed and is next in the queue. One route table and one session view model filled from `/me`. The guard sits on a parent route and is tested to class 2, but it is presentation only: the services and NIS-27 enforce. The plan also needs:
- a fail-closed loading state;
- a home for the no-account user;
- the return path hardened.

**Splits:**
- *Runtime config vs build-time (VALUE, settled by the plan owner):* Architect and Pragmatist chose build-time on cost and seam ownership; the plan had runtime config for "same image". Adopted build-time; the Architect showed "same image" means containers (§4, ADR-004).
- *Sign-in screen owner (VALUE, John):* Pragmatist says NIS-9 owns it (NIS-8 ships a bare button); Architect and User advocate say NIS-8 owns it (AC #1 needs it, and it is the first screen). Recommend NIS-8.
- *Waiting for NIS-21 before merge (VALUE, John):* the Pragmatist says don't wait; move AC #1's live check to NIS-9 if NIS-21 is late. Recommend: merge when NIS-4 and Phase B are done, and move AC #1 only if NIS-21 has not landed.
- No safety split. Risk and Security both found no never-exempt gap. Both would escalate to John only if NIS-27 drops its `ops-admin` checks.

**Slope:** flat. The additions are states of things the plan already owns. Dropping runtime config removes the one piece with no home.

**Recommendation and the smallest change:** adopt the revision above (items 1-11).
- RE-FRAME (Architect) is adopted: build-time config, with no new seam.

**Dropped:**
- The CSP header in this PR: Static Web Apps config is Platform's. It is routed to NIS-28 as a GAP: if we do nothing, an XSS bug could steal tokens rather than only deface the page.
- A separate customer layout and ops layout merged into one (Pragmatist): kept as two thin layouts over one shared app bar, because the ops bar's "· Operations" label is how the audience tells the two windows apart (User advocate).
- Testing with a private window for the clerk, and rehearsing Entra's account picker: routed to NIS-31 (demo script).

**Routed to Platform (message, and asked to be written on their cards):**
- NIS-21 and NIS-26 register `<origin>/auth/callback` and `<origin>/` as redirect URIs for every portal origin.
- NIS-21 sets an access-token lifespan of about 30 minutes for the demo.
- NIS-26: a public client with no secret, and the API scope.
- NIS-28: the CSP header.

**Mechanism:** a plan that introduces runtime config or a new cross-lane file should name the owning card for the other half. That is already the rule in `lanes.md`; nothing new.

changed: config moves to build time; fail-closed guard driven from the route table; RequireAccount and the no-account page; return path in OIDC state; full sign-out; no prod mock session.
became: L, about 450-650 code lines.
counsel paid: yes. The runtime config would have broken CI's port check and left a Static Web Apps step with no owner, and the no-account loop would have been a dead end in the demo.

## Progress (2026-12-05, UI / nisource-interview-2d)
**Phase A done:** branch NIS-8-portal-shell at 8d3e2b5, draft PR #7. `npm test`: 7 files, 67 tests, all passing; `npm run build`: green. Size so far: 652 code / 65 comment / 368 test (band L).

**Guards proven by deletion** (each mutation in apps/portal, run, then restored):
- `RequireAccess` rendering children for any ready session: 12 guard tests fail (customer and no-role users on ops routes, no-account and ops-only users on customer routes).
- The guard rendering ops children while loading: 2 tests fail ("while the session loads … no ops screen").
- `safeReturnTo` without the "starts with /" check: 2 fail ("overview", " /overview").
- `safeReturnTo` without the same-origin check: 2 fail (`//evil.example/overview`, `/\evil.example/overview`).
- Sign-out without `removeUser()`: 1 fails.

**One change from plan revision 4:** the separate `//` and `/\` prefix checks were dropped. Neither could be proven by deletion, because `new URL(v, origin).origin === origin` already rejects both (WHATWG reads `\` as `/`). The URL check is the one kept, and it is proven with the path-carrying cases.

**Next:** Phase B, once NIS-4 (PR #6) merges. Rebase, wire the generated `handlers` into src/test/server.ts, add the API client, map `/me` → session (and clear the query cache on a user change), drive sign-in against Keycloak (if NIS-21 has landed), take the screenshot, then review.

**Waiting on John:**
1. Who owns the sign-in screen: NIS-8 (built) or NIS-9?
2. If NIS-21 is late, may AC #1's live Keycloak check move to NIS-9?

## Progress (2026-12-05, UI / nisource-interview-2d): Phase B built
- Rebased onto NIS-4's merge (6c7afe9). The lock file was regenerated from main's copy plus our two dependencies, not hand-merged. Head 1e43b92, pushed to draft PR #7.
- `npm test`: 10 files, 86 tests, all passing; `npm run build`: green. `setupWorker` does not appear in dist, so the dev mock is not in the production bundle.
- Added:
  - the API client (access token; problem details as ApiError; 401 → renew once and retry once → sign-in);
  - `useSession` (GET /api/me → session; a failed /me is an error page);
  - cache safety: a change of user resets every query, and sign-out clears the cache before the redirect;
  - roles typed from the generated `Me.roles`;
  - the generated handlers in tests, and the dev mock behind `VITE_API_MOCKS=true` (dev builds only).
- **Found by the cross-user test:** `queryClient.clear()` leaves a mounted screen showing user A's data, so a change of user uses `resetQueries()`.
- **Proven by deletion** (each mutated, run, restored):
  - no reset on a user change: the cross-user test fails;
  - no cache clear on sign-out: 1 test fails;
  - a failed /me treated as ready: the fail-closed test fails;
  - no renew-and-retry: 1 test fails.
- **Driving:** a throwaway Keycloak (container `nis8-keycloak-throwaway`, port 17101, realm `demo`, PKCE client `portal`, users jordan and ops; never committed) and the portal dev server on ui.localhost:5184 are running. It is BLOCKED on the browser: the shared debug Chrome is running on the old port 9513 and holds the profile, while the MCP expects 9515. Asked John to restart it.

## John's decisions (2026-12-05)
John: "1a / 2. done / 3. yes / 4. yes".
- **1a:** force-push with lease allowed once for the rebased PR branch. Pushed: 3eab41e...1e43b92 (forced update). Correction to my previous note: Phase B was not on the PR until this push.
- **3:** NIS-8 owns the designed sign-in screen; NIS-9's description is updated.
- **4:** if NIS-21 has not landed when NIS-8 merges, AC #1's live check against the seeded jordan and ops users moves to NIS-9; until then, the throwaway realm drives the OIDC code.
- **2 (restart the debug Chrome):** still listening on 9513 (`pgrep` shows `--remote-debugging-port=9513` on every process with that profile), while the MCP and `tools/dev/chrome-debug.command` use 9515. Asked John again.

## Driven (2026-12-05 12:30, UI / nisource-interview-2d)
Setup:
- the portal dev server at head 1e43b92 on http://ui.localhost:5184, with `VITE_API_MOCKS=true`, so /api/me is the generated `customer` example;
- a throwaway Keycloak 26.8 (container `nis8-keycloak-throwaway` on 127.0.0.1:17101, realm `demo`, public client `portal` with S256 PKCE, users jordan and ops; never committed; dropped after the card);
- the debug Chrome on :9515, isolated context `ui`.

What I saw:
1. Signed out, `/overview` → `/sign-in`: the designed page, with the button reading "SIGN IN WITH KEYCLOAK".
2. Sign in → `127.0.0.1:17101/realms/demo/protocol/openid-connect/auth?client_id=portal&redirect_uri=http://ui.localhost:5184/auth/callback&response_type=code&scope=openid profile email&state=…&code_challenge=…&code_challenge_method=S256`.
3. Signed in as jordan → `/auth/callback?state=…&code=…` → `/overview`, with the code gone from the address bar. The customer app bar shows Overview, Service requests and Billing; the avatar "JR" opens a menu with Jordan Rivera, j.rivera@example.com, Profile & settings and Sign out.
4. A full page load on `/ops/work-queue` kept the session (sessionStorage) and showed "You don't have access to this page", with Back to your home page (→ /overview) and Sign out.
5. Sign out → Keycloak end-session with id_token_hint (no confirmation prompt) → `/sign-in`. The Keycloak admin API shows jordan with **0 sessions** afterwards.

Screenshots: `docs/evidence/NIS-8/customer-shell.png` and `sign-in.png`, held in the worktree until after review.

Not driven: the ops shell in a browser. The dev mock always answers /me as `customer`, so the ops path rests on the guard tests (ops-admin sees the ops screen; others are refused). The live check with the seeded users moves to NIS-9 if NIS-21 is late (John, "4. yes").

## Review dispositions — round 1 (4b3cdcb..1e43b92)
Reviewer type `reviewer` (loaded in this session).
- **F1 (after sign-in the user detours via /sign-in to home instead of the return path): FIXED in 0c95440.**
  - Cause: "signed out" now holds only for the path it was read on, decided during render.
  - Reproduced first by the new `routing/signInLanding.test.tsx` (production composition, with a 30 ms token exchange): it ended on /overview.
  - Proven by deletion: reverting to `read ? read.user : undefined` makes the test fail.
  - Driven: signed out, `/billing` → sign in as jordan → lands on `/billing`.
- **F2 (ACs #1/#4 not verified; PR body stale; screenshots untracked; no Phase B journal): FIXED in 0c95440 and on this card.**
  - Driven against the throwaway Keycloak (see "Driven").
  - Plan revision item 7 proven live: with a 120 s access-token lifespan, the token at expires_at 1796492299 was replaced before expiry (1796492423 at now 1796492345), and the page stayed on /billing.
  - Screenshots, journal and knowledge base committed; PR body refreshed.
  - AC #1's check with the seeded users moves to NIS-9 only if NIS-21 is late (John, "4. yes").
- **F3 (an expired reload does not try the refresh token): CARDED NIS-38** (DEFER).
- **F4 (no single-flight renewal): CARDED NIS-38** (DEFER).
- **F5 (CodeQL #5, `js/missing-origin-check`, medium, mockServiceWorker.js ships in dist but is never registered): CARDED NIS-38** (DEFER).
  - Dismissing the alert from this session was refused by the permission settings, so it stays open. It is medium, not high or critical, so the DoD gate is not hit.
- **F6 (Entra needs `offline_access` for a refresh token): ROUTED Platform, written on NIS-26 (ed81f57).**
- **F7 (the sign-in footnote is fixed copy): DROPPED.** It is true in both places.
- **F8 (nits: void sign-in rejections, empty 2xx bodies, authFailed sticky, startDevMocks with no catch, /no-account wording): DROPPED** for the reviewer's reasons.
- **CodeQL:** #5 above; all checks green at 1e43b92.
- **Examined:** the reviewer's list, verbatim:
  - every non-generated source and test file under apps/portal/src; package.json and vite.config.ts; src/test/setup.ts;
  - the journal and knowledge-base diffs; the card (worktree and origin/main copies);
  - contracts/account-api.openapi.yaml (servers, /me, Me, 2xx responses);
  - the .env.example, lane-stack.sh and test-ports.sh VITE_ lines; oidc-client-ts 3.5.0 AccessTokenEvents.load and the silent-renew paths; MSW 3.0.9 option names;
  - gh pr view and gh pr checks 7; the CodeQL alerts GET; git diff --stat, --numstat and full diffs; npx vitest run (10 files, 86 passed);
  - a scratch clone at 1e43b92 (baseline; guard mutation with 12 failed; MSW unhandled-request probe; the callback landing probe; vite build);
  - /code-review high.

## Review dispositions — round 2 (1e43b92..0c95440)
Clean round: no FIX NOW. The reviewer confirmed the F1 fix by deleting it (the landing test fails) and checked F2's evidence.
- **R2-1 (no test for the `read.user !== null ||` half; a UX flicker if simplified away): CARDED NIS-38** (DEFER).
- **Pre-existing (a stale signed-in reading across navigation after expiry; server-enforced): CARDED NIS-38** (DEFER).
- **Nit (landing test not under StrictMode): CARDED NIS-38** (DEFER).
- **Pre-existing (a return path of /auth/callback would spin; unreachable): CARDED NIS-38** (DEFER).
- **Pre-existing (authFailed sticky): DROPPED**, as in round 1, F8. It fails closed.
- **Nit (a spinner on navigation while signed out): DROPPED.** It fails closed, and sessionStorage reads don't hang.
- **Nit (React.ReactNode global type): DROPPED.** It resolves, and CI is green.
- **CodeQL:** only #5 (medium, pre-existing, carded NIS-38). Nothing new. All six checks pass at 0c95440.
- **Examined:** the reviewer's list, verbatim:
  - git diff --stat, --numstat and the full non-image diff over 1e43b92..0c95440;
  - useSession.ts (whole), AuthCallbackPage.tsx, the status uses in SignInPage.tsx and RequireAccess.tsx, both screenshots;
  - reviewer.md, code-review.md, card-review.md, the card;
  - gh pr view and gh pr checks 7; the CodeQL alerts GET;
  - npx vitest run (11 files, 87 passed); two guard mutations in a scratch clone at 0c95440;
  - /code-review high.

## Closing note (2026-12-05, UI / nisource-interview-2d)
**Shipped (PR #7, squash fa549f2, reviewed head 0c95440):**
- build-time config, validated, with a config error page;
- the theme (#1565C0, self-hosted Roboto);
- customer and ops layouts over one app bar, with the avatar menu;
- one route table whose sections are guarded once on the parent route by a fail-closed guard;
- RequireAccount and the no-account page; `/` sends each user to their own home;
- the designed sign-in page (owned here, John "3. yes");
- OIDC code + PKCE: the return path rides in the state (same-origin only), the callback navigates with replace, sign-out runs `removeUser`, then `signoutRedirect` with id_token_hint, and renewal is by refresh token;
- the API client on NIS-4's generated types (access token, problem details, 401 → renew and retry → sign-in);
- the session from GET /api/me: "signed out" holds only for the path it was read on, a change of user resets every query, and sign-out clears the cache;
- the generated MSW handlers in tests and in the dev mock (dev builds only);
- the "Not in this demo" snackbar; placeholder pages for NIS-9 to NIS-13.

**Acceptance criteria:**
- **AC #1:** met against a throwaway Keycloak realm with PKCE: sign-in, sign-out (0 Keycloak sessions after) and renewal. NIS-21 has not landed, so per John ("4. yes") the check with the seeded jordan and ops users moves to NIS-9; NIS-9's description says so.
- **AC #2:** met. The route-table-driven tests and the guard are proven by deletion.
- **AC #3:** met (tests, plus driven in the browser).
- **AC #4:** screenshots in the PR (`docs/evidence/NIS-8/`).

**Checks:** CI and CodeQL green at 0c95440 (services, portal, tools, both analyze jobs). Open CodeQL: #5, medium, mockServiceWorker.js, carded NIS-38. `npm test`: 11 files, 87 passed.

**Review:** 2 rounds, using the `reviewer` agent type.
- Round 1: 2 FIX NOW, both fixed (the callback landing race; the evidence). 4 deferred to NIS-38 and NIS-26; 2 dropped.
- Round 2: clean; 4 items to NIS-38, 3 dropped.

**Size:** planned L (450-650) -> actual 1185 code / 228 comment / 604 test (card-size).
- Of the 1185, about 376 are MSW's generated `public/mockServiceWorker.js` (517 non-blank lines, 141 of them comments), which card-size does not exclude. Hand-written code is about 809: inside L, above the estimate, well under the 1,500 re-plan trigger.
- NIS-38 takes the worker file out of `public/`.

**Promised and routed:**
- Platform holds the redirect URIs, token lifespan and OIDC lines (NIS-21), the public client, API scope and `offline_access` (NIS-26), and the CSP (NIS-28).
- I still owe Platform the `.env.example` and `lane-stack.sh` VITE_OIDC_* ask (sent with this close).

**Cleaned up:** the throwaway Keycloak container and the dev server stopped; the worktree removed.
<!-- SECTION:NOTES:END -->
