# NIS-13 counsel: Risk steward

Plan at 348efea, read 2026-12-05 against wt/NIS-13 (HEAD 563d4c9) and the Investigator's report.

## My read

This card cannot do anything that can't be undone. It sends three GETs, writes nothing, and Download and Reprocess are only a snackbar. No contract has a reprocess or download endpoint (I grepped docs/contracts), so the buttons have no route to the ledger. Class 3 (a payment posted twice) cannot be reached. Class 1 (secrets): nothing is touched. The only never-exempt class the card goes near is **class 2, a non-ops-admin reaching an ops screen**. The plan already handles it the right way.

Walking the failures:
- **The screen leaves the ops section.** Someone puts `/ops/payment-files` in the customer section, or outside `sections`. The table-driven tests would follow the route and stay green. The planned pinned literal-path test catches it, with its proof by moving the route. This is the guard that matters.
- **The recorder looks at nothing.** If the pinned test's "no /ops request" check can't see the page's requests, it passes vacuously. NIS-12's pinned block solved this with an ops-admin control that asserts the recorder DID see `/api/ops/work-queue`. **The new pinned block needs the same control, asserting `/api/ops/payment-runs` is recorded.** Otherwise the 50 ms `settle()` (NIS-12 F2, fixed later by NIS-49) can pass without proving anything. The plan says "with the no-/ops-request recorder" but names no control. It is one test.
- **The UI guard is not the boundary.** The server's 403 is (NIS-17 AC #1, proven by deletion there; Mock CIS `/api/**` is already gated as aud account-api AND role ops-admin, from NIS-16). So the portal guard is defence in depth. The plan's proof (pinned test, deleted and seen to fail) is the right amount: no more checks are needed here.
- **Class 4.** The payment file's columns are `payment_id,account_id,amount,paid_on,method`, with no names, addresses or emails. `detail` is ids and dates by contract, so a misaligned BAD_ROW cannot carry a name into `amountRaw` or `accountId`. The data goes only to an ops-admin screen. React escapes it, there is no `console.*` in portal src, and QueryPanel shows fixed error copy. Nothing reaches logs or events.
- **The live landing check** (Avery through Keycloak, carried from NIS-9): keep to the recorded evidence form, app-viewport screenshots only. Take them after landing, so the `/auth/callback?code=…` URL and any token are never in frame. Don't attach a HAR, trace or devtools capture.

## Smallest right version

The plan as written, plus the one ops-admin control test in the pinned block (about 6 lines). The rest of the Investigator's gaps are correctness or design items for other seats, not risk: the "2:06" vs "2:07" time, null `rowsQuarantined` and RUNNING newest runs, an unknown-code fallback, and BAD_HEADER having no contract text. Get them right, but they can't cause irreversible harm.

## Against ceremony

Don't add tests that Reprocess "sends no POST". No endpoint exists to send to. Don't add a role check inside the page, and don't treat this card as flagged beyond the guard test: it is display-only and every part can be undone. The plan's "unflagged, guard flagged" split is correct.

## Slope

Flat. The card removes the last PlaceholderPage use and the guard's placeholder regex, and adds one pinned block that copies NIS-12's pattern. That is a known shape, not a new mechanism.

## Recommendation

Proceed. One change: **in the pinned `/ops/payment-files` block, add the ops-admin control that asserts the recorder saw `/api/ops/payment-runs`**, and do the deletion proof by moving the route. This is not a never-exempt gap that has to go to John: the plan already covers class 2, and the control just makes its proof non-vacuous.

## What would change my mind

If Reprocess or Download were wired to any endpoint (now or as a "harmless" stub), that would be class 3 territory: it would need its own card with flagged tests. Same if `detail` or any quarantine field began carrying names, or if NIS-17 shipped without its 403 proven.
