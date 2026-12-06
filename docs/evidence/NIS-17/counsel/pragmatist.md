# NIS-17 counsel: Pragmatist (plan v1, board commit 4a8ddd2)

Written 2026-12-06. Uses the Investigator's corrections as fact.

## Read

This card is the demo's spine. Without it the move flow stops at SENT_TO_BILLING, and NIS-23 (the
Playwright move-flow video) waits on it. It is labelled `sun`, and Sunday is the end-to-end-locally
day, so it has to land today. The plan already makes the right cut: it takes the dead-letter summary
out (option a). What's left is close to the smallest version that meets the card's ask. Each part
maps to an AC or to a contract route the ops console (NIS-12/13, already Done on mocks) calls.

**Smallest right version, rough code lines:**
- consumer and lookup: ~150
- DeadLetters overload: ~30
- WorkQueue (decide once, plus the outbox row in the same transaction): ~120
- drain and messaging config: ~40
- AutoConfirm: ~40
- OpsController (6 routes, 422 checks): ~180
- V2 sequence, pom deps (spring-kafka, messaging and contracts-java, per the Investigator's claim 24) and compose lines: ~30

Total ~590, inside the 500-700 band. I would cut nothing more: the payment-runs, quarantine and
settings reads are each about 20-40 lines, and the ops console already calls them.

**Where it will grow** (honest band 600-800): the lookup's error classification, the backoff
function meeting Spring Kafka's default fatal-exception list, and the hand-written 422 checks. Tests
will run about 1-1.5x the code (flagged path, AC #1 per route), but the band counts code. The
re-plan trigger at 1,000 is set and fits.

## Recommendations (ranked)

1. **Take option (a): split the dead-letter summary off. John's word is needed** because it narrows
   the description. File the follow-up card now in the Services lane. It depends on NIS-18
   (Notification Worker) and on Deploy's peek-only Listen rule.
   - If we keep it whole instead: +~120 lines, a wait on Deploy in the middle of the card on the day
     it must land, and an email count stuck at 0 until NIS-18 anyway.
   - If we do nothing on the follow-up: the dead-letter tile shows its error state on the live stack.
     NIS-13 already wraps it in a QueryPanel, so it fails visibly, not wrongly.
2. **Take the Investigator's corrections. None of them adds size.**
   - **notifyEmail** (Investigator claim 14): read it from the event's required boolean, not
     `payload->>'notifyEmail'`. That is simpler and fixes the NULL case.
   - **V2 migration collision with NIS-37** (DB checks, Data lane, `later-ok`, not started): keep
     NIS-17's `V2__` and add one note on NIS-37 telling it to take `V3__` for cis. Not sharing a
     migration or waiting on Data.
   - **403** (claim 6): keep the behaviour (transient: retry, never the DLT), but correct the reason
     in the plan. A 403 does not evict the token, and fixing that is NIS-47's job (ServiceTokens 403
     eviction). Do not fix it here.
   - **Token-endpoint failure:** add it to the transient bucket, in one line.
   - **`limit` on GET /ops/payment-runs:** add it (contract, ~3 lines).
3. **Build in spine order, with a written cut line.** Order: consumer → lookup → confirm/reject →
   publisher, driven end to end on the lane stack; then settings and auto-confirm; then the
   payment-runs and quarantine reads (with AC #10).
   - The cut line: if code passes ~850 lines, or the spine is not driven end to end by Sunday about
     18:00 ET, move the payment-ops reads and AC #10 to a follow-up S card. Do not stretch the spine
     into Monday, which is the Azure day.
   - If we do nothing: an overrun lands on Monday's Azure time, and the 6 PM decision point gets
     squeezed.

## Deferrals I agree with, and ones to add

- Two copies of the 10-line OutboxDrain. If we do nothing: two twins, no behaviour risk.
- SR-10311's extra seed keys. If we do nothing: three ignored fields in one item.
- **Add: a wrong `ACCOUNT_SERVICE_INTERNAL_URL` also returns 404, so requests go to the DLT.**
  Defer it; it sits next to NIS-47 F3. If we do nothing: a mis-set URL in Azure dead-letters the
  sample requests submitted before it is noticed, and they can be resubmitted. The Operator seat may
  want a Monday checklist line for it. The answer is not code in this card.
- `ACCOUNT_INTERNAL_SCOPE` is not in Platform's agreed compose list. It is blank locally, so leave it
  out of compose; Deploy sets it in Azure. No action.

## Stay out of other cards

- Use OutboxRelay unchanged; NIS-54 (relay per-row commit) owns changes to it.
- Do not touch FlywaySeedConfig; that is NIS-55 (seed switch).
- Do not change ServiceTokens; that is NIS-47.
- Keep the OneHomeTest addition small (~15 lines, the four pairings). NIS-56 edits the same file, and
  this test guards John's no-free-text rule, so it stays.
- The compose change is only the five env lines plus `depends_on kafka` that Platform agreed to.

## Slope

Proportionate. The DeadLetters overload gives the retry policy one home in the shared module, not a
patch per service. The added debt (the drain twin, the 422 mirrors) is small and named. Nothing here
builds for scale the demo doesn't need. Nothing never-exempt is cut: AC #1 (authorization), #2/#7
(publish once) and #9 (no clerk text) all stay, with tests that prove each guard.

## What would change my mind

- If NIS-18 lands today and Deploy's Listen rule already exists, the summary is a ~120-line add with
  no wait, and keeping it whole (option b) becomes cheap.
- If the Tuesday demo script puts the dead-letter tile on screen, the follow-up card moves to Monday
  morning.
