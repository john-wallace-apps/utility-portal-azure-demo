# NIS-11 counsel: Pragmatist (plan mode, 2026-12-05 16:25 EST)

Material: the NIS-11 plan at 3d89b66 and the Investigator's report (its corrections are taken as fact). I also read `format/display.ts`, `pages/shared/panels.tsx` and the NIS-44 card.

## My read

The plan is about the right size for the demo's main screen. It builds one page, one pure function, one hook and two display helpers. It builds nothing another lane owns, keeps the polling as the card asks (no SSE), and its NOT DOING list is honest, with an "if we do nothing" line on each item. Calendar: the card is tagged Sunday and it is Saturday afternoon, so it is ahead of its day. NIS-23 (the Playwright move-flow test, Sunday) and NIS-30 (the Azure end to end, Monday) wait on it, so it should not slip, but nothing in it threatens that. Showing the full correlation id instead of the artboard's `corr-…` form is the right trade: the Jaeger paste is the demo moment.

**Is the size honest?** Partly. ~260 code lines is about right for the logic, but the page at ~170 is low. It holds four row visuals (check, current ring, pending, red cross, plus the connector), a details card for three types, a header with a conditional subline, skeleton, 404, error, a poll-failure notice and a rejection Alert. I expect **280-340 code lines**, the upper end of M. Tests are not in the band and will add ~200 lines. The trigger at ~520 (2x) matches the gated step, so it is set correctly. The other place it grows is the tests: fake timers together with MSW and TanStack polling are a known time sink.

**Smallest right version:** the plan, minus the page-local "couldn't refresh, Try again resumes polling" mechanism, at ~250-300 code lines.

## Proposed changes (ranked)

1. **Make the polling self-healing and drop the resume mechanism.** As planned, `refetchInterval` returns `false` on any error, so one failed poll stops the timeline. It then needs an alert and a Try again click to restart: a manual step for the presenter, mid-demo, at the one moment the screen has to move on its own. Smaller and better: stop polling only at a final status, or on an error **when there is no data** (404 and a first load that failed). While data is on screen, keep polling and show a one-line non-blocking "Reconnecting…" note while `isError && data`. The page renders from `data` first. This saves the resume logic and one test, and does not reach into NIS-44's portal-wide defaults (QueryPanel, `main.tsx`). I believe TanStack v5 re-evaluates the interval function after a failed fetch and keeps the timer going. That is unverified; the test settles it. *If we do nothing:* a gateway blip during the live confirm freezes the timeline until someone clicks Try again.
2. **Test the poll decision as a pure function, and avoid fake timers.** Export the interval decision (`pollInterval(status, hasError, hasData)`) and unit-test AC2 against it: each status, and error with and without data. Then write one MSW integration test for AC1, on real timers, with a handler that advances per call (SENT_TO_BILLING, then CONFIRMED) and `findBy` with a timeout of about 4 s. For the integration side of AC2, count GETs across one extra interval after CONFIRMED, not "several". That is about 3 s, not 10+. *If we do nothing:* the likely overrun is the test file, not the page.
3. **Do not touch retry here; record the slow 404 as a gap.** Production retries 3 times with backoff (Investigator #19), so the 404 notice shows after about 7 s until NIS-44 (portal query defaults, S, UI lane, ready, no dependencies) lands. The plan rightly leaves that to NIS-44. Write it in NOT DOING so the reviewer does not ask for it. *If we do nothing:* opening another account's id or a bad id shows a skeleton for about 7 s, then the notice. The demo path never opens a wrong id. If the UI lane has 20 minutes free, take NIS-44 next. It is cheaper than any workaround here.

Small fixes that are not proposals: six heading waits in `NewRequestPage.test.tsx`, not five (Investigator #16). The artboard's three missing strings ("· from the customer portal", "Not yet", "Quote this reference if you call us:") cost nothing to add, and the user advocate owns them.

## What I would not cut

- **Rendering the START and STOP detail lines.** The wizard can submit both. Without them the page breaks for a request the demo can create. The cost is a fixture override per type, since MSW has only MOVE examples (Investigator #12).
- **The rejection Alert as well as the row note.** About 5 lines, and it makes the rejection impossible to miss on screen.

## Slope

Flat. The plan adds one page and removes the last customer placeholder. The one structural question, a `TIMELINE_STEP_TEXT` map beside `REQUEST_STATUS_TEXT` (Investigator #13), is the Architect's to weigh. Either answer costs under 10 lines.

## Recommendation

Approve with change 1, and adopt 2 and 3 as build guidance. No re-plan needed.

## What would change my mind

- On change 1: if the User advocate or John wants the presenter to see a failure loudly rather than have it heal quietly, keep the alert. But polling should still continue while data is shown.
- On the size: if the first cut of the page passes ~250 lines before the error states are in, re-plan early, before the 520 trigger.
