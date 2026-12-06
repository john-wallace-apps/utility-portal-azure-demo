# NIS-12 counsel: Risk steward

Plan at 6ed533a, read against wt/NIS-12 and the Investigator's report. 2026-12-05.

## Read

Of the never-exempt class, only #2 (a non-ops-admin reaching an ops screen) and #4 (service addresses on screen) are in reach. #1 and #3 are not touched: no secret, no payment path. The real class-2 control is the server's 403. NIS-17 AC #1 owns it ("a non-ops-admin token gets 403 on every ops endpoint", guard proven by deletion), and NIS-16 already gates Mock CIS `/api/**` on role ops-admin. The portal's guard only decides what is shown, so this card's job is to not weaken it and to prove it honestly.

Nothing here is irreversible except what the clerk means to do. Confirm and reject are terminal decisions on a request, but they are the clerk's own choices, and the server answers a duplicate with 409. Mutations do not retry: `queryClient.ts` sets `retry` for queries only. The client retries a POST once only after a 401, which the server rejected unprocessed. Speed is right everywhere else.

## Malfunctions walked

1. **The planned proof by deletion would not fail (finding, class 2).** The guard tests build their route lists from `sections` (`guard.test.tsx:12-14`). Move `/ops/work-queue` into the customer section and it leaves `opsRoutes` and joins `customerRoutes`, where "a customer opening %s sees it" PASSES. The generated MSW handlers answer `/ops/*` with 200, so the page would even render the queue, with addresses, for a customer. The suite stays green. That is exactly the deletion the plan names as its proof. **Fix in this card:** add one test pinned to the literal path, not taken from the table. For customer and noRoles at `/ops/work-queue`: the not-authorised heading, no work-queue heading, and zero requests to `/api/ops/`. Then run the proof against that test.
2. **"No /ops request" needs a recorder, not `onUnhandledFrame`.** Every `/ops` operation has a generated handler (`test/server.ts` spreads all of them), so an unwanted request succeeds silently. Record requests (`server.events.on('request:start')`) and assert none of their paths start with `/api/ops/`.
3. **The ops-admin check must replace, not lose, the placeholder regex.** `guard.test.tsx:18,61` match `/arrives with NIS-1[23]/`, a pattern shared with NIS-13's placeholder. Make `expectNoOpsScreen` also look for the work-queue heading, or the "no ops screen" checks go blind for this route. In the same edit, add "Service requests" to the customer-nav test (it checks only payment files and dead-letter).
4. **Addresses leaking into logs (#4).** The client logs nothing, but `ApiError.message` is the server's `problem.detail`. Render only QueryPanel's fixed copy and the plan's fixed decision copy, never `error.message`. Add no `onError` that logs. The screenshot uses contract examples (sample data), which is fine.
5. **Cross-session cache.** Already handled: sign-out runs `queryClient.clear()` and a change of subject runs `resetQueries` (`useSession.ts:37,69`). The poll unmounts with the page. No action.
6. **reasonText.** Option A is the safe choice either way NIS-17 lands. Whether or not NIS-17 keeps its promise to store the text for ops only, the only text that can reach a customer is the canned one. Option B would put ops wording one Services bug away from the Status page. I endorse A. Pairing the texts against Java is the Architect's seat, not a never-exempt one.

## Ceremony to avoid

The double-click proof by deletion guards nothing in the class: a second call gets a 409. Keep the test and drop the deletion step, or keep it if it costs a minute. Add no confirmation dialog on Confirm. A mis-click in a demo is not ruinous, and auto-confirm makes the same decision unattended.

## Recommendation (ranked)

1. Replace the route-move proof with a test pinned to the literal path (malfunction 1), and prove it by deletion. About 20 lines. This is the one never-exempt finding. It is fixable in this card and should be, so nothing goes to John unless the author declines.
2. A request recorder for "no /api/ops/ call" (2), plus the heading and nav assertions (3). About 15 lines.
3. Fixed copy only, no logging of decision errors (4). No new code, a rule for the implementer.

Slope: flat. It adds one generated reader and the first mutations. It adds no new guard mechanism and needs none.

What would change my mind: if the guard test already pinned `/ops/work-queue` somewhere I did not read, finding 1 drops to a note. If NIS-17 dropped its AC #1, the server-side 403 becomes an unowned class-2 gap and goes to John at high.
