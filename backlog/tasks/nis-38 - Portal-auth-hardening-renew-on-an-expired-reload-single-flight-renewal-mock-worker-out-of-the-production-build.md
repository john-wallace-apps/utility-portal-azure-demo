---
id: NIS-38
title: >-
  Portal auth hardening: renew on an expired reload, single-flight renewal, mock
  worker out of the production build
status: Done
assignee:
  - ui
created_date: '2026-12-05 17:39'
updated_date: '2026-12-06 06:32'
labels:
  - sat
dependencies:
  - NIS-8
priority: medium
ordinal: 19000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: UI. Risk flag: flagged (auth). Counsel: no (S card). Plan on this card before code.

Three deferred findings from NIS-8's review (round 1). Each is small, and none is in the never-exempt class.
1. **F3: renew on an expired reload.** `oidcClient.currentUser()` returns null for a stored user whose access token has expired, and `useSession` never tries `renew()`. A reload after the access-token lifetime sends the user to the sign-in page even though a refresh token is stored. Fix: when the stored user is expired and has a refresh token, try `signinSilent()` before reporting signed out (about 3-6 lines, plus a test). If we do nothing: one extra sign-in click after a reload late in the demo.
2. **F4: single-flight renewal.** In `api/client.ts`, parallel 401s each call `renew()`, and each failure calls `signIn()`. Fix: share one in-flight renew promise (about 8 lines, plus a test). If we do nothing: a rare extra sign-in when the token expires during parallel loads, if the provider rotates refresh tokens.
3. **F5: the mock worker ships in the production build.** `public/mockServiceWorker.js` is copied into dist and served (CodeQL #5, `js/missing-origin-check`, medium). It is never registered in production, so nothing can reach it. Fix: move it to a dev-only public dir (`publicDir` set by the Vite command) and check dist has no `mockServiceWorker.js`. If we do nothing: an inert file and an open medium alert. The alert stays open until this card lands (dismissing it from an agent session was refused by the permission settings; John may dismiss it with this card as the reason).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Expired-but-refreshable reload stays signed in (test; guard proven by deletion)
- [x] #2 Parallel 401s trigger one renew (test)
- [x] #3 vite build output has no mockServiceWorker.js; dev mocks still work
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Still wanted?** Yes. F5 closes an open CodeQL alert (#5) before John's milestone look. F3 and F4 stop a stray sign-in redirect mid-demo, and the rest are cheap test gaps on flagged auth code.

**Scope.** Smallest version: (1) F3, the expired reload: `currentUser()` renews when the stored user is expired but holds a refresh token, and returns the renewed user. (2) F4, single-flight: concurrent `renew()` calls share one in-flight `signinSilent()`, so parallel 401s and F3's reload renewal cause one token request. (3) F5: `mockServiceWorker.js` moves out of `public/` into a dev-only public dir, and `vite build` copies no public dir. (4) The card's notes: an R2-1 navigation test; the `<StrictMode>` wrap in signInLanding.test; `safeReturnTo` maps `/auth/callback` and `/sign-in` to `/`; gen-api throws on a duplicate example key within an operation. Done = the three ACs checked, these tests green, and dist has no worker file.

**Approach.**
- `src/auth/oidcClient.ts`: one private `inFlight: Promise<User|null> | null`. `renewUser()` starts `manager.signinSilent()` only when none is in flight and clears the promise on settle; it catches errors to null. `renew()` returns `(await renewUser()) !== null`. `currentUser()`: when the user is not expired, as today; when expired and holding `refresh_token`, `await renewUser()` and map the result; otherwise null. Single-flight sits in the oidc adapter, not `api/client.ts`, because both callers (the API client's 401 path and `currentUser`) go through it. The adapter is the one place that knows the library.
- `api/client.ts`: unchanged in logic. The test adds parallel requests against a fake whose renew is single-flight. AC #2's test proper is in oidcClient.test: two concurrent `renew()` give one `signinSilent` call.
- Pre-existing note (a stale "signed in" reading across navigation): no code change. With F3 the effect's re-read now renews instead of returning null. A request in the window gets a 401, then the shared renew, then a retry. Recorded under NOT DOING with its consequence.
- `vite.config.ts`: `defineConfig(({ command }) => ({ publicDir: command === 'build' ? false : 'public-dev', ... }))`. `git mv public public-dev`. The `msw.workerDirectory` in package.json (if present) points at `public-dev`.
- `src/auth/returnTo.ts`: after the origin check, a pathname of `/auth/callback` or `/sign-in` returns `/` (2 lines, table test).
- `scripts/gen-api.mjs`: `if (key in examples) throw` with the operation and key named (2 lines, test in gen-api.test.mjs).

**Reversibility.** Everything is a plain revert. No persisted format changes: tokens stay in sessionStorage as before, and no contract is touched.

**What already knows this.** Renewal: oidc-client-ts (the `automaticSilentRenew` timer, which runs its own `signinSilent` outside our wrapper) and our adapter (`renew`, now also `currentUser`). One adapter decides when to renew on demand; the library's timer stays the proactive path. Return-path rules: only `returnTo.ts`. Public assets: only `vite.config.ts`.

**Forest signals and grade.** `tools/forest` is not adopted here, so there is no measured half. Inventory: renew-on-demand has one holder (the adapter) after this card; the library timer is a separate proactive concern. Grade CLEAN.

**Debt.** Removes: parallel renewals, the inert worker in prod, an untested condition (R2-1). Adds: a second public dir (dev-only), with a comment in vite.config saying why.

**NOT DOING.**
- Deduping the library's own auto-renew timer against our on-demand renew. The timer fires about 60 s before expiry, and ours only after a 401 or an expired reload, so they rarely overlap. If we do nothing: on a provider that rotates refresh tokens, a coincident pair could fail one renewal and cost one extra sign-in.
- Clearing the stale "signed in" reading across navigation. If we do nothing: after expiry, one page shell can show before its calls renew; no data is shown without a valid token, since the server refuses.
- Single-flight on `signIn()` after a failed renew. If we do nothing: parallel failures call `signinRedirect` twice. The last navigation wins, and the user sees one sign-in page.
- **Assumption (Entra, NIS-26):** Entra issues the portal a refresh token (an SPA registration with `offline_access`), so F3 and F4 work there as on Keycloak. If not, `signinSilent` needs a `silent_redirect_uri` (an iframe) and F3 falls back to the sign-in page as today. I'm leaving Deploy a one-line note on NIS-26 to confirm.

**The way out.** If renewal fails, the user goes to sign-in, as today, with the return path kept (tested).

**Other handlers.** None: no input handling changes.

**For the implementer.** Flagged (auth): tests first. Prove the guards by deletion: the expired-and-refreshable branch, the single-flight reuse, and the return-path map. Never log tokens or profile claims. Library logging stays off. The access token only, never the id token. Stay in `apps/portal/` (UI lane). The vite config change must leave dev mocks working: drive it with `VITE_API_MOCKS=true` and check the worker registers.

**Size band.** S (about 30-60 code lines). Counsel: not convened. The plan bands S, and counsel.md convenes on M and up, contracts, seams and rule changes; none applies. (At pickup I told the outgoing holder I'd convene it, expecting M. The plan says S.)

**Re-plan trigger.** Past about 120 code lines, a design choice not named here, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Added from NIS-8 review round 2 (2026-12-05)
- **R2-1:** no test covers the `read.user !== null ||` half of `useSession`'s user condition. Deleting it leaves all 87 tests green, but a signed-in user would flash the loading screen on every navigation. Add a test that the heading stays on screen across a client-side navigation (about 10 lines).
- **Pre-existing:** after the access token expires, an earlier "signed in" reading still counts on the next page until the effect re-reads the user. The server still refuses the calls (401, then renew, then sign-in), so this is a flash of a page shell, not a bypass. Fold it into F3's renewal work.
- **Nit:** wrap `routing/signInLanding.test.tsx` in `<StrictMode>`, as main.tsx is, so the callback's double effect is exercised.
- **Nit:** make `safeReturnTo` map `/auth/callback` and `/sign-in` to `/`. Unreachable today (`from` is set only by guards on protected pages), but cheap.

## Added (2026-12-05), from the NIS-6 reviewer via Data
- **gen-api.mjs:64:** `collectOperations` keys 2xx examples by name alone, so two 2xx statuses or media types sharing an example name (say `default`) would overwrite each other silently in `examples[op]`. Today's spec has no such clash, and a spec change is a gated card of its own. Fix: make the generator throw on a duplicate name within an operation (about 3 lines, plus a test). If we do nothing: a future spec edit could make a mock silently serve the wrong example.

2026-12-06 00:17 ET (UI / nisource-interview-59): Built and pushed. PR #27 at 62bfc90. 240/240 Vitest, tsc clean. Guards proven by deletion: the F3 branch, F4 single-flight (`??=` → `=`), the return-path map, the gen-api throw, and R2-1's `read.user !== null ||`. Each fails its own test (log: PR body). Dist has no mockServiceWorker.js. Dev mocks are driven on :5184: the worker is registered and MSW enabled. Entra refresh-token question left on NIS-26. Next: reviewer round 1 (running) and CI.

## Review dispositions — round 1 (0efd103..62bfc90)
Reviewer: the `reviewer` agent type. Verdict: no FIX NOW, F1 ESCALATED (never-exempt, PLAUSIBLE).
- F1 (class 4): a sign-out during an in-flight refresh-token renewal lets the library store the renewed user after `removeUser()`, so a live token survives the sign-out in sessionStorage. FIXED in a245cc8. Reproduced first: a new oidcClient test (the library's storeUser modelled on the signinSilent mock) failed with the stored user landing after removal. `signOut()` now `await inFlight` first (`inFlight` never rejects: it catches to null). Proven by deletion: removing that line fails the test. 241/241 Vitest, tsc clean. The library's own auto-renew timer racing a sign-out is unchanged (NOT DOING), as the reviewer noted.
- F2: a dead refresh token makes each expired read send a failing token request until the user is redirected. GAP. If we do nothing: one or two extra failed IdP calls and a short delay before the sign-in page. Calling removeUser on failure would sign out on a transient network error, a worse trade for the demo.
- F3: `!renewed.expired` is untested, and `renew()` reports success for an already-expired renewed user. GAP. If we do nothing: a renewal that comes back expired (clock skew) costs one wasted retry before sign-in; the server refuses throughout.
- F4: `publicDir: false` on build means a future file dropped into `public/` never ships. ROUTED Deploy: a note on NIS-28 (the deploy pipeline, which plans staticwebapp.config.json). The knowledge base states the rule.
- F5 (returnTo case and trailing slash): DROPPED. The reviewer's reason: unreachable, since `from` is set only by guards on protected routes.
- F6 (plan said a client.test parallel case; AC #2's test is in oidcClient.test): DROPPED. Nothing lost.
- CodeQL: no open alerts on refs/pull/27/merge. #5 (js/missing-origin-check, public/mockServiceWorker.js) is still open on main and should close on merge.
- CI at 62bfc90: services, portal, tools, stack, both analyze jobs and CodeQL all SUCCESS.
- examined: the full diff; apps/portal/src/auth/{oidcClient,returnTo,useSession}.ts, api/client.ts, pages/AuthCallbackPage.tsx, main.tsx, vite.config.ts, package.json; the oidc-client-ts dist (signinSilent, _useRefreshToken, _signoutStart); the card, the PR body, NIS-25/26/28. Commands: gh pr view, git diff, npm test, tsc -b, vite build plus a positive control, 10 guard deletions in a scratch clone, CodeQL GETs, /code-review high. Not run: a live dev-server check (permission denied); F1 end to end against a real IdP.

## Review dispositions — round 2 (62bfc90..a245cc8)
- F1 (class 4, CONFIRMED by the reviewer against the real oidc-client-ts): the library's automaticSilentRenew timer calls signinSilent outside `inFlight`, so sign-out cannot wait for it, and a renewal landing after removeUser leaves a live token stored. FIXED in the next commit: `automaticSilentRenew: false`. Every renewal is now on demand through renewUser(), which sign-out awaits. Nothing is lost: each API call reads currentUser() first, which renews an expired user, and a 401 renews too. This also removes the plan's NOT DOING item about the timer racing on-demand renewal. Test: the settings carry automaticSilentRenew false. Deleting the line fails it (1 failed, 11 passed). 242/242 Vitest, tsc clean.
- F2: renewUser() passes no timeout, so signinSilent's fetch is unbounded, and a sign-out during a stalled renewal waits on it. GAP. If we do nothing: rarely, a Sign out click does nothing until the browser gives up on the connection. The fix is one line (`signinSilent({ silentRequestTimeoutInSeconds: 10 })`); it is in the NIS-49 follow-ups note below.
- Inner 1 (a renewal started during sign-out): DROPPED. The reviewer's real-library test: nothing but microtasks between `await inFlight` and removeUser, and a later renew finds no refresh token. The timer half is F1.
- Inner 3 (test covers only a renewal started before signOut): DROPPED. The reviewer's reason: as inner 1; the deletion proof holds.
- Inner 4 (sign-out never revokes the refresh token): pre-existing, outside the range. GAP. If we do nothing: a refresh token stolen before sign-out stays usable until the IdP session logout revokes it, which Keycloak's end-session already does.
- Routed (pre-existing): renew() with no stored user falls back to the iframe silent sign-in on /auth/callback (silent_redirect_uri defaults to redirect_uri), with prompt=none, and AuthCallbackPage's handling is untested. GAP, noted for NIS-49. If we do nothing: a 401 with nobody signed in loads a hidden callback iframe before the redirect to sign-in.
- CodeQL: none open on refs/pull/27/merge (analysis on merge 377cf06 covers a245cc8). CI at a245cc8: all green.
- examined: range 62bfc90..a245cc8 (18 lines); oidcClient.ts, oidcClient.test.ts, api/client.ts; oidc-client-ts 3.5.0 dist (signinSilent, _useRefreshToken, fetchWithTimeout, removeUser, the silent_redirect_uri default); the card, reviewer.md, code-review.md, card-review.md. Commands: gh pr view, git diff, vitest 241/241, tsc -b, the deletion proof plus two real-library race tests in the scratch clone, the CodeQL GETs, gh pr checks, /code-review high. Not run: the timer race in a browser against Keycloak. Not read: nis-implement §3.

## Review dispositions — round 3 (a245cc8..a6e5f46)
- F1 (the knowledge base still said the library timer runs): FIXED in 0d3a7a2. Prose only, so no verifying round is owed (skip declared). Journal half: DROPPED, since the journal is summary level and has the NIS-38 entry.
- F2 (class 4 if reachable, CONFIRMED at library level, PLAUSIBLE in the app): a currentUser() started in the SAME task as signOut() reads the expired user during sign-out's microtasks, so its renewal is not awaited and stores a token after removeUser. Real-library test: signout-first and current-first both left NEW-ACCESS; the later-task control passed. The reviewer found no same-task trigger in the app (both sign-out triggers are click handlers; refetches run in earlier tasks). Turning the timer off makes the precondition (an expired user with a refresh token in storage) common. Fix: about 3 lines, a `signingOut` flag set synchronously, with renewUser() resolving null while it is set. PUT TO JOHN: a fix now needs review round 4, a gated step.
- F3 (an idle tab loses its session at Keycloak's 2 h SSO idle timeout now that the timer is off): PUT TO JOHN with F2. The fix is proactive renewal on `addAccessTokenExpiring` through renewUser(), which sign-out awaits. If we do nothing: a portal tab left open over 2 h before the demo needs a full sign-in.
- F4 (renew() with no refresh token falls back to the callback iframe): DROPPED, already a GAP on NIS-49 (A2).
- CodeQL: none open on refs/pull/27/merge (analysis on merge 79e1bf4). CI at a6e5f46: green except analyze (java-kotlin) pending when read.
- examined: range a245cc8..a6e5f46. Read: oidcClient.ts and its test, api/client.ts, useSession.ts, AccountMenu.tsx:34, StatusPages.tsx:33, queryClient.ts, the test setup and server, the oidc-client-ts dist (constructor, automaticSilentRenew), demo-utility-realm.json, knowledge-base.md:362-374, the journal entry, the process docs. Ran: the deletion proof, a positive control, a real-library race test (scratch nis38-r3), Vitest 242/242, tsc -b, the CodeQL GETs, gh pr checks, /code-review high.
2026-12-06 00:40 ET (UI / nisource-interview-59): waiting on John: fix round 3 F2+F3 with a round 4 (gated), or merge and card them high.

2026-12-06 01:23 ET (UI / nisource-interview-59): John, verbatim: "1. yes 2. yes". 1: fix round 3 F2 (sign-out latch) and F3 (proactive renewal before expiry through renewUser) in this card, and run review round 4 (gated, approved). 2: stop the NIS-38 dev server on :5184.

2026-12-06 01:27 ET (UI / nisource-interview-59): Round 3 F2 and F3 FIXED in 984f039 (after a rebase on main; the journal conflict was resolved by keeping both sides, adds only). signOut() sets `signingOut` synchronously before its first await, renewUser() returns null while it is set, and it still awaits a renewal in flight. The library's accessTokenExpiring event renews through renewUser() when a refresh token is stored. Guards proven by deletion: the latch check (2 fail), `signingOut = true` (2 fail), the expiring handler (2 fail), the handler's refresh-token check (1 fail), and the in-flight await (1 fail). 245/245 Vitest, tsc clean. Dev server on :5184 stopped (John "2. yes"). Next: review round 4 (running).

## Review dispositions — round 4 (4650872..984f039; gated, John "1. yes" at 01:23)
- Round 3 F2 (sign-out latch) and F3 (renew before expiry): CONFIRMED closed by the reviewer against the real library. The latch race, both orders, leaves no token. Deleting the latch fails 4 tests; deleting the expiring-event renewal fails the F3 test.
- R4-F1 (CONFIRMED, not never-exempt): the handler's getUser() re-arms the library's expiring timer at 1 s, so a FAILING renewal retries about once a second in the token's last minute (61 calls in the reviewer's real-library run; the working path makes 1). Near Keycloak's 10 h session max, tokens under 60 s may loop too. CARDED on NIS-49 (A3). If we do nothing: about 60 failed refresh requests per tab over one minute when a refresh token is dead.
- R4-F2 (PLAUSIBLE, not never-exempt; the path is pre-existing, the timing new): a 401 during sign-out gets renew() false, and client.ts calls signIn(), racing signoutRedirect. CARDED on NIS-49 (A4). If we do nothing: rarely, a Sign out click appears to do nothing (SSO signs back in).
- Inner 3 (latch never reset after a throw): DROPPED. The reviewer's reason: near-impossible, and the user is removed either way.
- Inner 4 (unhandled rejection in the handler): DROPPED. The reviewer's reason: needs corrupt sessionStorage, and it does not repeat.
- CodeQL: 0 open on refs/pull/27/merge (analysis on merge cc109a6).
- examined: the card, reviewer.md, the diff, oidcClient.ts, api/client.ts, demo-utility-realm.json, the oidc-client-ts dist (412-560, getUser, removeUser). Ran: vitest 245/245, tsc -b, the CodeQL GETs, gh pr checks, /code-review high, three real-library checks (scratch nis38-r4). Not run: live Keycloak.

## Done (2026-12-06 01:32 ET, UI / nisource-interview-59)Shipped in PR #27, squash 4186b59, merged pinned to the reviewed head 984f039.
- F3: currentUser() renews an expired user that holds a refresh token. F4: one in-flight renewal (renewUser()) serves every caller. F5: the MSW worker lives in public-dev/, and `vite build` copies no public dir, so dist has no worker (CodeQL #5 should close on main's next analysis).
- From review: sign-out sets a latch, then awaits any renewal in flight before removeUser. The library's automaticSilentRenew timer is off. The accessTokenExpiring event renews through renewUser() (refresh token only), so an idle tab keeps its session.
- Note items: the R2-1 navigation test; StrictMode on signInLanding (code redeemed once); safeReturnTo maps /auth/callback and /sign-in to /; gen-api throws on a duplicate example key.
- Checks: CI and CodeQL success at 984f039, 0 open alerts on refs/pull/27/merge. Local: 24 files, 245/245 Vitest; tsc clean.
- Review: four rounds (round 4 on John's word). Every finding is dispositioned above; there was no open FIX NOW at merge. The DEFERs are on NIS-49 (A1-A4), NIS-28 (the public dir) and NIS-26 (the Entra refresh token).
- Size: planned S -> actual 35 code / 22 comment / 152 test (card-size.mjs, origin/main...HEAD).
- Plan drift on the record: the plan kept the library timer and listed its overlap under NOT DOING. Review rounds 2 and 3 turned it off and added the latch and the pre-expiry renewal, all inside the S band.
<!-- SECTION:NOTES:END -->
