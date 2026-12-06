---
id: NIS-13
title: 'Ops console: payment file runs, quarantined rows, dead-letter tiles'
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 02:57'
labels:
  - sun
dependencies:
  - NIS-8
  - NIS-7
priority: medium
ordinal: 6000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

The Admin screen from the design, on `/api/ops/payment-runs`, `/quarantine` and `/dead-letters/summary`. Reason texts from the ratified payment-file contract. Download and Reprocess show the snackbar.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Runs table, KPI tiles and quarantined rows match the design
- [x] #2 Reason texts match docs/contracts/payment-file.md exactly
- [x] #3 Screenshot in the PR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan, 2026-12-05 21:35 ET (UI / nisource-interview-e2). Size M, so counsel is convened (the card header says no): core four, plus Compliance and security (an ops-admin screen; roles trigger). Follow-on to NIS-12, on John's "1. yes".

**Still wanted?** Yes. If we do nothing: ops-only users land on a placeholder (HomeRedirect sends them to /ops/payment-files), the payment-file half of the demo has no screen, and NIS-30 (prove it on Azure) cannot "drop a payment file and see the run".

**Scope.** Replace the /ops/payment-files placeholder with the design's Admin artboard (canvas CcsZ5ZWPEqEQMjZTjfawyT, project/Admin.dc.html), on MSW until NIS-19 and NIS-17 serve it:
- Four KPI tiles: LAST RUN, ROWS POSTED, QUARANTINED and DEAD-LETTERED EMAILS. The first three come from the newest run; the fourth from /ops/dead-letters/summary emails.
- A "Recent files" table: FILE, RECEIVED, ROWS, POSTED, QUARANTINED, STATUS chip.
- "Quarantined rows · <file>" for the newest run with quarantined rows: ROW, ACCOUNT, AMOUNT (raw, never parsed), REASON. Download and Reprocess selected show the "Not in this demo" snackbar.
Done means: AC 1-3 checked, driven on MSW, screenshot in the PR. Plus the carried note's live ops landing check (below).

**Goal it serves.** M1 demo: the nightly payment file on screen (PRD "Nightly payment file"), and NIS-30.

**Approach.** All in apps/portal/:
- src/ops/queries.ts: usePaymentRuns(); useQuarantinedRows(runId) (enabled only with a runId); useDeadLetterSummary(). No polling: a nightly file; Try again and a remount refresh.
- src/pages/ops/PaymentRunsPage.tsx, new: StatGrid/StatCard tiles, Panel + QueryPanel for each table, StatusChip, useNotInDemo.
- src/format/display.ts:
  - QUARANTINE_REASON_TEXT: Record<QuarantinedRow['reasonCode'], string>, the payment-file.md ops texts verbatim. The contract says "the portal maps them to its texts". payment-file.md is markdown, not machine-readable, so the map is hand-kept with a test, not generated.
  - paymentRunChip(status, statusReason).
  - formatClock(instant): "2:07 AM" Eastern.
  - formatDuration(start, end): "41 s".
- routes.tsx: render PaymentRunsPage.
- guard.test.tsx, the NIS-12 R2-4 note: a per-route expected heading in the table-driven ops test; expectNoOpsScreen drops the NIS-13 placeholder regex and adds this heading; a pinned literal-path test for /ops/payment-files with the no-/ops-request recorder.
- QuarantinedRow.detail ("Already posted 2026-12-03 in <runId>"): ops-only and ids and dates only per the contract. Shown as a second grey line under the reason, which keeps the design's "(already posted Dec 3)" information while the reason text stays the contract's exactly.

**Options considered.**
- Quarantine texts: (A) chosen, a hand-kept Record plus a test that parses payment-file.md's table and compares all six exactly, so the doc and the portal cannot drift silently. (B) Generate from the markdown in gen-api: parsing prose tables at build time is fragile and widens gen-api's inputs again. (C) The design's own texts ("Amount isn't a number"): they contradict AC #2.
- Which run's quarantine to show: (A) chosen, the newest run with rowsQuarantined > 0, as the design draws. (B) A selectable run (click a row): not in the design; NOT DOING.

**Reversibility.** All easy: display only; no contract, stored data or settings changed.

