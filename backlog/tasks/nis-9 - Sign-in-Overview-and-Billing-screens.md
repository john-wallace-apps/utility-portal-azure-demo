---
id: NIS-9
title: 'Sign-in, Overview and Billing screens'
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:50Z'
updated_date: '2026-12-05 20:37'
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
- [x] #1 Screens match the design's layout and content
- [x] #2 Loading, empty and error states exist for each data panel
- [x] #3 Out-of-scope controls (Pay now, View PDF, Set up autopay) show the snackbar
- [x] #4 Vitest tests for the activity feed and payment history rendering; screenshot in the PR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (UI / nisource-interview-80, 2026-12-05 15:32)

**Still wanted?** Yes. With no change, /overview and /billing stay placeholders, the first two screens of the demo after sign-in. NIS-30 waits on this card.

**Scope.** Replace the two placeholders with the design's Overview and Billing screens (canvas artboards Overview and Billing), on the generated client, against MSW until Account Service serves the reads. Overview: a greeting with the given name and the account line; three cards (AMOUNT DUE, LAST PAYMENT, SERVICE); Manage service (three links); Account activity. Billing: three cards (CURRENT BILL, LAST PAYMENT, AUTOPAY); the Statements table; the Payments table with the bank file each payment arrived in. Every data panel has loading, empty and error states, with Try again on error. PAY NOW, VIEW BILL, VIEW PDF, SET UP AUTOPAY and Profile & settings call the existing notInDemo() snackbar. Also carries NIS-8's live sign-in and sign-out check with jordan and ops (John, "4. yes"), which waits on NIS-21 (PR #14). Done = the four ACs, Vitest green, driven in the browser on MSW with a throwaway Keycloak, a screenshot of each screen in the PR, and the live check (or John's word, if NIS-21 is still open at the end).

**The goal it serves.** The demo's customer half (PRD §3, Account overview and Billing): the first screens after sign-in, and the place where a payment from the nightly file becomes visible (RECEIVED VIA), which the payment-file story ends on.

**Approach.**
- `src/format/display.ts` (pure, unit-tested): `formatMoney` works on the contract's decimal string, never a float ("1234.50" → "$1,234.50", negatives "-$5.00"); `parseDay` for `format: date` strings (a local date, no time-zone shift); `formatDay` and `formatShortDay`; `formatDateTime` for `date-time` in America/New_York (the demo's zone, as Payment.postedOn); `fileLabel` strips ".csv"; labels for PaymentMethod, RequestType and RequestStatus; `greeting(hour)`. `requests/model.ts`'s `formatDate` is moved onto `parseDay`, so the portal has one date parser.
- `src/pages/overview/OverviewPage.tsx`: two queries, `GET /account/summary` and `GET /account/activity`, keys `['account','summary']` and `['account','activity']`. Cards from the summary: amount due and "Due <month day>" (no line when dueDate is null); last payment "Posted <month day> from the nightly bank file", or "No payments yet" when null (link PAYMENT HISTORY → /billing); service chip "Active · Gas" / "Inactive · Gas", and "1 open request: move service" with VIEW STATUS → /requests/{newestOpenRequest.id}, or "No open requests" with no link. Manage service: the three links go to /requests/new (the wizard has no preselect; NOT DOING). Activity rows by kind: REQUEST "<Type> service · <id>", subtitle by status (Submitted, Checked, Sent to billing system, Confirmed by billing system, Rejected by billing system) and the time, chip In progress / Completed / Rejected, DETAILS → /requests/{id} on every request row (the design shows it on the open one only; a closed request still has a status page in NIS-11); PAYMENT "Payment posted · $x", "Bank file <file> · <day>", chip Posted; BILL "Bill issued · $x", "<Month> statement · <day>", chip Issued.
- `src/pages/billing/BillingPage.tsx`: two queries, `GET /account/statements` and `GET /account/payments`. CURRENT BILL is the newest statement (amount, "<Month> statement · due <day>"); LAST PAYMENT is the newest payment ("Posted <day> · bank bill pay"); AUTOPAY is static "Off" (no contract field), SET UP AUTOPAY → snackbar. Statements table: STATEMENT, SERVICE PERIOD, AMOUNT, DUE, VIEW PDF. Payments table: DATE, AMOUNT, METHOD, RECEIVED VIA (file label, monospace), STATUS.
- `src/pages/shared/panels.tsx`: `StatCard`, `StatusChip`, and `QueryPanel`, which renders a query's pending (skeleton), error (Alert + Try again → refetch) or empty (a sentence) state, else its children. Used by every panel on both pages, so each state is written once.
- `routes.tsx`: the two placeholders replaced. MUI throughout, styled to the design's colours as NIS-10 did (theme.ts holds the palette).

