# NIS-33 counsel: User advocate

Plan read: 34e8bb1 (dev Service Bus Basic namespace with the email-outbound queue). Investigator's corrections used.

## Read

**It is the next thing for the demo.** The PRD's Sunday milestone (prd.md:103) ends the move flow at "confirmation email".
That email is the step the audience actually sees at the end of the story, and NIS-18 (Notification Worker) can't run
without a queue (nis-18 dependencies; John, 2026-12-05: the emulator can't fit in 8 GB). Both of John's words on the card
are kept: the first `up` and any `down` are gated, and nothing goes into Docker. The plan is small and gives the clerk and
the customer nothing new to get confused by. I see three issues for the people I stand for.

1. **The ops clerk's dead-letter count has no reader (demo-visible).** `GET /ops/dead-letters/summary` returns
   `emails.count` (contract line 612). NIS-17 (Mock CIS and ops read APIs) owns it, and NIS-6 says the counts come from
   Service Bus. The plan creates only two principals, `send` and `listen`, both for the Worker (Investigator, "what the
   material leaves out"). If we do nothing, the ops console's email dead-letter tile may show an error or a misleading 0
   during the walkthrough. That tile is exactly where the "5 failures, then dead-letter" story lands.
   *Guess, unchecked:* a runtime message count needs Manage rights, but peeking the DLQ needs only Listen. So the fix is
   not a third policy now. **Smallest version (about 2 lines on the card):** state which credential NIS-17 uses, probably
   `listen` with a DLQ peek-count, or put it under NOT DOING with "if we do nothing: NIS-17 picks; it must not ask for
   Manage", plus a one-line note on NIS-17.
2. **"Delete after the demo" must mean after Wednesday 2026-12-09.** If Monday's 6 PM decision point fails (prd.md:104,
   ADR-006), the demo runs on the local stack, and this dev namespace is its queue. A README that says "delete after the
   demo" next to a Tuesday "demo" milestone invites deleting it the night before the interview. Name the date in the README
   and in the tag. This also gives John a talking point in the fallback case: even locally, the queue is real Azure.
3. **Tag `purpose=nis-dev-delete-after-demo`.** "NIS" reads as the interviewer's own company name if John opens the Azure
   portal on screen. The fake-brand lens says "Demo Utility Co." and `upd-` only. Use `purpose=upd-dev-delete-after-2026-12-09`.
   Cost: one word.

Minor, for the README only: the PT1H TTL means email commands enqueued while the Worker is stopped dead-letter an hour
later. Commands left over from a rehearsal could then inflate the clerk's dead-letter count on the morning of the demo.
Add one README line on peeking or purging the DLQ before a rehearsal. If we do nothing: a stale count needs explaining live.

Outside my seat, so I only list them: the 1,842-email volume and Basic's quota (NIS-18's plan); the S/M size and the CI
runner (Pragmatist, Operator); key handling (Risk, Security).

**John's attention:** the plan needs him for `brew install azure-cli`, `! az login`, the subscription choice and the gated
word. Ask for all four in one message, not four.

## Smallest right version

The plan as written (S, about 80-110 lines), plus three edits to text: the NIS-17 reader line (item 1), the date in the
README and tag (items 2 and 3), and the DLQ line in the README. No new code.

## Slope

Flat. One module that NIS-25 reuses, and the emulator becomes optional. Nothing here is a feature the audience won't see.

## Recommendation

Proceed with the three text edits above. Bundle John's prerequisites and gated word into one ask.

## What would change my mind

- If the ops console's design or demo script doesn't show the email dead-letter count, item 1 drops to a note on NIS-17.
- If John plans to delete the namespace only after the interview anyway, item 2 is just the README wording.