**What already knows this.**
- Sources: GET /ops/payment-runs (newest first), GET /ops/payment-runs/{runId}/quarantine, GET /ops/dead-letters/summary. All read on mount; nothing pushes to the portal.
- Holders: the reason codes are held by payment_ops.quarantined_row's CHECK, the API enum and payment-file.md. The texts are held by payment-file.md (the ratified home); the portal's map is a checked copy. Run status: database.md and the API enum.
- Inherited rules: Eastern time (John); money as the contract's string via formatMoney; amountRaw is shown as written, never parsed (contract); detail is ops-only; QueryPanel for every data state; ops screens sit in the ops section.

**Forest signals and grade.** No forest tool in this project. The quarantine-text concern has three holders (DB CHECK and API enum hold codes only; texts live in payment-file.md plus the portal copy), so the portal copy is the second text holder, guarded by a test. Grade MINOR, fixed in this card by the parsing test.

**Debt.** Adds one checked copy of six texts. Removes the guard test's dependence on placeholder text; after this card no ops route uses PlaceholderPage.

**NOT DOING.**
- Selecting another run's quarantine. If we do nothing: ops sees only the newest run with quarantined rows; older ones are in the DB and the API.
- Download and Reprocess: snackbar, per the card and design.
- Polling. If we do nothing: a run finishing while the page is open shows on the next visit or Try again.
- Events dead-letter count: the design shows emails only. If we do nothing: event dead-letters are invisible here (the API has them).
- The ops app bar colour (the design's #263238 vs the shared AppHeader): NIS-8's frame, not this card.

**Carried: the live ops landing check** (NIS-13 note, John "2. yes" on NIS-9): Avery signs in through Keycloak and lands on the console. It needs NIS-14 serving /me, which is In Progress (Services). If NIS-14 has not merged when this PR is ready, I ask John: hold the card, or move the check to NIS-30. Meanwhile the unit test "sends an ops-only user to the ops console" covers the redirect, and the drive signs in as ops with /me patched.

**The way out.** Every panel's error has Try again (QueryPanel); quarantine 404 (run gone) uses QueryPanel's notFound sentence. The snackbar dismisses itself.

**Other handlers on the same event.** None.

**Conflicts with principles.** The design's quarantine texts conflict with AC #2 and the ratified contract; the contract wins (above).

**For the implementer.**
- Class 2: the screen stays in the ops section; pinned literal-path test with the recorder; prove it by moving the route.
- Class 4: accountId in quarantined rows is as written in the file; display to ops only, no logging, fixed error copy.
- Money: formatMoney on postedAmount; amountRaw shown raw.
- Fake brand and sample data only.

**Tests (unflagged: at completion, happy path and known failures; the guard test is flagged and gets its proof).**
- Tiles from the default examples: 2:07 AM, Dec 4 · took 41 s; 1,842 and $171,306.18 total; 3 rows; 1 and "last 24 h".
- The runs table, including the REJECTED "Rejected · bad header" chip and the em dashes.
- Quarantined rows with the contract texts and the detail line.
- An empty runs list; one error render.
- The payment-file.md parsing test for AC #2.
- Guard: the per-route heading, the pinned test, and proof by deletion.

**Size band.** M (101-300 code lines). Estimate about 200: page 130, display 35, queries 20, routes 2.
**Re-plan trigger.** About 400 code lines, or review round 3 without converging.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:21 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens), John "2. yes": this card now carries part of NIS-8's live sign-in check: ops (Avery Patel) signs in through Keycloak and lands on the ops console — needs NIS-14 serving /me and NIS-21; NIS-8 never drove ops in a browser. Evidence: a written note plus app-viewport screenshots; no HAR, trace or devtools capture (counsel, NIS-9).

2026-12-05 21:08 ET (stamp corrected from a guessed 21:15; UI / nisource-interview-e2), from NIS-12 (ops work queue) review R2-4. When this card replaces the /ops/payment-files placeholder:
- Give guard.test.tsx's table-driven "an ops-admin opening %s sees the ops screen" a per-route expected heading. It accepts any h1 today.
- Drop the `/arrives with NIS-13/` check from expectNoOpsScreen, and add this screen's heading.
- Pin /ops/payment-files literally, as NIS-12 did for /ops/work-queue, with the no-/ops-request recorder.

## Senior Counsel — plan (2026-12-05 21:41 ET, UI / nisource-interview-e2)
**Seats:** Investigator; the core four; Compliance and security (an ops-admin screen; bank-file fields). Plan read at 348efea. The seats read the design from a scratch copy of Admin.dc.html (the Investigator could not open the artifact). Reports are in docs/evidence/NIS-13/counsel/.

