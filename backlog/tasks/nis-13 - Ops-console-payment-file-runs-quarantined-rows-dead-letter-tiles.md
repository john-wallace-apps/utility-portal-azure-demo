---
id: NIS-13
title: 'Ops console: payment file runs, quarantined rows, dead-letter tiles'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 02:35'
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
- [ ] #1 Runs table, KPI tiles and quarantined rows match the design
- [ ] #2 Reason texts match docs/contracts/payment-file.md exactly
- [ ] #3 Screenshot in the PR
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
<!-- SECTION:NOTES:END -->