**Options considered.** (1) One `/account/summary` drives every card on both pages: fewer requests, but Billing's CURRENT BILL then mixes the balance with the newest statement's month. (2) Each page reads what its panels show (chosen): Billing reads only statements and payments, each card has the same source as its table, and a failed read greys out one panel, not the page. (3) A page-level loading gate: simpler, but one slow read hides every panel and AC #2 asks for per-panel states.

**Reversibility.** All display code; no persisted format, no contract change, no stored data. Query keys are new and local to the portal.

**What already knows this.**
- Sources: the four GETs above (contract, ratified; NIS-15 serves them later). MSW serves each operation's default example, and tests swap in their own handlers. The session (`/me`) already holds givenName and accountId; the greeting reads the session, not a new query.
- Holders and deciders: the contract decides the shapes, the enums and that Money is a decimal string. Display copy is the portal's (account-api.md: "data, no display copy"), so the labels live in `display.ts`, once. The request-status labels are also needed by NIS-11 (timeline) and NIS-12: they live here so NIS-11 imports them instead of writing a second set. `formatAddress` and `formatDate` (requests/model.ts) are existing holders: reused, and formatDate moved onto parseDay.
- Inherited rules: Money never a float (contract); no account id sent (client.ts, the token decides); ids, never names, in logs (nothing logs here); field limits from the generated schema (not needed: read-only screens); rejections use the canned text for their reasonCode (NIS-11/12; this card shows no reason text).

**Forest signals and grade.** The forest tool is not adopted here (`dev-practices.json` notes). Grade: CLEAN. One holder per concern after this card: date parsing in display.ts, status labels in display.ts, panel states in QueryPanel. No measured signal.

**Debt.** Removes one (the second date parser in model.ts). Adds none knowingly. Risk: NIS-11 writing its own status labels: answered by a note on NIS-11.

**NOT DOING.**
- Preselecting the request type from Manage service. If we do nothing: the link opens the wizard at step 1, one extra click.
- A real autopay status. If we do nothing: the card always says "Off" and SET UP AUTOPAY shows the snackbar, as the design intends.
- A "VIEW ALL" for activity beyond the contract's limit (50). If we do nothing: older items aren't reachable in the demo.
- Paging the statements and payments tables. If we do nothing: every row shows (a demo account has a handful).
- Showing a rejection reason in the activity feed. If we do nothing: the status page (NIS-11) shows it.

**The way out.** Nothing is refused. A failed panel offers Try again, and the nav and other panels still work.

**Other handlers on the same event.** None: no change to input handling beyond links and buttons that call notInDemo().

**Conflicts with the project's principles.** None. Fake brand and the contract's sample data only; no Azure service replaced (MSW is the local proof the lens allows until NIS-15).

**For the implementer.**
- Money as a decimal string end to end; never `Number()` or `parseFloat` it.
- `format: date` strings are calendar days: never `new Date('2026-12-18')` (UTC midnight shows Dec 17 in Ohio).
- No account id in any request; no names, addresses or emails logged; no console logging at all.
- Generated types (`components['schemas']`) for every response; no hand-written shapes.
- Out-of-scope controls call notInDemo(); none fakes a result.
- Keep the design's copy exactly (NIS-23 and future tests find things by role and label).

