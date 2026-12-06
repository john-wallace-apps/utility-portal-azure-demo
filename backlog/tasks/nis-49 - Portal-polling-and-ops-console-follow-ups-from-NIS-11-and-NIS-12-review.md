---
id: NIS-49
title: Portal polling and ops-console follow-ups from NIS-11 and NIS-12 review
status: Done
assignee:
  - ui
created_date: '2026-12-06 02:33'
updated_date: '2026-12-06 16:02'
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
- [x] #1 Each item above is fixed or explicitly dropped with a reason on the card
- [x] #2 Tests cover the polling stops and the in-flight dialog guard
- [x] #3 Live ops landing check: Avery (ops) signs in through Keycloak against the real /me and lands on /ops/payment-files; app-viewport screenshots and a written note only (no HAR, trace or devtools capture)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Still wanted?** Yes: the items are cheap, several touch the demo path (the ops queue, the status page, the sign-in edge cases), and AC #3 is the one live check the ops console still owes NIS-9.

**Risk flag: now FLAGGED.** The card said unflagged, but the four auth items added from NIS-38 (A1-A4) change oidcClient.ts. Those get tests first and guards proven by deletion. The display and polling items stay to the unflagged bar, except where AC #2 asks for tests.

**Scope, item by item** (each FIXED or DROPPED with a reason; AC #1):
Polling
- P1 status page: stop on a permanent 4xx (401, 403, 404) even with a request on screen. A shared `isPermanent(error)` (ApiError, status 401/403/404) in requests/queries.ts; `pollInterval` returns false on it.
- P2 status page: back off on a long-open request. After 100 polls (about 5 min, `query.state.dataUpdateCount`) poll every 30 s; never stop while open, since Mock CIS may still decide. Pure function, unit-tested.
- P3 ops queue: `refetchInterval` stops on a permanent 4xx, through the same `isPermanent`. A transient error keeps polling.
Ops console
- O1 reject dialog: while pending, Cancel is disabled and onClose ignores Escape and backdrop. Test.
- O2 auto-confirm: while a save is pending, the switch and field are disabled, and `edit()` does nothing (no save.reset()). Test.
- O3 guard.test: replace the 50 ms `settle()` with a positive wait: wait for the screen's heading, then for MSW to go quiet (no request in flight). The no-/ops-request check then cannot pass before requests start. NIS-13 F4 is moot with it.
Wording
- W1 timeline: "Confirmed · email sent" becomes "Confirmed · we'll email you" (it reflects notifyEmail, not a sent email). Test updated.
- W2 final bill: MAIL with no address shows "By mail" (address not given), not "By email". It is unreachable (the contract 422s), but now explicit and true.
NIS-13 follow-ups
- F1 a tile note "older file below" when the quarantine panel shows a different run than the tiles.
- F2 a REJECTED newest run shows dashes in LAST RUN and ROWS POSTED. Test.
- F3 `quarantined == null`. F5 display.ts comment points at quarantineReasons.test.ts. F6 the snackbar test clicks Download. F7 the knowledge-base code span.
Auth (from NIS-38; flagged)
- A1 `signinSilent({ silentRequestTimeoutInSeconds: 10 })` in renewUser(). Test: the argument is passed.
- A2 renewUser() returns null at once when no stored user holds a refresh token (no iframe fallback). Test.
- A3 the expiring handler renews at most once per access token: remember the access token last tried, and skip if the same. This stops the 1 s re-arm loop on failure. Test with repeated events: one signinSilent.
- A4 `signIn()` does nothing while signing out. Test.
Live check
- AC #3: Avery (ops) signs in through Keycloak against the real /me and lands on /ops/payment-files. This needs the UI lane stack (Keycloak plus account-service). The Coordinator asked to be told before any lane stack goes up, so I'll ask it first. Evidence: app-viewport screenshots and a written note only.

**What already knows this.** Permanent-error rules: today only pollInterval (`data === undefined && error`); after this card, one `isPermanent` that both polls use. Renewal: only oidcClient.ts's renewUser() (NIS-38). Timeline labels: timeline.ts. Tile rules: PaymentRunsPage.tsx.

**Forest signals and grade.** No forest tool here. Inventory: each concern has one holder after the card. Grade CLEAN.

**Debt.** Removes: a timing-based guard test (vacuous-pass risk), duplicated polling logic, four NIS-38 auth gaps. Adds none.

**NOT DOING.** A proactive renewal when the IdP is unreachable for a long time. If we do nothing: after A3, one failed attempt per token, then the 401 path sends the user to sign-in, as designed.

**The way out.** P1/P3 stop polling, and QueryPanel's error state keeps its Retry. O1: Cancel returns once the reject settles, success or failure.

**Other handlers on the same event.** O1 changes Dialog onClose (Escape, backdrop) and Cancel's click. While pending, the Reject button is already disabled. No other handler.

**For the implementer.** The auth items are flagged: tests first, prove by deletion, no token logging. Stay in apps/portal/. No contract changes (W2 is display only). AC #3 screenshots: the app viewport only, no HAR or devtools capture.

**Size band.** S at its top to low M (about 70-120 code lines). Counsel: not convened unless the code passes 100 lines, then it is an M card and I stop to convene it.

**Re-plan trigger.** Past about 200 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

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

2026-12-06 10:15 ET (UI / nisource-interview-59): Built every item on the plan, 67 code lines (S, so no counsel). PR #35 at 6b09034. 261/261 Vitest, tsc clean. Guards proven by deletion: A1-A4, P1, P2, O1 (the Escape/backdrop guard needed focus inside the dialog before its proof was real; Cancel disabled), O2, O3 (settle emptied fails 2 control tests). Reviewer round 1 running. AC #3: bringing up the main stack from the NIS-49 worktree (no Coordinator is live; Docker at about 1.1 of 6 GB, no NiSource stack up). It comes down after the screenshots.

2026-12-06 10:18 ET (UI / nisource-interview-59): AC #3 blocked: `lane-stack.sh up main` failed. account-service is unhealthy: "FATAL: password authentication failed for user account_svc". The upd-main volumes date from 2026-12-05 01:29 ET, before the account_svc login; initdb's 01-roles.sh runs only on an empty volume, and its header says to remove that volume once. Stopped the containers I started (`down main`) and kept the volumes. Waiting on John: may I run `lane-stack.sh down main --wipe` (deletes the main stack's local postgres, kafka, azurite and sftp volumes) and bring it up again for AC #3?

## Review dispositions — round 1 (f9f3973..6b09034)
Reviewer: the `reviewer` agent type. Verdict: 3 FIX NOW, none never-exempt.
- F1 (A1 not met: the 10 s timeout covered only the token POST; the discovery fetch before it, the first renewal after a reload, was unbounded, so sign-out could still hang): FIXED. `requestTimeoutInSeconds: RENEW_TIMEOUT_S` added to the UserManager settings, with a test asserting it. The test failed first; deleting the line fails it again. The reviewer's real-library probe: unbounded at head, 47/47 with the setting.
- F2 (AC #3 not done at this head): OPEN. Blocked on the main stack's stale volume (see the note above); waiting on John. No code, so no review round needed for it.
- F3 (no test that the ops queue's polling stops; reverting the wiring left 261/261 green): FIXED. WorkQueuePage tests watch 3.5 s after a first failure: a 403 gives 0 more GETs, and a 503 (the control) gives at least 1. Reverting the wiring to `refetchInterval: POLL_MS` fails the 403 test.
- F4 (`signingOut` never resets, so after a failed signoutRedirect, Sign in is a silent no-op until reload): GAP. If we do nothing: rarely, after a failed sign-out (IdP down), Sign in does nothing until a reload; no security impact.
- F5 (P2 counts dataUpdateCount, which survives a revisit within gcTime and counts focus refetches; the wiring is untested): GAP. If we do nothing: a long demo's status page may poll every 30 s, so a confirmation shows up to 30 s late; a refresh fixes it.
- F6 (pressing Enter in Delay disables the focused field, so focus drops to the body): GAP. If we do nothing: a keyboard user on the ops screen loses their tab position after saving.
- F7 (the done step's future tense): DROPPED. The reviewer's reason: the card proposed the wording, and it misleads no one.
- F8 (a rejected tile shows no time): DROPPED. The reviewer's reason: the plan asked for dashes, and the time is in the table below.
- CodeQL: [] open on refs/pull/35/merge. analyze (javascript-typescript) passed; java-kotlin pending when read.
- examined: the full diff (19 files); oidcClient.ts, useSession.ts, SignInPage.tsx, api/client.ts callers, PaymentRunsPage.tsx, RequestStatusPage.test.tsx, the generated schema.ts (FinalBill), the oidc-client-ts 3.5.0 dist (signinSilent, exchangeRefreshToken, getMetadata, fetchWithTimeout); reviewer.md, code-review.md, card-review.md, nis-implement §3, the card. Commands: gh pr view, gh pr checks, the CodeQL API, git diff, vitest 261/261, tsc, guard deletions and probes in the scratch clone nis49, /code-review high.

## Review dispositions — round 2 (6b09034..2844aa8)
Verdict: no new FIX NOW, none never-exempt. Round 1 F1 and F3 confirmed fixed, each proven by deletion by the reviewer. Round 1 F2 (AC #3) still OPEN and blocks the merge.
- R2-1 (`requestTimeoutInSeconds` bounds every library request, including the sign-in code exchange, not only renewal's discovery as the comment says): GAP. If we do nothing: a token exchange slower than 10 s fails sign-in once (the callback page offers Try again), and the comment understates the setting's reach.
- R2-2 (re-raise of round 1 F4, the latch): DROPPED. The reviewer's reason: same outcome as the recorded GAP, only bounded now; no security impact.
- R2-3 (a renewal after a reload can take about 20 s, discovery plus POST): DROPPED. The reviewer's reason: bounded, which is A1's ask; misleads no one.
- R2-4 (the 503 control has about 0.45 s of margin on real timers): GAP. If we do nothing: an occasional red portal CI run that a rerun clears.
- R2-5 (the A1 test checks the mock's settings, not real behaviour): DROPPED. The reviewer's reason: follows the file's pattern, and round 1 probed the real library.
- CodeQL: [] open on refs/pull/35/merge (analysis on merge a192711 covers 2844aa8). Checks green except services pending when read.
- examined: the full delta; oidcClient.ts in full; ops/queries.ts, requests/queries.ts, test/renderApp.tsx, SignInPage.tsx; every requestTimeoutInSeconds use in the oidc-client-ts dist; architecture.md:92; the process docs; the card. Commands: gh pr view and checks, the CodeQL API, git diff and log, vitest 263/263, tsc, two guard deletions in the scratch clone nis49r2, /code-review high.
2026-12-06 10:29 ET (UI / nisource-interview-59): still waiting on John for the main-stack wipe (AC #3); nothing else open.

2026-12-06 10:55 ET (UI / nisource-interview-59): John, verbatim: "yes" to wiping the main stack volumes (lane-stack.sh down main --wipe) and bringing it up for AC #3.

2026-12-06 10:59 ET (UI / nisource-interview-59): AC #3 DONE (round 1 F2 closed). Wiped the main stack (John "yes") and brought it up from the worktree at 2844aa8; all containers healthy. Avery (`ops`) signed in through Keycloak and landed on /ops/payment-files. The gateway log shows GET /api/me 200, routed to account-service by nginx. The payment runs panel shows 404 from mock-cis: its ops read APIs are NIS-17, In Progress. Evidence: docs/evidence/NIS-49/ac3-ops-landing.md plus a viewport screenshot (f521585). Stack down again, browser page closed. Round 3 review of the evidence-only delta is running; then merge.

## Review dispositions — round 3 (2844aa8..f521585, evidence only)
Verdict: clean, no FIX NOW, none never-exempt. Round 1 F2 (AC #3) CLOSED: the evidence is at this head. The reviewer checked the PNG for embedded text (none), the nginx routing and the "AP" initials against the realm.
- R3-1 (no journal entry for the AC #3 run): GAP. If we do nothing: the wipe and the NIS-17 404 are recorded on this card and in the evidence note, not the journal. I'll add the line in the UI lane's next PR.
- R3-2 (the knowledge base lacks the wipe gotcha): DROPPED. The reviewer's reason: knowledge-base.md:182 (NIS-6) already records that initdb runs only on an empty volume.
- CodeQL: [] open on refs/pull/35/merge. Checks pending when read; re-read before merge.
- examined: reviewer.md, code-review.md, card-review.md, nis-implement §3, the card, the evidence note and PNG (viewed plus `strings`), the nginx template, the realm json, .env.example, the knowledge base and journal (grep). Commands: gh pr view and checks, the CodeQL API, git diff/log/status, vitest 263/263, tsc --noEmit, /code-review high.

## Done (2026-12-06 11:02 ET, UI / nisource-interview-59)Shipped in PR #35, squash 6475091, merged pinned to the reviewed head f521585.
- Every item FIXED (AC #1):
  - polling: P1, P2, P3;
  - ops: O1, O2, O3 (NIS-13 F4 is moot, since settle() was replaced);
  - wording: W1, W2;
  - NIS-13 follow-ups: F1, F2, F3, F5, F6, F7;
  - auth: A1 (plus the discovery-fetch timeout from review), A2, A3, A4.
  None dropped.
- AC #2: tests cover the status page's and the queue's polling stops (unit and page level, with a 503 control) and the in-flight dialog guard. All guards proven by deletion.
- AC #3: Avery signed in through Keycloak against the real /me and landed on /ops/payment-files (docs/evidence/NIS-49).
- Checks: CI and CodeQL success at f521585, 0 open alerts. Local: 25 files, 263/263 Vitest; tsc clean.
- Review: three rounds. Round 1 had 3 FIX NOW, all closed; rounds 2 and 3 were clean. GAPs on the card: the latch after a failed sign-out (R1 F4), the P2 counter (R1 F5), focus after saving (R1 F6), the timeout comment's scope (R2-1), the 503 control's margin (R2-4), the AC #3 journal line (R3-1).
- Size: planned S to low M -> actual 68 code / 29 comment / 215 test (card-size.mjs, origin/main...HEAD).
<!-- SECTION:NOTES:END -->
