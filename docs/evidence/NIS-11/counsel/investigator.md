# NIS-11 counsel: Investigator

Material: the NIS-11 plan at 3d89b66. Checked against: the worktree at 7523963 (no change to `apps/`, `contracts/` or `docs/contracts/` between 7523963 and main 34e8bb1: `git diff --stat 7523963 main` printed nothing), and the board on main.
Artboard: `Status.dc.html` was read from a local copy of the canvas
(`.../artifact-files/5e16b62e-.../project/Status.dc.html`, three identical copies, md5 1d4e4967..., dated Dec 5 03:06-03:08). The live canvas was not read. Nothing was checked against Azure: the card makes no Azure claim.

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | `/requests/:id` is a placeholder | CONFIRMED | `routing/routes.tsx:209` `<PlaceholderPage title="Request status" card="NIS-11" />` |
| 2 | NIS-10 and Overview's links land on /requests/{id} | CONFIRMED | NIS-10 plan "202 → navigate('/requests/' + id)"; `OverviewPage.tsx:74` (VIEW STATUS), `:137` (activity statusLink, open requests only) |
| 3 | NIS-23 and NIS-30 wait on NIS-11 | CONFIRMED | both list NIS-11 in `dependencies:` |
| 4 | Endpoint `GET /service-requests/{id}`, 404 for another account's or a malformed id | CONFIRMED | `account-api.openapi.yaml:339-366` |
| 5 | Timeline is always four steps, the last CONFIRMED (at null until done) or REJECTED | CONFIRMED | schema `ServiceRequest.timeline`, minItems 4 / maxItems 4 |
| 6 | `rejection.reasonText` is customer-facing | CONFIRMED | schema `Rejection`: "Customer-facing; shown on the Status timeline." |
| 7 | `correlationId` is the trace id; the portal chooses its display | CONFIRMED | schema: pattern `^[0-9a-f]{32}$`, "The portal chooses its display form."; NIS-4 architect note, `docs/evidence/NIS-4/counsel/architect.md:64` |
| 8 | Artboard shows `corr-7f3a9c21-0b6e` | CONFIRMED | artboard copy: "Quote this reference if you call us: corr-7f3a9c21-0b6e" |
| 9 | Artboard has a "Waiting for confirmation / Usually within a few minutes" current row before "Confirmed · email sent" | CONFIRMED | artboard copy |
| 10 | Step labels: Submitted, Address and dates checked, Sent to billing system, Confirmed · email sent | CONFIRMED, incomplete | artboard also has "· from the customer portal" after Submitted's time, "Not yet" as the pending row's note, and "Quote this reference if you call us:" above the reference. The plan names none of the three |
| 11 | "Submitted December 4 at 9:14 AM", Eastern | CONFIRMED | example `submittedAt 2026-12-04T14:14:05Z` = 09:14 EST (UTC-5); artboard shows the same |
| 12 | MSW default is sentToBilling; confirmed, rejected and 404 examples generated | CONFIRMED | `mocks.ts:1366` default; examples `sentToBilling`, `confirmed`, `rejected` (`:627/679/731`) and `404` (`:609`). Every 200 example is SR-10482 MOVE; no START or STOP 200 example, and the spec's `RequestChecked` example is not attached to the operation, so not generated |
| 13 | display.ts holds REQUEST_TYPE_TITLES, requestChip, isOpen, formatInstant, formatDay | CONFIRMED | `format/display.ts` (NIS-9 Done). `REQUEST_STATUS_TEXT` is also there, with CHECKED "Checked" and CONFIRMED "Confirmed by billing system"; the plan's `TIMELINE_STEP_TEXT` would be a second label set for the same enum, with different wording |
| 14 | Times in America/New_York | CONFIRMED | `display.ts` `DISPLAY_TIME_ZONE`, comment quotes John 2026-12-05. Held only in display.ts; no contract doc states it |
| 15 | Client sends no account id; logs nothing | CONFIRMED | `api/client.ts` header comment and code |
| 16 | `NewRequestPage.test.tsx` has five "Request status" heading waits | WRONG | six: lines 83, 109, 120, 135, 154, 248 (`grep -n "Request status"`) |
| 17 | Rejection text is canned per reasonCode | CONFIRMED for events; the HTTP contract differs | `service-request.rejected.v1.schema.json` pins reasonText per code (4 codes); `events.md:41`. But `account-api.openapi.yaml` `RejectDecision.reasonText` is still `minLength 1, maxLength 500`, free text (NIS-12's ops endpoint) |
| 18 | Background tabs don't poll (TanStack default) | CONFIRMED | `query-core/.../queryObserver.js:293` polls only `if (refetchIntervalInBackground \|\| focusManager.isFocused())` |
| 19 | "stops on an error" via `q.state.error` | CONFIRMED in tests, STALE for production | tests use `retry: false` (`test/renderApp.tsx:49`); production is a bare `new QueryClient()` (`main.tsx:22`): retry 3 with backoff (`retryer.js:129`), so a 404 shows its notice after about 7 s and `state.error` is unset while retries run. NIS-44 (UI lane, open) carries the fix |
| 20 | NIS-44 owns "keep shown data on a failed refetch" | CONFIRMED | NIS-44 AC1 and AC2 |
| 21 | Forest tool not adopted | CONFIRMED | `dev-practices.json` notes: "forest and review-card are not adopted yet" |
| 22 | Counsel required (M card) | CONFIRMED | `docs/process/counsel.md` "every card planned M or larger"; the description's line "Counsel: no" is stale against the plan's M |

## What the material leaves out (facts)

- **Sources.** The response also carries `details.meterAccess` (phone, notes) for START and MOVE, and `finalReading` for STOP. The artboard's details card shows neither, and the plan does not say they are left out. START's details are `NewStartRequest`, with no resolved stop. The `traceparent` response header also carries the trace id; the plan uses the body field only.
- **Holders.** Step labels: `REQUEST_STATUS_TEXT` (display.ts) and the new `TIMELINE_STEP_TEXT` (#13). Code-to-text: `contracts-java RejectReasonCode` and the event schema hold it; the portal holds none. The rejected row, its icon and the 404 and error states have no artboard: the design shows only the in-progress state.
- **Inherited rules.** No account id from the client (the token decides; 404 is the server's guard). No names in logs (CLAUDE.md). The "Updates to <email>" line shows the session's own email: `session.tsx:24` maps `me.email`.
- **Files several open cards touch.** `main.tsx` (NIS-44, NIS-38). `routes.tsx`: only NIS-11 among open cards names it, though NIS-12 (ops console, UI lane, open) adds ops screens.
