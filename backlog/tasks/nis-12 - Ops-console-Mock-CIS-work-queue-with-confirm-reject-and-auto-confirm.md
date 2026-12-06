---
id: NIS-12
title: 'Ops console: Mock CIS work queue with confirm, reject and auto-confirm'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:52Z'
updated_date: '2026-12-06 01:43'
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
- [ ] #1 Confirm and reject call the ops endpoints and the row leaves the pending list
- [ ] #2 Reject requires a reason
- [ ] #3 Auto-confirm switch reflects and changes the CIS setting
- [ ] #4 Only ops-admin can reach it (covered by the shell's gating test); screenshot in the PR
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
<!-- SECTION:NOTES:END -->
