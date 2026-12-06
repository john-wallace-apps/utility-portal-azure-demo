---
id: NIS-12
title: 'Ops console: Mock CIS work queue with confirm, reject and auto-confirm'
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 02:11'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

A new screen (not in the design; follow its ops look): the pending work-queue items with type, account, submitted time and details; Confirm; Reject with a reason code and customer-facing text; the auto-confirm switch and delay. Refreshes every 3 s.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Confirm and reject call the ops endpoints and the row leaves the pending list
- [x] #2 Reject requires a reason
- [x] #3 Auto-confirm switch reflects and changes the CIS setting
- [x] #4 Only ops-admin can reach it (covered by the shell's gating test); screenshot in the PR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan, 2026-12-05 21:05 ET (UI / nisource-interview-e2). Size L, so counsel convened: core four plus Compliance and security, because the screen is ops-admin only (never-exempt #2).

**Still wanted?** Yes. If we do nothing, the demo's move flow stalls at "waiting for confirmation": PRD "Mock CIS work-queue console", architecture "Ops clerk (or auto-confirm)". NIS-30 (prove it on Azure) is blocked on it.

**Scope.** The smallest version: replace the `/ops/work-queue` placeholder with one screen.
- A list of the PENDING work items, oldest first: request id, type, account id, submitted time (Eastern) and a one-line summary of the details. It refreshes every 3 s.
- Confirm on each row.
- Reject on each row: a dialog where the clerk picks a reason code (required). It shows the text the customer will see, read-only.
- An auto-confirm panel: a switch and a delay in seconds (0-600), read from and saved through `/ops/settings`.

Done means: AC 1-4 are checked, and the screen is driven on MSW with a screenshot in the PR. NIS-17 (the Mock CIS ops endpoints, Services) is not built yet, so this runs against the ratified contract's mocks only.

**Goal it serves.** The M1 demo's move flow end to end (Azure hands-on is goal one; NIS-30 needs this screen).