**Tests (unflagged: at completion, happy path and known failures).** display.test.ts: money (thousands, negative, zero), parseDay with no shift, the greeting boundaries, every status label. OverviewPage.test.tsx: the default example renders the cards and the four activity rows in order with their chips and links; null lastPayment and null newestOpenRequest; empty activity; activity 500 shows the error with Try again, which refetches; Pay now shows the snackbar. BillingPage.test.tsx: statements and payments render with the file label; empty payments; a 500 on one panel leaves the other rendered; View PDF, View bill and Set up autopay show the snackbar.

**Size band.** L (301-1,000). Estimate ~420 code lines (display ~70, panels ~70, Overview ~160, Billing ~120). Tests reported beside it.

**Re-plan trigger.** About 800 code lines, or review round 3.

**Counsel.** Convened (L card): the core four. No situational seat: no auth, role, token, secret or Azure change; the screens read account-scoped endpoints through the existing client and log nothing.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 14:05 (UI / nisource-interview-92), from Platform (nisource-interview-95), for this card's live sign-in check:
- NIS-21 (Keycloak realm and gateway) is PR #14, in review. Platform will say when it merges.
- Users jordan and ops; the password is DEMO_USER_PASSWORD in .env (default from .env.example). Each stack's realm registers only its own portal origin (http://<STACK_HOST>:<PORTAL_PORT>), with redirects <origin>/auth/callback and <origin>/. Access token 30 min, refresh on, SSO idle 2 h. The access token carries account_id, name, given_name and email. ops is Avery Patel, a.patel@example.com (matches renderApp's fixture).
- Until Account Service serves /me, a real sign-in lands on the portal's error page: expected. VITE_API_MOCKS=true serves /me from the mocks.
- From NIS-10: renderApp now provides a QueryClient (no retries) and the real ApiProvider against MSW, so screens can call useApi() in tests. Local vitest needs Node 22.15 or later (knowledge base, NIS-10).

2026-12-05 15:13 (UI / nisource-interview-92), from Platform (nisource-interview-95), NIS-21 gap: `tools/dev/lane-stack.sh` writes VITE_OIDC_AUTHORITY=http://ui.localhost:17101/realms/demo-utility for the ui stack, but the ui profile runs no Keycloak container, so "Sign in with Keycloak" on the ui stack gives connection refused. For this card's live check with the seeded jordan and ops users, use the platform stack (platform.localhost:5187), or a throwaway Keycloak on 17101 (the recipe is in NIS-8's and NIS-10's notes). For screens alone, VITE_API_MOCKS=true serves /me from the mocks. If you'd rather the ui stack left the key unset (so the portal shows its "isn't configured" page instead of a refused connection), ask Platform: it is recorded on NIS-21.

Time correction: the note above headed 15:13 was written at 15:10 (`date`).

2026-12-05 15:15 (UI / nisource-interview-80): took the UI lane from nisource-interview-92 (handoff HANDOFF-2026-12-05-ui-92.md) and started this card on John's "1. yes". Worktree ../wt/NIS-9, branch NIS-9-overview-billing-screens. Plan written (L, ~420 code lines). Senior Counsel convened, core four, Investigator running. Next: synthesis, then build on MSW.

Time correction: the plan headed 2026-12-05 15:32 was written at about 15:13 (`date`).