**Facts that changed something (Investigator):**
- The contract's example instants give "2:06 AM" Eastern, not the design's 2:07 (Intl truncates).
- The portal map is the THIRD copy of the six texts: payment-file.md, PaymentReason.java (checked by PaymentReasonContractTest), the portal.
- NIS-19 is Done but serves no read API; only NIS-17 will serve these endpoints.
- Not covered by the plan: RUNNING and REJECTED states, nulls, unknown codes, "1,503", limit, the BAD_HEADER text's home.

**Agreement (all five):** scope right, UI lane only, read-only (class 3 not reachable: no reprocess or download endpoint exists). Class 2 is covered by the pinned test, with the server's 403 (NIS-17 AC #1) as the real boundary. Grade MINOR, slope flat.

**Splits:**
- What the tiles show while the newest run is RUNNING. Pragmatist: the newest finished run. User advocate: the RUNNING run itself, because "drop a file, see the run" is the demo moment. VALUE, small; I chose the User advocate's: LAST RUN "Running · started <time>", counts "—".
- Where the live ops landing check goes: John decides (question below).

**Plan changes (kept), ranked:**
1. States:
   - RUNNING: chip "Processing"; LAST RUN "Running · started <time>", no duration; counts "—".
   - REJECTED: chip "Rejected · bad header"; tiles show its dashes.
   - Null fields show "—".
   - QUARANTINED shows "Need review below" only when the count is above 0.
   - No run with quarantined rows: "No rows need review." in place of the table.
   - The contract's `running` example is tested once (User advocate, Pragmatist).
2. The reason-text test ties all three holders together:
   - parse payment-file.md's table with the Java test's row pattern;
   - assert exactly six rows;
   - the parsed codes equal schemas.ts's QuarantinedRow enum and the map's keys, and each text matches exactly.
   The map is typed from the generated reasonCode. An unknown code shows the raw code (Architect, Investigator).
3. The pinned /ops/payment-files test gets the ops-admin control: the recorder sees /api/ops/payment-runs (Risk, Security).
4. File fields are hostile text:
   - accountId, amountRaw and fileName render as plain text only, never parsed or linked;
   - amountRaw in the mono font, shown raw ("12O.50" visible);
   - encodeURIComponent(runId);
   - one test that "<b>1</b>" renders literally (Security, User advocate).
5. Display details: ROW "1,503"; the detail line wraps; the default limit (20); "bad header" lives in display.ts, citing payment-file.md "Run status" (Architect, Pragmatist).
6. Refresh: TanStack's focus refetch (queryClient default) is how the page refreshes; it stays on; no polling (User advocate).
7. The PR lists the deviations from the design: 2:06 vs 2:07; raw amounts ("54.10", not "$54.10"); the contract's reason texts.
8. Copy NIS-12's settle() pattern as it is; NIS-49 replaces it file-wide (Pragmatist).

**Dropped:**
- Masking the run id in the detail line: the contract allows ids and dates.
- A no-POST test for Reprocess: there is no endpoint.

**Gaps:**
- Shape 2 (an x- map in the contract that gen-api emits), the Architect's free-hand shape. Gated contract change. If we do nothing: three test-checked copies of six strings; a wording change edits three files but cannot ship half-done.

**Mechanism:** nothing new. The "states the plan never named" gap is the card-plan "way out" and "NOT DOING" fields doing their job late; no rule change.

