---
id: NIS-11
title: 'Request status page: live timeline, rejection reason, support reference'
status: Done
assignee:
  - ui
created_date: '2026-12-05T05:34:51Z'
updated_date: '2026-12-06 00:55'
labels:
  - sun
dependencies:
  - NIS-8
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-30.
Lane: UI. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

The status timeline from the design, driven by `GET /api/service-requests/{id}`: polls every 3 s while not final, stops at CONFIRMED or REJECTED, shows a rejection's customer-facing reason, and shows the correlation id as the support reference.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Timeline advances without a reload as status changes (MSW-driven test)
- [x] #2 Polling stops at a final status
- [x] #3 Rejected requests show the reason text
- [x] #4 Screenshot in the PR
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan, revision 2 (UI / nisource-interview-77, 2026-12-05 19:42). It follows the counsel synthesis and John's "1. yes" (NIS-44 first, now Done in PR #18). Revision 1 is kept below; these lines override it where they differ.

**What changed from revision 1.**
- **States through QueryPanel.** The page renders its content through `QueryPanel` (NIS-44's one home for loading, error and refresh-failed). QueryPanel gains one option, `notFound?: string`: an ApiError 404 with no data shows that fixed sentence (info, not a warning) and no Try again. NIS-12 can reuse it. The back link ("← Back to overview") sits outside the panel, so every state has a way out.
- **Poll.** `pollInterval(data, error)` is exported from `src/requests/queries.ts` as a pure function and unit-tested. It returns false at a final status (`!isOpen`), false on an error with no data (a 404 or a failed first load), and otherwise 3000. A failed poll while the timeline is shown keeps polling under QueryPanel's "Couldn't refresh your request status." (it heals itself; Try again is there too). Retries come from NIS-44's defaults: a 404 is not retried, a 5xx or network failure once.
- **Labels.** `TIMELINE_STEP_TEXT = { ...REQUEST_STATUS_TEXT, CHECKED: 'Address and dates checked', CONFIRMED: 'Confirmed' }` in display.ts, overriding only the two the design words differently, with a comment. timeline.ts appends " · email sent" to the Confirmed row when notifyEmail is true.
- **The artboard's strings.** "<time> · from the customer portal" on Submitted, "Not yet" on pending rows, "Usually within a few minutes" on the waiting row, and "Quote this reference if you call us:" above the reference.
- **FOR SUPPORT shows in every loaded state.** CHANGE OR CANCEL shows only while open.
- **The rejection reason shows once,** in an error Alert above the timeline. The REJECTED row shows "Rejected by billing system" and its time.
- **Tests.** The poll decision is tested as a pure function. One MSW test on real timers has a handler that advances SENT_TO_BILLING → CONFIRMED per call (AC1), then counts GETs over one extra interval after CONFIRMED (AC2). There are no fake timers. NewRequestPage.test.tsx has six "Request status" waits (not five), which move to the new heading.
- **For the implementer** (Risk steward): every call goes through api.request with the encoded id as the only identifier; reasonText and error detail are plain text, never logged; the PR screenshot uses MSW sample data only.

**NOT DOING (added).**
- A "Start a new request" link on a rejected request. If we do nothing: the customer uses SERVICE REQUESTS in the nav.
- START and STOP examples in the contract. If we do nothing: their details card is tested with hand-written responses typed by the generated schema.
- Meter access phone and notes, and the final reading choice. If we do nothing: the details card shows addresses, dates and updates, as the artboard does.

**Size band.** M; estimate ~300 code lines (Pragmatist: 280-340). Re-plan trigger about 600 lines, or review round 3.

---
Revision 1:

Plan (UI / nisource-interview-77, 2026-12-05 16:20)

**Still wanted?** Yes. Without it, /requests/{id} stays a placeholder: the wizard (NIS-10) and Overview's VIEW STATUS / DETAILS links land there, and the demo's live moment (a clerk confirms, the customer's timeline moves) has no screen. NIS-23 and NIS-30 wait on it.

**Scope.** Replace the /requests/:id placeholder with the design's Status artboard (canvas `project/Status.dc.html`), driven by `GET /service-requests/{id}`. It covers: back link; the "<Type> · <id>" heading with the existing chip; the "Submitted <day> at <time>" line; the Progress timeline; the Request details card; and the FOR SUPPORT reference. Poll every 3 s while the status is open; stop at CONFIRMED or REJECTED. A rejection shows its `reasonText` as received. Not-found (404, including another account's id) gets its own notice; other failures get an error with Try again. Done means: the four ACs, Vitest green, driven in the browser on MSW (in progress, confirmed, rejected), and a screenshot in the PR.

**The goal it serves.** The demo's centrepiece (PRD §3 "Request status": the timeline advances as events arrive). It is the customer-facing end of the move flow that NIS-23 (Playwright) and NIS-30 (Azure end to end) exercise. The support reference is the hook for showing the trace in Jaeger or Application Insights.

**Approach.**
- `src/requests/queries.ts` (new): `useServiceRequest(id)`, key `['service-request', id]`, `GET /service-requests/{encodeURIComponent(id)}`. `refetchInterval: (q) => q.state.data && !isOpen(q.state.data.status) ? false : q.state.error ? false : 3000`. It stops at a final status and on an error. After an error the page offers Try again, which refetches and resumes. Background tabs don't poll (TanStack default).
- `src/requests/timeline.ts` (new, pure, unit-tested): `timelineRows(sr)` maps the contract's four steps to display rows: done (has `at`), current, pending, rejected. Done and pending rows use step labels from the design: Submitted, Address and dates checked, Sent to billing system, Confirmed · email sent (· email sent only when notifyEmail). When all three earlier steps are done and the request is still open, a current row "Waiting for confirmation" ("Usually within a few minutes") is inserted before the pending Confirmed row, exactly as the artboard shows. Before that, the first undone step is the current row. REJECTED becomes a rejected row: "Rejected by billing system", its time, and the reasonText.
- `src/format/display.ts`: add `TIMELINE_STEP_TEXT` (the design's step labels) and `formatInstantLong` ("December 4 at 9:14 AM", Eastern) beside the existing labels. Reuse `REQUEST_TYPE_TITLES`, `requestChip`, `isOpen`, `formatInstant` and `formatDay`, never a second set.
- `src/pages/requests/RequestStatusPage.tsx` (new), with MUI and the shared `StatusChip`:
  - Header: the subline adds "We'll email you when it's confirmed." while open and notifyEmail is true.
  - Progress card: the rows above, styled as the artboard (green check, blue current ring, grey pending, red cross for rejected). The rejected row's note is the reasonText, also shown in an error Alert above the timeline so it can't be missed.
  - Request details card, by type: MOVE stop and start "<line1>, <city> · <day>"; START the start line; STOP the stop line and the final-bill delivery. "Updates to <session email>" when notifyEmail. CHANGE OR CANCEL → notInDemo().
  - FOR SUPPORT: the full 32-hex `correlationId` in monospace.
  - Loading skeleton, a 404 notice ("We couldn't find that request", link back to overview), and other errors with Try again.
- `routes.tsx`: swap the placeholder. Update `NewRequestPage.test.tsx`'s five "Request status" heading waits to the new heading.

**Options considered.**
1. Render only the contract's four steps: simplest, but it drops the artboard's "Waiting for confirmation" row, the line that tells the demo audience the system is waiting on the clerk.
2. Four steps plus a derived current row (chosen): matches the design and stays a pure function of the response.
3. Server-sent events or a websocket instead of polling: out of contract; the card says poll.

**The support reference.** The artboard shows `corr-7f3a9c21-0b6e`. The NIS-4 architect noted that form is not a trace id; the contract defines `correlationId` as the trace id and lets the portal choose its display. I show the full id: Jaeger needs the full trace id to look it up, and the demo will paste it there. A truncated form would break that moment. This is a deliberate deviation from the artboard.

**Reversibility.** Display code only. No persisted format, no contract change, no stored data. The query key is new and local.

**What already knows this.**
- Sources: `GET /service-requests/{id}` (ratified, NIS-4; served by NIS-14 later); MSW's default example is sentToBilling, with confirmed, rejected and 404 examples generated. The session holds the email.
- Holders and deciders: the contract decides the shape, the four-step timeline, that `rejection.reasonText` is customer-facing, and that the portal chooses the reference's display. Display copy lives in display.ts (NIS-9's one home): status text, chip, type titles and formatters are reused, and the timeline labels are added there. `isOpen` is THE final-status test, used by the poll stop and the header.
- Rejection text: the contract carries `reasonText`; NIS-5's note and John say it is the canned text for the reasonCode, and the clerk can't type free text (NIS-12's half). The portal shows it as received and maps no code to text, so there is no second holder of the code list.
- Inherited rules: no account id sent (client.ts; the token decides, and another account's id is a 404 from the server, the real guard); times in America/New_York (John); generated types only; no logging.

**Forest signals and grade.** The forest tool is not adopted here (dev-practices.json). Grade: CLEAN. Each concern has one holder: labels in display.ts, timeline derivation in timeline.ts, and the final-status test in `isOpen`.

**Debt.** Adds none knowingly. Removes the last customer placeholder.

**NOT DOING.**
- CHANGE OR CANCEL. If we do nothing: it shows the "Not in this demo" snackbar, as the design intends.
- A copy button on the support reference. If we do nothing: the user selects and copies the text by hand.
- Distinguishing auto-confirm from a clerk's confirm on the timeline. If we do nothing: both read "Confirmed", and the contract does not expose who confirmed.
- Polling backoff, or a give-up after N polls. If we do nothing: an open request polls every 3 s for as long as the page is open and visible, which is cheap with one user.
- Keeping shown data when a background refetch fails, across all screens: that is NIS-44 (portal query defaults). On this page a failed poll keeps the timeline on screen and adds a "couldn't refresh" alert with Try again, so the demo never blanks.

**The way out.** Nothing is refused. 404 and error states each offer a link back to overview (and Try again for errors); the nav always works.

**Other handlers on the same event.** None. No input handling changes beyond links and one notInDemo button.

**Conflicts with the project's principles.** None. Fake brand and sample data; MSW is the local proof until NIS-14.

**For the implementer.**
- The account always comes from the token; the id in the path is encoded, and nothing else identifies the account.
- Show reasonText as received; never map reasonCode to text.
- `format: date` days through `formatDay` (never `new Date(day)`); instants in Eastern via display.ts.
- Generated types for the response and details union, narrowed on `details.type`.
- No console logging. Show no names except the session's own email in "Updates to".
- Keep the design's copy exactly (NIS-23 finds things by role and label).

**Tests (unflagged).**
- timeline.test.ts: each status (SUBMITTED, CHECKED, SENT_TO_BILLING, CONFIRMED, REJECTED) gives the right rows and states; notifyEmail false drops "· email sent".
- RequestStatusPage.test.tsx (MSW, fake timers or a handler that advances per call):
  - AC1: the timeline advances SENT_TO_BILLING → CONFIRMED without a reload.
  - AC2: after CONFIRMED (and after REJECTED), no further GETs over the next several intervals.
  - AC3: rejected shows the reasonText.
  - The support reference shows the full id; 404 shows the not-found notice; 500 shows Try again; a poll failure keeps the timeline; the details card renders for MOVE, START and STOP.

**Size band.** M (101-300). Estimate ~260 code lines (page ~170, timeline ~50, queries ~15, display ~25).

**Re-plan trigger.** About 520 code lines, or review round 3.

**Counsel.** Required: the card's header says no counsel, but this plan is M, and counsel.md convenes on every M card. The core four sit. No situational seat: no auth, role, token, secret or Azure change; it reads one account-scoped endpoint through the existing client and logs nothing.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Note (2026-12-05, UI / nisource-interview-2d): from NIS-5, ratified as a353805
Rejections that reach the Status page always carry the standard text for their reasonCode. John: no free text from clerks. Read docs/contracts/ (events) for the code-to-text list before planning.
For this card: show the rejection text as received; do not map codes to text in the portal.

2026-12-05 15:19 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens): the request-status labels (Submitted … Rejected by billing system, and the chips In progress / Completed / Rejected), the RequestType labels and the date-time formatter live in apps/portal/src/format/display.ts once NIS-9 merges. Import them; don't write a second set, so Overview's activity and this page read the same. NIS-9's DETAILS link lands on /requests/{id}.

## Senior Counsel — plan (2026-12-05 16:28)
**Seats:** Investigator, then the core four (User advocate, Risk steward, Architect, Pragmatist). No situational seat: no auth, role, token, secret or Azure change. Reports are in docs/evidence/NIS-11/counsel/ (they ride with the PR). The plan was read at 3d89b66. Every seat stayed read-only; the worktree is clean apart from the reports.

**Facts that changed something.** NewRequestPage.test.tsx has six "Request status" waits, not five. Production uses a plain `new QueryClient()` (main.tsx:22), which retries 3 times with backoff, so a 404 notice takes about 7 s and `state.error` stays empty until the retries finish; the plan's "stop polling on error" was written against the test client. The generated mocks are MOVE only. Three strings on the artboard are missing from the plan: "· from the customer portal", "Not yet", and "Quote this reference if you call us:".

**Agreement.** The card is still wanted and is the next thing. Unflagged is right: the server's 404 is the guard, and the portal sends only the encoded id. Show the full 32-hex reference: Jaeger and Application Insights `operation_Id` both take the full trace id, and the short form works in neither. Show reasonText as received. Keep START and STOP details. The size stays M.

**Splits.**
- VALUE (John), on order. Architect: land NIS-44 (portal query defaults) first, about 40 lines in the same lane, then render this page through QueryPanel with a not-found option, so the portal keeps one refetch-failure policy and the 404 shows at once. Pragmatist: build now; keep polling while data is shown ("Reconnecting…") and stop only at a final status or on an error with no data; leave retries to NIS-44 and record the slow 404 under NOT DOING.
- Labels (no split; Architect's shape taken): derive the timeline labels from REQUEST_STATUS_TEXT and override only the two that differ on purpose. "· email sent" is built from notifyEmail, not stored.

**Slope.** Flat if the states live in QueryPanel. Built on the page, it adds a second refetch-failure policy that NIS-44 would have to find and undo.

**Recommendation, ranked.**
1. The re-frame (Architect): NIS-44 first (S), then NIS-11 through QueryPanel, with not-found as a QueryPanel option (NIS-12 wants it too) and Pragmatist's self-healing poll on top of NIS-44's keep-shown-data default. Cost: about an hour of sequencing; the card is tagged Sunday and it is Saturday afternoon.
2. Folded into the plan either way:
   - Test the poll decision as a pure function, plus one MSW test on real timers with a handler that advances per call. No fake timers.
   - Add the three artboard strings.
   - FOR SUPPORT shows on every state; CHANGE OR CANCEL only while open.
   - The rejection reason shows once: in the Alert, not repeated in the row.
   - For the implementer: every call goes through api.request with the id as the only identifier; reasonText and error detail are plain text, never logged; the PR screenshot uses MSW sample data only.
   - Note to Platform on NIS-27: this page polls every 3 s (20 a minute per open tab), so set the per-user rate limit well above that.

**Dropped.**
- RejectDecision.reasonText free text (Investigator, Risk): already routed. NIS-5 R2-F3 made it an NIS-17 AC that clerk text never enters the event, and NIS-12's note says the clerk picks a code only. Nothing new for this card.
- A "Start a new request" link on rejected (User advocate, optional): the nav covers it; recorded as NOT DOING.

**Mechanism.** The card header said "Counsel: no" for what planned as M. Fix: none needed; nis-implement step 2 re-reads counsel.md against the planned band, which caught it.

changed: order (NIS-44 first, if John agrees); labels derived; poll self-heals; poll tested as a pure function; three strings; FOR SUPPORT always shown, CHANGE OR CANCEL only while open; the reason shown once
became: pending John's answer on order
counsel paid: pending (filled at Done)

2026-12-05 16:31 (UI / nisource-interview-77): John, answering "Build NIS-44 (portal query defaults) first, then NIS-11 on top of it?": "1. yes". NIS-11 goes back to the UI queue; NIS-44 is now In Progress. The worktree wt/NIS-11 (branch NIS-11-request-status) is kept: it holds the counsel reports (untracked) and no code. Next on this card: rebase on main after NIS-44 merges, revise the plan to the counsel's changes (QueryPanel with a not-found option, a self-healing poll, derived labels, three strings), then build. No second counsel: John has decided the change.

Correction (2026-12-05 19:29, UI / nisource-interview-77): the previous note's time "16:31" was a guess. It was written at 19:28 ET.

2026-12-05 19:48 (UI / nisource-interview-77): built and driven; PR #19 at 881d2a8. Size so far: 195 code / 28 comment / 212 test (band M).
Driven at ui.localhost:5184 on MSW, signed in as jordan (NIS-21's realm, throwaway Keycloak, now removed):
- In progress matches the artboard.
- A confirmed response served mid-page (window.fetch patched) arrived on the next poll at +757 ms; the timeline advanced with no reload; no further poll in 7 s.
- Rejected shows the reason once, with no CHANGE OR CANCEL.
- SR-00000 (404) shows the not-found notice at once.
Screenshots are in docs/evidence/NIS-11/. Guards checked: removing the poll stop fails AC2's test, and removing refetchInterval fails two tests.
Next: independent review.

## Review dispositions — round 1 (b002f4b..881d2a8)
Reviewer: the `reviewer` agent type. It found no FIX NOW and re-ran both poll guards by deletion in a scratch clone.
- F1 A 404 on a later poll keeps polling every 3 s under "Couldn't refresh" (pollInterval looks only at data once it exists): GAP. Confirmed by the reviewer's probe. Low likelihood: nothing in the demo removes a request mid-view. If we do nothing: a request that vanishes mid-view polls every 3 s under "Couldn't refresh" until the tab closes.
- Inner /code-review items 2-8 (MAIL with no address, "email sent" copy, a SUBMITTED current row, the reason in the Alert only, Try again flickering while fetching, the journal time, `URL` shadowing): DROPPED, per the reviewer. They are contract-impossible, the design's copy, unreachable (SUBMITTED → CHECKED in one transaction), plan revision 2, NIS-44's pre-existing code, or style.
- CodeQL: configured; 0 open alerts on refs/pull/19/merge.
- Checks: CI green at 881d2a8.
- examined: "reviewer.md, code-review.md, card-review.md, nis-implement §3, the card (plan revisions 1-2, counsel, drive note), the full apps/ diff plus journal and knowledge-base hunks, generated schema.ts (ServiceRequest, Rejection, FinalBill, details), api/client.ts, docs/contracts/*, architecture.md §3.1, two screenshots. Commands: gh pr view 19, git diff, code-scanning alerts, gh pr checks 19; in a scratch clone npm test (192 passed), tsc -b, two guard mutations and one pollInterval probe; /code-review high; secret, log and localhost greps. Range origin/main...881d2a8, 21 files, +688/-11. The artboard was not readable from the repo, so it relied on the screenshots."

2026-12-05 19:55 (UI / nisource-interview-77): Done. PR #19, squash 0b50463.
Shipped: the status page at /requests/:id. It polls every 3 s while open (pollInterval), stops at Confirmed or Rejected, and keeps polling through a failed poll while shown. The timeline is derived from the contract's four steps plus the design's "Waiting for confirmation" row. The rejection reason shows once, as received. The full trace id is the support reference. Details cover Move, Start and Stop. QueryPanel gained `notFound`. Built on NIS-44 (PR #18) per John's "1. yes".
Size: planned M -> actual 195 code / 28 comment / 212 test / prose (journal, knowledge base, counsel reports) excluded
Review: one round, no FIX NOW; one GAP (a 404 mid-view keeps polling). CI green; CodeQL 0 alerts.
counsel paid: the Architect's re-frame (NIS-44 first) removed a second refetch-failure policy and made the 404 immediate; the Investigator's retry finding mattered in the build; the derived labels and the three strings shipped as recommended.
<!-- SECTION:NOTES:END -->
