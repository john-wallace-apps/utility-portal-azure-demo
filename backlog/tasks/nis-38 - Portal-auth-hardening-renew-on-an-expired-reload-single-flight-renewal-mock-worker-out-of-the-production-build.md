---
id: NIS-38
title: >-
  Portal auth hardening: renew on an expired reload, single-flight renewal, mock
  worker out of the production build
status: In Progress
assignee:
  - ui
created_date: '2026-12-05 17:39'
updated_date: '2026-12-06 05:09'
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
- [ ] #1 Expired-but-refreshable reload stays signed in (test; guard proven by deletion)
- [ ] #2 Parallel 401s trigger one renew (test)
- [ ] #3 vite build output has no mockServiceWorker.js; dev mocks still work
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Added from NIS-8 review round 2 (2026-12-05)
- **R2-1:** no test covers the `read.user !== null ||` half of `useSession`'s user condition. Deleting it leaves all 87 tests green, but a signed-in user would flash the loading screen on every navigation. Add a test that the heading stays on screen across a client-side navigation (about 10 lines).
- **Pre-existing:** after the access token expires, an earlier "signed in" reading still counts on the next page until the effect re-reads the user. The server still refuses the calls (401, then renew, then sign-in), so this is a flash of a page shell, not a bypass. Fold it into F3's renewal work.
- **Nit:** wrap `routing/signInLanding.test.tsx` in `<StrictMode>`, as main.tsx is, so the callback's double effect is exercised.
- **Nit:** make `safeReturnTo` map `/auth/callback` and `/sign-in` to `/`. Unreachable today (`from` is set only by guards on protected pages), but cheap.

## Added (2026-12-05), from the NIS-6 reviewer via Data
- **gen-api.mjs:64:** `collectOperations` keys 2xx examples by name alone, so two 2xx statuses or media types sharing an example name (say `default`) would overwrite each other silently in `examples[op]`. Today's spec has no such clash, and a spec change is a gated card of its own. Fix: make the generator throw on a duplicate name within an operation (about 3 lines, plus a test). If we do nothing: a future spec edit could make a mock silently serve the wrong example.
<!-- SECTION:NOTES:END -->
