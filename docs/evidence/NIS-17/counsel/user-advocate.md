# NIS-17 counsel: User advocate (plan v1, board commit 4a8ddd2)

Written 2026-12-06. Inputs: the plan, the Investigator's report (its corrections are taken as fact), PRD §2-3, the portal's ops screens (`WorkQueuePage.tsx`, `AutoConfirmPanel.tsx`, `PaymentRunsPage.tsx`, `ops/queries.ts`, `shared/panels.tsx`), the mock-cis seed.

## Read

**This is the next thing.** It is the demo's spine. Without it the customer's timeline stops at "sent to billing system", the clerk's Confirm and Reject buttons hit nothing, and NIS-23 (the Playwright move flow video) can't be recorded. The handoff's "Sunday night: end to end locally" needs it today. Nothing on the demo path is more pressing.

**It matches what the screens already expect.** NIS-12 built the ops console against the contract:
- The 409/404 from decide-once is shown to the clerk as "already handled", and the row leaves on refetch. The plan's "way out" fits.
- The auto-confirm banner says "requests confirm N s after they arrive". The plan counts from `received_at`, so the words are true.
- The seeded queue is empty (SR-10311 is CONFIRMED), so the demo opens on "No requests waiting." until John submits a move. That is the right opening.
- John's 2026-12-05 words ("no clerk free text in events") are honoured: `ServiceRequestRejected` takes a code. The portal sends only the canned text anyway (`queries.ts:40`).

## What would embarrass the demo (ranked)

1. **Confirm fails when the customer did not send `notifyEmail`** (Investigator claim 14). The details store the key only when it was sent. `payload->>'notifyEmail'` then returns NULL, and the confirmed and rejected events require a boolean. The likely failure: John clicks Confirm on stage and gets "We couldn't..." or a 500, and the customer's timeline never advances. That is a dead end at the demo's climax. **Fix in plan:** take `notifyEmail` from the requested event (required boolean), and store it on the work item at consume time. Or default it to true, as account-service does. Add a test with the key absent. Cost: a few lines.
2. **A wrong `ACCOUNT_SERVICE_INTERNAL_URL` sends every request to the DLT, with nothing on screen.** Investigator: a misrouted path also returns 404, and the plan treats 404 as poison. Monday's Azure bring-up is exactly when a URL is wrong. Every move submitted while testing would then sit at "sent to billing system" for good. It never appears in the clerk's queue, and fixing the URL doesn't bring it back. A transient error at least recovers on its own once fixed. **Smallest fix:** treat a 404 as "request unknown" only when the body is the contract's problem response for a missing request. A bare or HTML 404 counts as transient. Also log a startup line with the configured host (no ids). The Risk and Architect seats may prefer another split; the user need is "fixing config brings the stuck requests back".
3. **The dead-letter tile shows a warning on the payment-runs screen.** If the split goes ahead (option a), the tile reads "We couldn't load your dead-letter count. [Try again]" on every live viewing of that screen until the follow-up lands. The route will 404 (gated `/api/**`, no handler). **Smallest fix:** a one-line UI-lane change on the follow-up card. Pass `notFound` to that tile's QueryPanel ("Available once email notifications are on"), which turns the 404 into a neutral info line. Or land the follow-up before Tuesday.
4. **The cis `V2__` collides with NIS-37's planned `V2__`** (Investigator claim 5). Whichever lands second stops mock-cis from starting. The demo impact is total but it shows up at once in CI. I name it only so the plan picks a number now (coordinate with Data: V2 for whichever merges first, V3 for the other).

## Option (a) vs (b): the dead-letter summary

I support **(a), split it off**. Nobody in the demo sees an email dead-letter count before NIS-18 (the Notification Worker) sends email. Option (b) adds about 120 lines and a cross-lane wait on Deploy mid-card to show a 0. The cost of (a) is the tile's warning (item 3), which a one-line UI change neutralises. John's word is needed because it narrows the card.

## Smallest right version

The plan as written, plus:
- items 1 and 2 above (about 20-40 lines with tests);
- a fixed migration number (item 4);
- `limit` on GET `/ops/payment-runs` (Investigator claim 16; the screen asks for recent runs).

Size stays within L.

## Slope

Flat. Most of it fills seams already ratified and screens already built (NIS-12/13). The added mechanism, the transient backoff overload, replaces a gap rather than duplicating a rule.

## Recommendation

Proceed with plan v1 and option (a), once items 1 and 2 are in the plan, the migration number is settled, and the follow-up card for the dead-letter summary carries the UI `notFound` note.

## What would change my mind

- If the demo script (not written yet; Tuesday card) shows the payment-runs screen only after NIS-18 and the follow-up have landed, item 3 drops to nothing.
- If account-service's `/internal` lookup already always returns `notifyEmail` (a filled-in default), item 1 drops to a test.
