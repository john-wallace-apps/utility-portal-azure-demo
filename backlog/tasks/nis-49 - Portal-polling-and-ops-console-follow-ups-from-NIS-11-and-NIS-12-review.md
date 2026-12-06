---
id: NIS-49
title: Portal polling and ops-console follow-ups from NIS-11 and NIS-12 review
status: In Progress
assignee:
  - ui
created_date: '2026-12-06 02:33'
updated_date: '2026-12-06 15:06'
labels:
  - sun
dependencies:
  - NIS-14
ordinal: 20000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: UI. Risk flag: unflagged (display and polling; no auth or customer-data path changes). Counsel: no (S card or no trigger). Plan on this card before code.

Small fixes recorded as GAPs on NIS-11 (request status page), NIS-44 (portal query defaults) and NIS-12 (ops work queue), plus four nits Data routed from NIS-19's review. John, 2026-12-05: "2. yes" (card them as one follow-up behind NIS-13 and NIS-38).

Polling:
- Status page: stop polling after a permanent 4xx (401/403/404) even with a request on screen (NIS-11 GAP; Data nit 1).
- Status page: cap or back off polling on a long-open request (Data nit 2).
- Ops queue: stop polling when the first load failed with a 4xx, using the status page's pollInterval pattern (NIS-12 F3).

Ops console:
- Reject dialog: disable Cancel and ignore Escape and backdrop while the reject is in flight (NIS-12 R2-1).
- Auto-confirm: no save.reset() or input edits while a save is in flight (NIS-12 R2-2).
- Guard test: replace the fixed 50 ms settle with a positive wait, so the no-/ops-request check cannot pass vacuously (NIS-12 F2).

Wording:
- Timeline "Confirmed · email sent" reflects notifyEmail, not a sent email: reword, for example "we'll email you" (Data nit 3).
- Final bill: the "By email" fallback for MAIL with no address (unreachable, since the contract 422s; make it explicit) (Data nit 4).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Each item above is fixed or explicitly dropped with a reason on the card
- [ ] #2 Tests cover the polling stops and the in-flight dialog guard
- [ ] #3 Live ops landing check: Avery (ops) signs in through Keycloak against the real /me and lands on /ops/payment-files; app-viewport screenshots and a written note only (no HAR, trace or devtools capture)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
Added from NIS-13 (ops payment file runs) review round 1, all GAPs:
- F1: the tiles and the quarantine panel can name different files; add a tile note such as "older file below".
- F2: a REJECTED newest run should show dashes in LAST RUN and ROWS POSTED (the NIS-13 plan said so). Add a test.
- F3: change `quarantined === null` to `== null` in the QUARANTINED tile.
- F4: add a trailing settle to the pinned ops-admin control (moot once settle() is replaced).
- F5: display.ts's comment should point at quarantineReasons.test.ts.
- F6: click Download in the snackbar test.
- F7: fix the knowledge-base code span for the row pattern (double backticks).

2026-12-05 21:56 ET (UI / nisource-interview-e2): John, "1. yes": the live ops landing check moves here from NIS-13, with a dependency on NIS-14 (/me). Carried from NIS-9 (John "2. yes"): Avery signs in through Keycloak and lands on the ops console. NIS-13 evidence so far: the unit redirect test, and a Keycloak sign-in with only /me patched that landed on /ops/payment-files.

2026-12-06 00:33 ET (UI / nisource-interview-59): Added from NIS-38 (portal auth hardening) review round 2, both GAPs:
- A1: `renewUser()` in oidcClient.ts calls `signinSilent()` with no timeout, so the fetch is unbounded, and `signOut()` (which awaits a renewal in flight) can hang on a stalled IdP. Fix: `signinSilent({ silentRequestTimeoutInSeconds: 10 })` plus a test. If we do nothing: rarely, Sign out does nothing until the browser gives up.
- A2: `renew()` with no stored user falls back to the iframe silent sign-in on /auth/callback (silent_redirect_uri defaults to redirect_uri), with prompt=none. Fix: return false at once when no user with a refresh token is stored, plus a test. If we do nothing: a hidden callback iframe loads before the redirect to sign-in.

2026-12-06 01:32 ET (UI / nisource-interview-59): Two more from NIS-38 review round 4, both DEFERs:
- A3: the accessTokenExpiring handler in oidcClient.ts calls getUser(), which re-arms the library's expiring timer at 1 s, so a FAILING renewal retries about once a second in the token's last minute (61 calls in a real-library test). Fix: remember the access token already tried (or read the user without re-arming), plus a real-library test. If we do nothing: about 60 failed refresh calls per tab in one minute when a refresh token is dead.
- A4: a 401 during sign-out makes renew() false, and api/client.ts calls signIn(), racing signoutRedirect. Fix: signIn() does nothing while signing out (1 line, plus a test). If we do nothing: rarely, Sign out appears to do nothing.
<!-- SECTION:NOTES:END -->
