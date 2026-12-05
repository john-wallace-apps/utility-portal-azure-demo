# NIS-9 (Overview and Billing screens): Pragmatist, plan mode

Plan read at 5d81bb4; code at 8673b94; Investigator's corrections taken as fact. 2026-12-05 15:17 EST.

## Read

The screen scope is right-sized: two screens, six panels, one shared `QueryPanel`, and a NOT DOING list whose deferrals are all honest ("if we do nothing" is one line each and harmless to the demo). Nothing here builds another lane's work. The parts that are not right-sized: the live sign-in check, which this card cannot finish, and a few small extras.

## Size: is the band honest?

Estimate ~420 code lines, L, re-plan at ~800. The comparable is NIS-10 (move wizard): ~860 non-test lines in `pages/requests` + `requests/` for one screen. Two MUI screens with two tables, three cards each, a six-kind activity row and three states per panel will come in around **500-600**. The places it grows: MUI `Table` markup (Statements, Payments), the activity row switch (3 kinds x 5 statuses), skeletons. Still well inside L, and the 800 trigger is set correctly. Tests will roughly match code; that is fine, but see trim 3.

## Calendar

It is a Saturday card started mid-afternoon Saturday. It fits Saturday **only if** it is not held open waiting for the live check (below). A card left In Progress until NIS-21 and NIS-14 merge would slip into Sunday and keep one UI WIP slot blocked.

## Smallest right version, ranked changes (at most three)

1. **Move the live sign-in check out of NIS-9's Definition of Done now, not "at the end".** It cannot be finished here. NIS-21 (Keycloak realm and gateway, PR #14) is still open, and even after it merges a real sign-in lands on the error page until NIS-14 (Account Service requests API and activity feed, not started) serves `/me`. The `ops` half cannot be proven on mocks at all: the dev mock always answers `/me` as `customer` (Investigator, "Ops user live check"). Natural homes already on the board: **jordan** to NIS-23 (end-to-end Playwright move flow, which depends on NIS-14 and NIS-21 and signs in as jordan anyway), **ops** to NIS-13 (ops screens), the first card where an ops sign-in has something to show. This changes John's "4. yes", so it needs his word; ask now, in the plan, not at merge. If we do nothing: NIS-9 sits In Progress until Sunday on a check unrelated to its two screens, and the ops check gets done on a mock that cannot show the role.
2. **Billing CURRENT BILL and LAST PAYMENT from the summary (the NIS-4 record), not option 2.** It costs almost nothing: `['account','summary']` is the same query key Overview already caches, so going from Overview to Billing makes no extra request, and it is about 10 lines. It also removes a visible inconsistency at the demo's last beat: after the nightly file posts a payment, Overview's AMOUNT DUE drops but option 2's CURRENT BILL would still show the statement amount. (The demo is the User advocate's seat; my point is that the record is cheaper to follow than to re-argue with Services.) Keep the newest statement only for the "<Month> statement" label, as NIS-4 says. If we do nothing: Billing and Overview disagree right after the payment-file story, on screen.
3. **Trim the extras.**
   - Do not move `formatDate` onto `parseDay`. The Investigator found it is already the only date parser and already zone-safe, so the "removes a debt" line is stale. Either import the existing one from `display.ts` with a one-line re-export, or leave it. Touching the wizard's `ReviewStep` adds diff to a merged card for no gain.
   - Test the panel states once, on `QueryPanel` or on one panel per page, plus AC #4's activity-feed and payment-history rendering. Do not repeat empty, error and Try again for every panel on both pages. Keep "a 500 on one panel leaves the other rendered": that is the test that proves option 3 was rejected for a reason.
   - Empty and error cases use hand-written `http` handlers in the tests. Do not add named examples to the contract to get them: that is a contract change, which is a gated card of its own.
   - Activity: send no `limit` (the default 20 is enough for the demo; one less thing to decide).
   - Timestamps: follow NIS-4's recorded "browser's time zone" rather than hard-coding America/New_York. Both look the same on a laptop in Eastern time, and following the record avoids a new decision.

## Slope

Flat. One new holder per concern (`display.ts`, `QueryPanel`); the status labels have to exist for the activity feed anyway, so keeping them where NIS-11 (request status page) can import them is not "while I was here". The Investigator notes that the promised pointer on NIS-11 is not written yet: one board line.

## Recommendation

Approve the plan with changes 1 to 3. Change 1 needs John's word: move the jordan live check to NIS-23 and the ops check to NIS-13. Without it, NIS-9 should still merge on its four ACs and leave the check recorded as open, not wait for it.

## What would change my mind

- If NIS-21 and NIS-14 both merge before NIS-9's review ends, run the jordan check here: it costs about 10 minutes.
- If Services or the User advocate shows that the CURRENT BILL card on Billing is meant to be the statement amount, not the balance (design copy, which I cannot check), option 2 stands.
- If the build passes ~650 lines by the time Overview is done, cut the Billing skeletons to a single spinner per page section before touching the re-plan trigger.