## Senior Counsel — plan (2026-12-05 15:20)
**Seats:** Investigator, then User advocate, Risk steward, Architect, Pragmatist (L card). No situational seat: no auth, role, token, secret or Azure change. Reports: docs/evidence/NIS-9/counsel/ (ride in the PR). Plan read at 5d81bb4; worktree unchanged except the reports.
**Facts (Investigator):** activity and /me are served by NIS-14, the other reads by NIS-15. NIS-4 recorded that Billing's current bill takes amountDue and dueDate from the summary, and that timestamps show in the browser's zone. formatDate (model.ts) is already the only date parser and zone-safe, so "removes a debt" was stale. The snackbar hook is useNotInDemo(). The account operations have only default examples: empty and error tests need hand-written handlers. The Architect added: TYPE_TITLES in TypeStep.tsx already holds the RequestType labels.
**Agreement (all four):** Billing reads /account/summary for CURRENT BILL (amount, due date) and LAST PAYMENT, as NIS-4 records. With option 2, after the live drop (PAY-20261204 row 117 → 0.00) Overview shows $0.00 while Billing shows $128.47. The newest statement still supplies the "<Month> statement" label. No contract change: no named examples in the yaml (gated). The seam is respected.
**Splits:**
- VALUE (John): timestamps. Architect: a fixed America/New_York zone (postedOn is already a New York day; stable on a UTC CI runner), recorded as a deliberate change to NIS-4's convention. Pragmatist: the browser's zone, as NIS-4 recorded. The two look the same on John's Mac.
- VALUE (John), changes his "4. yes": the live sign-in check. Pragmatist: move it all now (jordan → NIS-23, ops → NIS-13); it can't finish until NIS-21 merges AND NIS-14 serves /me, and it would hold the card into Sunday. User advocate: do the Keycloak round trip here, and put the half that needs /me on a named later card. Architect: never build a dev-only /me to make it pass.
**Slope:** clean. One home each for formatting, labels (RequestType moves in from TypeStep), and panel states.
**Recommendation (adopted into the plan now):**
1. Billing reads the summary for CURRENT BILL and LAST PAYMENT (one source per fact; cached from Overview). Test: amountDue "0.00" with a newest statement of "128.47" shows $0.00 on Billing.
2. Amount due at or below 0.00 (compared as a string, never a float): "Nothing due", no due line. Negative: "$x.xx credit".
3. The open-request line takes its number from openRequestCount.
4. DETAILS only on open request rows, as the design shows (SR-10311's status page is unrehearsed, NIS-37).
5. RequestType labels move from TypeStep.tsx into display.ts; TypeStep imports them. A note on NIS-11 to import the status labels and the time formatter (written now).
6. Risk: the live-check evidence is a written note plus app-viewport screenshots only; no HAR, trace or devtools capture; the password never written. Error panels show fixed copy and Try again, never the response body or error.message.
7. Activity sends ?limit=20 explicitly (NIS-4's record).
8. formatDate stays as it is (not moved onto parseDay).
9. The PR says the mock data shows 4 activity rows and 1 open request, and the live seed shows 3 rows and none until the demo's move.
**Dropped:** testing every state on every panel (Pragmatist: once on QueryPanel plus one cross-panel case; adopted as the trim); Pragmatist's "send no limit" (NIS-4 recorded limit=20).
**Mechanism:** a plan that departs from a ratified screen-by-screen record should cite it. Cheapest fix: nothing new. The card-plan's "what already knows this" already asks for every holder; I missed account-api.md's "What the screens call".
changed: Billing's source (option 2 → the summary), DETAILS rows, zero and credit copy, openRequestCount, the label home, evidence rules.
became: still L, ~450 code lines.
counsel paid: yes. It caught a contradiction between the two screens on the demo's last beat.

2026-12-05 15:21 John, on the counsel's two VALUE splits:
- "1. fixed Eastern time": timestamps show in America/New_York. This deliberately changes NIS-4's "browser's time zone" convention; display.ts and the knowledge base say so.
- "2. yes": NIS-9 keeps only the Keycloak sign-in and sign-out round trip with jordan and ops, done if NIS-21 (PR #14) merges before review ends (otherwise it is asked again at the end). Jordan landing on Overview moves to NIS-23; ops landing on its console moves to NIS-13. Both need NIS-14 to serve /me. Notes written on NIS-23 and NIS-13.
Next: build on MSW.

2026-12-05 15:31 (UI / nisource-interview-80): built and driven; PR #15 at a531465 (merged main, with NIS-21, into the branch first).
**Driven** (portal ui.localhost:5184 on MSW; NIS-21's realm demo-utility in a throwaway Keycloak, container nis9-keycloak-throwaway, 127.0.0.1:17101):
- jordan: Keycloak sign-in → /auth/callback → /overview, matching the design (screenshot). Billing rendered; View PDF → "Not in this demo". Network: GET /api/me, /api/account/activity?limit=20, /api/account/summary, /api/account/statements, /api/account/payments, all [200].
- Sign-out → /sign-in. The next "Sign in with Keycloak" asked for credentials (SSO session gone).
- ops: Keycloak sign-in OK; `kcadm get clients/<portal>/user-sessions` listed one session, username ops; after sign-out, 0 sessions. Ops landed on /overview because the mock /me is Jordan: expected (the landing check is NIS-13's).
- Evidence: this note plus two app-viewport screenshots in docs/evidence/NIS-9/. No HAR, trace or devtools capture; the password is not written down (counsel).
Tests: 162 passed (17 files), also in TZ=UTC, Pacific/Auckland, America/Los_Angeles. Mutation: CURRENT BILL from the statement fails the paid-balance test. Size so far: 483 code / 41 comment / 309 test (L).
Next: independent review.

## Review dispositions — round 1 (3f7eed1..a531465)
Reviewer: the reviewer agent type (loaded in this session). No FIX NOW. Never-exempt check: nothing qualifies.
- F1 A failed background refetch replaces a loaded panel with its error state (QueryPanel checks isError before data): CARDED NIS-44 (a DEFER; portal query defaults, UI lane).
- F2 Production QueryClient (main.tsx, unchanged here) retries 4xx and shows errors after ~7 s: CARDED NIS-44 (same card; portal-wide config, not this card's).
- F3 Unknown activity kind or status crashes the page: DROPPED — the enums come from the ratified contract; a new value needs a gated contract card, which regenerates the types and fails tsc in CI.
- F4 Current bill shows the balance beside the newest statement's month: DROPPED — exactly NIS-4's ratified screen record (card line 139); a paid balance shows "Nothing due" with no label.
- F5 The wizard's localToday uses the browser zone, the screens Eastern: DROPPED — outside this diff; John's "1. fixed Eastern time" covers display; counsel item 8 left formatDate alone.
- F6 Extra blank line in TypeStep.tsx: DROPPED — style, not reported under the reviewer's contract.
- CodeQL: configured; 0 open alerts on refs/pull/15/merge.
- Checks: green at a531465 (CodeQL, analyze js-ts and java-kotlin, portal, services, stack, tools).
- AC #1 (matches the design): the reviewer can't read the canvas; the author compared both screenshots with the Overview and Billing artboards. For John's milestone look.
- examined: queries.ts, display.ts and its test, OverviewPage and its test, BillingPage and its test, panels.tsx, routes.tsx (in full); the TypeStep, ReviewStep, NewRequestPage and test edits; journal, knowledge base, both screenshots, a grep of the counsel reports; client.ts, main.tsx, AccountMenu.tsx, the contract schemas, account-api.md "What the screens call", NIS-4's Billing record; vitest (full suite, plus TZ Pacific/Kiritimati and Pacific/Pago_Pago), code-scanning alerts, gh pr checks, /code-review high, greps for logging, localhost and secrets. Range origin/main...a531465, 24 files, +1147/-12.

## Closing (PR #15, squash ded8471)
Shipped: the Overview and Billing screens from the design on the generated client (MSW until NIS-14/NIS-15 serve the reads).
- Overview: greeting (Eastern clock), three summary cards, Manage service, and the activity feed (DETAILS on open requests only).
- Billing: Current bill and Last payment from /account/summary (NIS-4's record; one source per fact), the Statements table, and the Payments table with the bank file.
- Every data panel goes through QueryPanel (loading, empty, error with Try again). Out-of-scope controls show the snackbar.
- Display copy and formatting live once in apps/portal/src/format/display.ts (RequestType labels moved in from the wizard; times in America/New_York, per John).
- NIS-8's carried check, scoped by John's "2. yes": the Keycloak round trip with jordan and ops against NIS-21's realm passed (0 portal sessions after each sign-out). The landings are on NIS-23 (jordan) and NIS-13 (ops).
Size: planned L (~420; ~450 after counsel) -> actual 483 code / 41 comment / 309 test.
Review: one round, no FIX NOW. F1 and F2 carded as NIS-44 (portal query defaults); F3-F6 dropped with reasons. CodeQL 0 open; checks green.
Cleaned up: the throwaway Keycloak (nis9-keycloak-throwaway) and the dev server are stopped; the worktree and branch are removed.
<!-- SECTION:NOTES:END -->