**Approach.** Everything lives in `apps/portal/` (the UI lane's paths).
- `src/ops/queries.ts`, new. `useWorkQueue()` (GET /ops/work-queue, refetchInterval 3000). `useOpsSettings()` and a PUT mutation. Confirm and reject mutations, each invalidating the queue on settle. It uses `useApi()` as `requests/queries.ts` does.
- `src/pages/ops/WorkQueuePage.tsx`, new. Panel + QueryPanel (loading, error, empty "No requests waiting.", refresh-failed notice). An MUI table holds the rows.
- `src/pages/ops/RejectDialog.tsx`, new. A select over `RejectReasonCode`, plus a read-only "The customer will see:" line. Submit stays disabled until a code is picked (AC #2).
- `src/pages/ops/AutoConfirmPanel.tsx`, new. A switch, a delay field validated from the generated `schemas.ts` limits (min 0, max 600, not copied), and Save. PUT sends both fields, because the contract's PUT replaces.
- Decision errors: a 409 AlreadyDecided (auto-confirm or another clerk got there first) or a 404 shows "This request was already decided" and refreshes the list. Any other failure shows fixed copy and leaves the row. The buttons are disabled while their call is in flight, so a double click sends one call.
- `scripts/gen-api.mjs` also reads `contracts/events/service-request.rejected.v1.schema.json` (public: the rejected event's own schema) and emits `src/api/generated/rejectReasons.ts`, a code → canned-text map taken from the schema's `allOf` if/then consts. It throws at generation if any enum code lacks a text, so the build fails rather than drifting.
- `src/format/display.ts`: a short ops label per reason code ("Address not serviceable" and so on), beside the other labels (display copy has one home).
- `routing/routes.tsx`: the route renders WorkQueuePage. The ops section, and so the guard, is unchanged.

**Options considered: what the form sends as `reasonText`** (required, 1-500, "Customer-facing" in the ratified yaml):
- A. **Chosen.** Send the code's canned text, generated from the rejected event's schema (above). One holder stays: the contract. The portal's copy is regenerated on every build, never hand-written. The clerk sees exactly what the customer will see, which also demos the "no free text" rule. Cost: gen-api reads a second contract file, and the portal bundles four public sentences that the customer already sees on the status page.
- B. A fixed ops note (for example "Rejected in the ops console"). No map in the portal, but it puts non-customer text in a field the contract calls customer-facing. That would need NIS-17 to ignore the field, which is a hidden agreement across lanes.
- C. A hand-written map in the portal. Rejected: a second hand-kept holder of the list (NIS-11 avoided exactly this).

**Reversibility.** All of it is easy. It changes no contract, no stored format and no persisted data. The settings PUT changes the Mock CIS's stored settings, but those are a demo switch and the screen sets them back.

**What already knows this.**
- Sources: GET /ops/work-queue (polled; there is no push to the portal, and the architecture has none for ops); GET/PUT /ops/settings.
- Holders and deciders: the code → text list is held by `contracts/events/service-request.rejected.v1.schema.json` and `contracts-java` RejectReasonCode. The portal reads only a generated copy of the schema's. The ops role is decided by `sections` in routes.tsx plus RequireAccess, and by the server's 403. Labels live in display.ts.
- Inherited rules: no clerk free text reaches the customer (John, NIS-5). Times in Eastern (John). The account comes from the token (it does not apply here: ops sees every account). Data states go through QueryPanel only. Portal types and mocks are generated from the contract. The internal specs never reach the portal (gen-api reads the public yaml and the public event schema only).

**Forest signals and grade.** `tools/forest/forest.py` is not adopted in this project (no `tools/forest`), so there is no measured half. Inventory: the code → text concern has two hand-kept holders (the event schema and the Java enum, both Services or contract-owned) plus one generated reader. That is under three hand-kept places. Grade CLEAN.

**Debt.** It adds a generated reader of the event schema, not a holder. It adds one more QueryPanel user (no new pattern). The guard test's "no ops screen" check keyed on the placeholder text "arrives with NIS-12"; this card replaces that with the work-queue heading and an assertion that no /ops request is sent. That removes debt rather than adding it.

**NOT DOING.**
- A live run against the real Mock CIS: NIS-17 has not landed. If we do nothing: the first real run is NIS-30's, and a contract mismatch shows up there (the risk is low, since both sides are generated from or tested against the same yaml).
- Paging and filtering by status (the endpoint has `status` and `limit`): only PENDING, default limit. If we do nothing: a queue longer than the default limit hides the tail; the demo has a handful.
- A stateful dev mock (confirm removing the row in `npx vite` with mocks). The tests prove the row leaves with a stateful MSW handler, and the drive patches fetch as NIS-11 did. If we do nothing: in mock mode, a confirmed row reappears on the next poll, which is dev-only.
- An optimistic remove: the row leaves on the refetch after the call succeeds (at most about one round trip).
- The ops landing after sign-in: NIS-13's.

**The way out.** The reject dialog has Cancel and Escape, and a 409 or 404 closes it with the notice. A failed save keeps the form's values so the clerk can try again or reload. A 403 (signed-in without the role, the server disagreeing with the token) shows QueryPanel's error with Try again, and the app bar still navigates away.

**Other handlers on the same event.** None: no change to shared input handling.

**Conflicts with principles.** The card's description says "customer-facing text" typed by the clerk, which conflicts with John's "no free text from clerks" (NIS-5). Resolved by option A; no free-text field exists.

**For the implementer.**
- Never-exempt #2: the screen stays inside the ops section. The guard test must still fail if the route moves out of it (prove by deletion). A non-ops user triggers no /ops request.
- Never-exempt #4: work items carry service addresses. Display them only; no console logging, no error text echoing a response body (QueryPanel's fixed copy).
- Generated, not hand-written: types, mocks and reason texts come from the contracts. Delay limits come from schemas.ts.
- No localhost or fixed URLs; the API base comes from config, as today.
- Fake brand only.

**Tests (flagged: role gating, and a write path to the CIS).** Vitest + RTL + MSW, written alongside the code:
- The list renders the example item. Empty, error and refresh-failed states.
- Confirm calls POST …/confirm once (a double click still sends one call), and the row leaves (stateful handler).
- Reject cannot submit without a code. It sends `{reasonCode, reasonText: <generated canned text>}`, and the row leaves.
- A 409 on confirm or reject shows the already-decided notice and refetches.
- Settings show the GET values. Toggling and saving PUTs both fields. A delay of 601 or -1 is refused with no PUT. A save failure keeps the values.
- gen-api: the reason map has every enum code, and a missing code throws.
- Guard: the existing table-driven ops tests, plus "no /ops/ request for customer and noRoles".
- Proof by deletion: move the work-queue route into the customer section and watch the guard test fail; remove the submit-disabled condition and watch the AC #2 test fail; remove the in-flight disable and watch the double-click test fail.

**Size band.** L (301-1,000 code lines). Estimate about 400: page 150, dialog 80, settings 70, queries 60, gen-api 30, labels 15.
**Re-plan trigger.** About 800 code lines, or review round 3 without converging.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Note (2026-12-05, UI / nisource-interview-2d): from NIS-5, ratified as a353805
Rejections that reach the Status page always carry the standard text for their reasonCode. John: no free text from clerks. Read docs/contracts/ (events) for the code-to-text list before planning.
For this card: the description's "Reject with a reason code and customer-facing text" no longer holds. The clerk picks a reason code only; check RejectDecision in the ratified yaml before building the form.

2026-12-05 20:37 (UI / nisource-interview-77), from NIS-11 (request status page) counsel, for planning this card:
- The ratified yaml still has `RejectDecision.reasonText` required, free text of 1-500 characters (account-api.openapi.yaml), while the rejected event pins the standard text per reasonCode. NIS-5 R2-F3 routed the difference to NIS-17 (Services): the clerk's reasonText is stored for ops only and never enters the event. The customer always sees the canned text. So this form must still send a reasonText the contract accepts. Settle in the plan whether it is pre-filled from the code's standard text or hidden, without changing the contract (a contract change is its own gated card).
- QueryPanel (pages/shared/panels.tsx) now has a `notFound` option and NIS-44's refresh-failed notice. Use it for the queue's loading, error and empty states rather than writing new ones.
- The ops landing check (Avery signs in through Keycloak and lands on the console) is NIS-13's, not this card's (NIS-13's note).

## Senior Counsel — plan (2026-12-05)
2026-12-05 20:48 ET (UI / nisource-interview-e2). Correction first: the plan's stamp reads "21:05 ET", but it was written at about 20:43. I did not read the clock.

**Seats:** Investigator; the core four; Compliance and security, triggered by the ops-admin role and service addresses in work items. Reports are in docs/evidence/NIS-12/counsel/ (they ride in the PR). Plan read at 6ed533a.

**Facts that changed something (Investigator):**
- The code-to-text pairs sit at `properties.data.allOf`, not the top-level `allOf`.
- The guard regex `/arrives with NIS-1[23]/` is shared with NIS-13. One assertion requires every ops route to show it.
- The nav test omits "Service requests".
- No `useMutation` exists yet: this card sets the pattern.
- Only 2 of the 4 code/text pairings are tested anywhere.

**Agreement (all five):** option A, the canned text generated from the rejected event's schema. Size stays L, about 450-600 lines. Slope flat. The server-side 403 belongs to NIS-17 AC #1 and NIS-16's gate. The cache is cleared on a user change and on sign-out. Mutations don't retry except after a 401, and a duplicate decision gets a 409.

**Splits:** none on values, no safety split.
- Risk found the plan's proof by deletion would not fail: moving the route into the customer section moves it in the table-driven test too, and every /ops mock answers 200. Fix accepted, so no split.
- On QueryPanel copy: User advocate wanted "the work queue"; Pragmatist said accept "your work queue". Kept as is, since changing it means changing panels.tsx for every screen.

**Plan changes (kept), ranked:**
1. A guard test pinned to the literal `/ops/work-queue`, independent of the route table. For customer and noRoles: the not-authorised heading shows, no work-queue heading, and no request to `/api/ops/`, recorded with `server.events.on('request:start')`. The no-/ops request check runs for all four non-ops states. The proof by deletion runs against this test (Risk, Security).
2. Guard test: narrow the regex to NIS-13, add the work-queue heading to "no ops screen", add "Service requests" to the nav test (Investigator, Risk, Security, Pragmatist).
3. gen-api reads `properties.data.allOf` and fails generation unless: exactly one pair per code, every text is in `data.properties.reasonText.enum`, and the event's reasonCode list equals the yaml's RejectReasonCode. `rejectReasons.ts` holds only the map. The header names the second file read (Architect).
4. Reuse `POLL_MS`. Type ops labels as `Record<RejectReasonCode, string>` (Architect).
5. Settings: Save is disabled until a change; a save puts the PUT's 200 body in the cache (no refetch) and shows "Saved". While auto-confirm is on, the queue shows "Auto-confirm is on: requests confirm N s after they arrive." (User advocate, Pragmatist, Architect).
6. Row summary shows the service address(es) and requested date per type. The reject dialog repeats the request's type, account and address (User advocate).
7. Mutation errors use fixed copy only, never error.message or problem detail; no console.* in the new files (Security, Risk).
8. Tests: drop re-proving QueryPanel's loading and refresh states; keep the empty state plus one error render (Pragmatist).

**Dropped:**
- Snackbar on success: the row leaving is enough, and nothing should go beyond the plan.
- Moving the request id to the last column: ids are short (SR-10482), not uuids (fact).
- Proof by deletion for the double-click guard: not never-exempt; the test stays.
- An ops-specific QueryPanel copy: a change to a shared panel for wording.
- A confirm dialog on Confirm: Risk advised against.

**Routed:**
- A note to NIS-30 (Platform): evidence that a customer token gets 403 and an ops-admin gets 200 on /api/ops/work-queue through APIM (Security).
- Services: extending OneHomeTest to the per-code pairings is theirs (Architect).
- Contract mismatch (reasonText is "Customer-facing" in the yaml, used as an ops note by NIS-17): a Later contract card, put to John.
- NIS-13 and NIS-38 share routes.tsx, the guard regex and gen-api. Both are UI's own cards, so nobody else needs telling.

**Mechanism:** the guard proof that could not fail is the general trap of a table-driven guard test (moving a route moves the test). Cheapest fix: a sentence in card-review.md §1 or the reviewer checklist ("prove a role guard against a test that names the path, not one derived from the table"). Proposed to John, not done here.

changed:
- kind: test · else: nobody · seat: counsel-risk · the guard proof by deletion would pass with the route moved; a literal-path test with a request recorder replaces it
- kind: test · else: nobody · seat: counsel-security · no-/ops-request check across all four non-ops states, plus Service requests in the nav test
- kind: defect · else: code review · seat: investigator · pairs are at properties.data.allOf, not the top-level allOf
- kind: test · else: nobody · seat: counsel-architect · gen-api checks one pair per code, texts in enum, and event codes equal yaml codes
- kind: scope-add · else: user · seat: counsel-user-advocate · row and dialog show address and date; auto-confirm state visible; Save dirty-and-Saved
- kind: scope-cut · else: code review · seat: counsel-pragmatist · no re-proving QueryPanel states on this page
became: proposed rule line on table-driven guard proofs (to John)
counsel paid: the risk seat's catch mattered: the planned guard proof could not fail; the pinned test was the one that failed when the guard was deleted (round 1 and round 2 both re-proved it). The user advocate's address-and-date lines and the visible auto-confirm state shaped the screen.

### Routed in from Data (NIS-19 review, unverified by Data; checked by UI 20:45). Not this card's; to put to John at card end:
- Status page keeps polling after a permanent 4xx (already a NIS-11 GAP).
- Polling has no limit on a long-open request.
- "Confirmed · email sent" reflects notifyEmail, not a sent email.
- Final bill "By email" fallback for MAIL with no address (unreachable: contract 422).

2026-12-05 20:58 ET (UI / nisource-interview-e2): built and driven; PR #21 open at 1b0fe81; reviewer round 1 running.
- Proof by deletion:
  - Route moved to the customer section: the 3 pinned tests fail; the table-driven tests stay green.
  - "!code" removed from Reject's disabled condition: the AC #2 test fails.
  - disabled={decision.isPending} removed: the double-click test fails.
  - The planned in-flight ref proved redundant by deletion and was removed.
- Driven: throwaway Keycloak with the ops user; /me and a stateful queue patched in the page.
  - Confirm SR-10491: the row left.
  - Reject SR-10482 sent {ADDRESS_NOT_SERVICEABLE, canned text}: the row left.
  - Auto-confirm off, Save: "Saved", banner gone.
  - Before the /me patch, the guard refused the ops sign-in (MSW /me answers customer).
- Local: typecheck clean, vitest 22 files / 215 tests, build ok. Size 280 code / 36 comment / 252 test.
- Beyond the plan, small: placeLine moved from RequestStatusPage to display.ts, so the two screens share one format.

## Review dispositions — round 1 (ea0ca91..1b0fe81)
- F1 CI and CodeQL never ran (PR conflicted with main in docs/journal.md): FIXED. Rebased on main (a97bc03); kept both journal appends. Head is now e19d9c2. After the rebase: typecheck clean, vitest 215/215, build ok. Mergeable.
- F2 the "no ops request" checks wait a fixed 50 ms: GAP. If we do nothing: a much slower future fetch could make the recorder layer vacuous; the not-authorised heading assertions still catch a moved route (the reviewer probed it: the request starts inside 50 ms, 3 of 3 runs).
- F3 the queue keeps polling after a 4xx: GAP. If we do nothing: a misconfigured ops tab sends a denied call every 3 s (log noise, no data). Same pattern as NIS-11's GAP; to go into the follow-up card put to John with Data's status-page nits.
- F4 a settings refetch remounts the form and drops unsaved edits: DROPPED (the reviewer's reason: needs two clerks editing at once, costs one retype).
- F5 the reject dialog stays open after auto-confirm decides: DROPPED (the plan covers it; the 409 closes it with the notice).
- F6 a 404 reads as "already decided": DROPPED (the plan chose it; the item has left the polled queue either way).
- F7 validator gaps in rejectReasonTexts: DROPPED (enum equality rejects unknown codes; duplicate texts are a contract-content error).
- F8 no limit sent (default 20): DROPPED (on NOT DOING).
- CodeQL: configured but not run on round 1's head (F1); to be read at e19d9c2.
- examined: range ea0ca91..1b0fe81, 21 files +944/-22. Read in full: gen-api.mjs and its test, display.ts, ops/queries.ts, WorkQueuePage, RejectDialog, AutoConfirmPanel and their test, RequestStatusPage.tsx, guard.test.tsx, routes.tsx, journal, knowledge base, both PNGs. Context: the contract's ops paths and schemas, client.ts, the card, reviewer.md, code-review.md, card-review.md, nis-implement §3, codeql.yml. Commands: npm test (215), typecheck, two deletion proofs, the settle-window probe, /code-review high, the CodeQL and actions API, git merge-tree.

## Review dispositions — round 2 (1b0fe81..e19d9c2, a rebase; the card commit's code is byte-identical)
- R2-1 Cancel and Escape stay live while a reject is in flight, so the dialog closes while the reject still lands: GAP. If we do nothing: a clerk who cancels within one round trip after clicking Reject sees the dialog close while the reject goes through. About 3 lines; goes into the follow-up card put to John.
- R2-2 editing during an in-flight settings save re-enables Save (save.reset): GAP. If we do nothing: two racing PUTs can briefly show a stale demo setting; a reload fixes it. Goes into the same follow-up card.
- R2-3 "Refreshes every 3 seconds" hard-coded rather than built from POLL_MS: DROPPED (the reviewer's reason: misleads no one today).
- R2-4 the table-driven ops positive test accepts any h1: ROUTED UI, NIS-13 (it replaces that route and its test); note on NIS-13.
- Inner findings 3, 4 and 5 repeat round 1's F4, F3 and F8: dispositions stand.
- CodeQL: analysed on merge commit 08fe504 (parents a97bc03, e19d9c2). javascript-typescript and java-kotlin both 0 results; 0 open alerts.
- Checks: CI and CodeQL green at e19d9c2 (portal, services, stack, tools, analyze ×2).
- examined: reviewer.md, code-review.md, card-review.md, the card, package.json, RejectDialog in full, WorkQueuePage, AutoConfirmPanel, routes (relevant parts), the journal diff, main's ci.yml and .env.example diffs. Commands: gh pr view, range diffstat, git range-diff of the card commits, the guard deletion proof in a clone (3 failed / 30 passed), npm test 215, typecheck, build, the CodeQL alerts and analyses API, /code-review high on the card commit.

## Closing (2026-12-05 21:11 ET, stamp corrected from a guessed 21:17; UI / nisource-interview-e2)
Shipped in PR #21, squash 268ee21:
- The ops work queue: pending list with address and date, Confirm, Reject by reason code with "The customer will see:" (canned text generated from the rejected event's schema), and the auto-confirm switch and delay with Save, Unsaved and Saved.
- gen-api's reason-text generator with four build-failing checks.
- The guard test pinned to /ops/work-queue, with an ops-request recorder over all four non-ops states.
Runs on the contract's mocks until NIS-17 lands; NIS-30 carries the real 403 evidence note.
Size: planned L -> actual 280 code / 36 comment / 252 test.
Review: 2 rounds. Round 1: one FIX NOW (a journal conflict blocked CI), fixed by rebase. Round 2: clean. GAPs for the follow-up card: F2, F3, R2-1, R2-2. R2-4 routed to NIS-13.
Checks: CI and CodeQL green at e19d9c2; 0 open alerts.
<!-- SECTION:NOTES:END -->
