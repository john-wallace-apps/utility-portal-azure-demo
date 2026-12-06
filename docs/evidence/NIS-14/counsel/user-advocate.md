# NIS-14 counsel: User advocate

Plan: card at 83e159a. I used the Investigator's corrections (NIS-19 has merged; NIS-17's dependencies do not include NIS-14; there is no `RequestStatus` enum; the 503 is not in the contract).

## My read

**This is the next thing.** It is the demo's spine. NIS-10 (the wizard) and NIS-11 (the Status page) are Done and both wait on this server. NIS-23 (the Playwright move video) depends on it. Today the portal can submit only to MSW. Nothing else on the Services path matters more before "Sunday night: end to end locally" (handoff §4).

**It matches the PRD and the screens.** PRD §"Request status" lists five states. The ratified contract has four steps, and NIS-11 inserts "Waiting for confirmation" on screen (timeline.ts). So the plan's "always four steps, even if the result beats the relay" is exactly what the Status page needs. The rejection text matches John's words on NIS-5: the canned text is rebuilt from `RejectReasonCode` and never typed by a clerk. Replaying a key returns the request's *current* state, which is right for the customer: the Status page shows the truth.

**Option (b), splitting the card: no.** The demo's payoff is CONFIRMED appearing on the Status page. Under (b) that payoff waits for a second plan, counsel and review cycle on the critical path. Splitting gives the audience nothing. The *right* fallback cut is different. If the clock slips, defer the `payments` consumer, whose only output is a PAYMENT row in the Overview feed. The payment-file story still demos without it: Billing's payment history comes from the CIS ledger (architecture §2), and the ops runs screen shows quarantine. The results consumer is not cuttable.

## What would confuse a customer or embarrass the demo

1. **The 422 messages are on-screen copy.** NewRequestPage.tsx:134-137 shows each server `errors[].message` verbatim, in a "Some fields need attention" list. The plan says the messages "never echo values". That is necessary, not sufficient: "must match ^[A-Z]{2}$" or "date must be after 2026-12-09 in America/New_York" on screen during the demo is an embarrassment.
   - Write the messages as a fixed table of customer words, for example "Choose a start date after today" and "We don't provide service at that address yet".
   - The unknown/foreign serviceAddressId message must read naturally, since it is the one byte-identical answer: "Choose one of your service addresses".
   - The CIS address check's pointers (`/address/...`) must be remapped to `/start/address/...`, not relayed raw.
2. **The seed is demo-critical.** Without `SEED`, the Overview opens with an empty feed and SR-10311 is missing (Investigator #11).
   - SR-10311's START payload also lacks `meterAccess` (Investigator #10), so its Status-page details card would be incomplete.
   - NIS-37 plans the same seed fix. Agree with Data today on ONE holder for that payload. I suggest this card, because it needs SEED on anyway.
3. **A fresh stack must not stall CONFIRMED.** No topics are created (Investigator #23 could not check this; NIS-25 owns topic creation). A consumer that never recovers on a fresh `compose up` is a demo-day dead end: the timeline sits at "Waiting for confirmation" forever.
   - The drive should start from a wiped stack (volumes down) and still see CONFIRMED.
   - If it does not, either NIS-25 lands before the demo rehearsal or this card makes the consumers tolerate a late topic.
4. **The 503 at submit is right for the customer.** The portal treats a 5xx as "unknown" and keeps the same key (idempotency.ts), so RETRY is safe. Keep it, and park the contract wording with NIS-41, as NIS-15 did.
5. **Low, accepted:** the "today" zone. The portal uses local today and the server uses New York. They disagree only between the two midnights. When they do, the date field shows the server's message and the customer can recover. Say it once in the README; do not build anything for it.
6. **Low:** the `/me` narrowing (a user with no role gets 403). Every demo user has a role. The narrowing itself is the Security seat's question; my only ask is that the portal does not blank on it, and no demo path reaches it.

## Smallest right version

The plan as written, about 750-900 lines (L), minus nothing visible. The `GET /service-requests` list and BILL activity from events are correctly not done: no screen calls them.

**Slope:** fine for the user side. It adds no screen and no step. Lifting the relay removes a second copy.

## Recommendation (ranked, at most three)

1. **Seed, one holder.** Turn on `SEED`. Complete SR-10311's payload (32-hex correlationId, the details form with `meterAccess`). Settle with NIS-37 which card owns it.
2. **422 copy.** One fixed message table in customer words. A test asserts that no message contains a regex, a zone name or a submitted value.
3. **The drive is a demo rehearsal,** through the real portal and a real Keycloak user, not only curl, from a fresh stack:
   - submit a move, then SENT_TO_BILLING within 2 s (the PRD's target);
   - a confirm result shows CONFIRMED;
   - a reject result shows the canned reason;
   - a payment event shows in the Overview feed.

   Screenshots in the PR. This is also NIS-23's precondition.

## What would change my mind

- If the build passes about 1,200 lines or round 2 of review is not converging by Sunday afternoon, cut the `payments` consumer and PAYMENT activity to a follow-on card (not option (b)), for the reason above.
- If the Pragmatist shows the seed fix is cheaper inside NIS-37 and NIS-37 lands before Sunday night, let NIS-37 hold it.
