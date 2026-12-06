# NIS-14 counsel: Pragmatist

Plan: card at 83e159a. Investigator's corrections used as fact (NIS-19 merged as f2572bc, so NIS-14 does the payment-processor switch; there is no contracts-java RequestStatus; NIS-17 does not depend on NIS-14 on the board).

## Read

This card is the demo's spine: submit, then SENT_TO_BILLING, then CONFIRMED on the Status page. NIS-23 (the Playwright move video) waits on it, and Sunday's "end to end locally" is mostly this card. The scope is close to the smallest version that still demos that point. The plan already drops the list endpoint, BILL events, traceparent propagation and topic creation, each with a "do nothing" line. I would not split it up front (option b). That split puts the results consumer, and so CONFIRMED, on a second card with a second plan and review cycle. The spine would stop at SENT_TO_BILLING on Sunday, which is the one thing we cannot demo without. The payments consumer adds little once the results consumer exists (one more listener, about 40 lines), so moving it out saves almost nothing.

## The size band is low

The plan estimates 750-900 code lines. My guess is 1,000-1,300. These are the places it will grow:
- **The validator.** It covers START and STOP, nested addresses, meterAccess and the MAIL rule, gives every 422 a pointer, and rewrites the CIS's `/address/...` pointers to `/start/address/...` (Investigator #18). I expect about 250 lines, not 150.
- **Kafka from scratch in account-service.** The pom, consumer config, error handler, the DLT, and a traceparent built from scratch with a span id and flags (#14, #22). I expect about 250 lines, not 180.
- **The relay lift.** The class alone is not enough. The quiet ProducerListener (NIS-19 F7) must move with it, or account-service's default producer logs payloads, a class-4 leak. The payment-processor switch also touches Data's test imports (#3).

This still fits under the 2,000-line re-plan trigger. Say "L, may land just over 1,000" on the card so that crossing 1,000 is not a surprise. Tests will add at least as many lines again.

## Smallest right version: the plan, with these trims (about 50-100 lines saved)

- **No new 503 path.** The contract does not list a 503 on POST (#16). Reuse whatever NIS-15's ProblemAdvice already does when the CIS is down, and add no new test or wording. If we do nothing: the CIS being down at submit is not a demo path.
- **/me reads roles from the one configured claim path** (JWT_ROLE_CLAIM), not from two paths (#6). This is less code, and it keeps the inherited one-claim rule. Security owns whether the role narrowing stands.
- **DEMO_ZONE becomes a constant** (America/New_York, which display.ts already uses), not a new env setting. It is not a switch. If we do nothing: one fewer setting to put in compose and Azure.

## Slope

Flat to slightly down. The card removes a second relay and adds one hand-written validator, a debt the plan already records with a contract test. The extras are justified: the canonical comparison, catching the concurrent duplicate, and the DLT are each a few lines on a flagged path. None of them is polish. Do not trim any never-exempt guard or its proof by deletion.

## Recommendation (ranked)

1. **Keep one card, and plan the fallback split now instead of building it.** Build and commit in this order: (A) submit, read, internal, outbox and relay, /me; then (B) the consumers and activity. Write the trigger on the card: if review of A plus B has not converged by **Sunday 2 PM ET**, merge A alone and move B to a follow-on card. That leaves Sunday evening to drive the whole flow before Monday's Azure day.
2. **One owner for the seed fix.** NIS-37 (Data) also edits R__seed.sql for SR-10311 (#10). NIS-14 should make the whole fix (the 32-hex correlation_id, and the details form including meterAccess) because its GET serves that row. Tell Data to drop the item from NIS-37. If we do nothing: two lanes edit one file and get a merge conflict on Sunday.
3. **Cap the payment-processor switch.** If it stays a package move plus imports (under about 50 lines in Data's files), keep it in this PR. If it grows, split it into an S card in Data's lane. If we do nothing then: the two copies stay identical until that card lands, because the class is moved, not forked.

## What would change my mind

- If by Sunday noon the build is past about 1,300 lines with B not started, split immediately.
- If the Risk or Security seat shows the DLT or the concurrent-duplicate path needs more than a few lines, keep them anyway and cut elsewhere. They are flagged.
- If John says the Overview feed is not in the demo, the payments consumer and activity can move to Later.
