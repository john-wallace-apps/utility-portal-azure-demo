---
id: NIS-38
title: >-
  Portal auth hardening: renew on an expired reload, single-flight renewal, mock
  worker out of the production build
status: UI
assignee:
  - ui
created_date: '2026-12-05 17:39'
updated_date: '2026-12-05 17:40'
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