changed:
- kind: defect · else: code review · seat: investigator · tile time is 2:06 AM from the contract examples, not 2:07
- kind: scope-add · else: user · seat: counsel-user-advocate · RUNNING/REJECTED/null/empty states named and tested (the demo's first view is a RUNNING run)
- kind: test · else: nobody · seat: counsel-architect · reason-text test ties payment-file.md, the API enum and the portal map, exactly six rows
- kind: test · else: nobody · seat: counsel-risk · ops-admin control on the pinned payment-files test
- kind: risk · else: code review · seat: counsel-security · file fields rendered as plain text, a literal-markup test
became: nothing
counsel paid: the user advocate's RUNNING and null states and the security seat's plain-text rendering shaped the build and each has a test; the Investigator's 2:06 fact kept the tile test right; the Architect's three-way text test failed on the design's wording, as intended. The REJECTED-tile dashes the counsel asked for were missed in the build (review F2, to NIS-49).

2026-12-05 21:50 ET (UI / nisource-interview-e2): built and driven; PR #23 open at 7bf4cf1; reviewer round 1 running.
- Proofs by deletion:
  - /ops/payment-files moved into the customer section: 9 tests fail, including the 3 pinned for that path.
  - The design's "Amount isn't a number" swapped in: the AC #2 test fails.
- Driven: ops signed in through a throwaway Keycloak, /me patched to opsAdmin; "/" landed on /ops/payment-files, and the tiles, table and quarantine rows matched the contract examples. Screenshot: docs/evidence/NIS-13/payment-runs.png.
- Local: typecheck clean, vitest 230/230, build ok. Size 215 code / 17 comment / 142 test.
- Beyond the plan, small: PlaceholderPage deleted (no users left); StatCard and StatNote take an opt-in warn.
- Waiting on John: where the live ops landing check goes, since it needs NIS-14 /me (In Progress). Put to him: move it to NIS-49 with a dependency on NIS-14 (recommended), or hold this card.

## Review dispositions — round 1 (dfeb489..7bf4cf1)
- F1 the tiles (newest run) and the quarantine panel (newest run with quarantined rows) can describe different files: GAP. If we do nothing: after a clean file posts, the tile says "0 rows" while the panel below shows an older file's 3 rows (its heading names the file). To NIS-49.
- F2 a REJECTED newest run shows a normal finish time and "took 0 s" in the tiles, though the plan said dashes: GAP. If we do nothing: a bad-header file reads as a 0-row run until the eye reaches the table's chip. To NIS-49, with a test.
- F3 "undefined rows" if the API omits rowsQuarantined (it is required by the contract): GAP, one character. To NIS-49.
- F4 the pinned ops-admin control test lacks a trailing settle(): GAP. The reviewer ran the file 12 times, 12 green. To NIS-49 (it replaces settle() file-wide anyway).
- F5 the display.ts comment names display.test.ts instead of quarantineReasons.test.ts: GAP, one line. To NIS-49.
- F6 Download's snackbar is never clicked in a test: GAP. To NIS-49.
- F7 the knowledge-base code span for the row pattern renders broken: GAP. To NIS-49.
- Dropped (the reviewer's reasons): no polling (on NOT DOING); statusReason ignored (BAD_HEADER is the contract's only reason); "three stat cards" comment (misleads no one).
- CodeQL: 0 open alerts on refs/pull/23/merge; both analyses passed.
- Checks: all green at 7bf4cf1 (portal, services, stack, tools, analyze ×2, CodeQL).
- examined: display.ts and quarantineReasons.test.ts in full, ops/queries.ts, PaymentRunsPage and its test, panels.tsx, guard.test.tsx, routes.tsx, the PlaceholderPage deletion, the journal and knowledge-base diffs, the screenshot, payment-file.md's reason table and "Run status", the contract's PaymentRun, QuarantinedRow and DeadLetterSummary schemas and three ops paths, QueryPanel 404, queryClient defaults, the card, the PR body. Commands: gh pr view and checks, the CodeQL API, git diff, npm test 230, typecheck, two deletion proofs (guard 9 failed; AC #2 1 failed), a rejected-run probe, 12 guard runs, /code-review high. Not run: npm run build (the author ran it; CI portal job green).

## Closing (2026-12-05 21:56 ET, UI / nisource-interview-e2)
Shipped in PR #23, squash 4a67e8f: the payment file runs screen, with four tiles, the recent-files table, the newest run's quarantined rows (payment-file.md texts, tied to the doc and the API enum by a test), and RUNNING, null and empty states. Bank-file fields render as plain text. OPS_SCREENS pins every ops route in the guard test. PlaceholderPage is deleted. It runs on the contract's mocks until NIS-17.
The live ops landing check moved to NIS-49, with a dependency on NIS-14 (John, "1. yes").
Size: planned M -> actual 215 code / 17 comment / 142 test.
Review: 1 round, clean (no FIX NOW). Seven GAPs to NIS-49, including F2: a REJECTED newest run's tiles.
Checks: CI and CodeQL green at 7bf4cf1; 0 open alerts.
<!-- SECTION:NOTES:END -->
