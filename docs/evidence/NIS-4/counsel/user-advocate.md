# NIS-4 counsel: User advocate (plan mode, 2026-12-05, card at 05b3b80)

Inputs: the NIS-4 card (plan, UI restatement D1-D17, Services' resolutions), the Investigator's report, PRD,
handoff §4, the draft `docs/contracts/account-api.md`, the ten design screens (text only). John's words: "take NIS-4".

## My read

**It is the next thing.** Handoff §4 puts NIS-4/5/6/7 in Saturday morning's serial foundation, and seven cards wait
on it (Investigator #1). The UI restatement read the screens line by line, and Services accepted all 17 differences.
For the customer and the demo, the contract now covers nearly every value the ten screens draw. Two good cuts: the
unused `GET /api/service-requests` list was dropped, and paging was left out. The demo story it sets up (spec, lint,
generated client and mocks that show the design's own data, then APIM import) is one an interviewer will follow.

Four user-facing gaps are still open. Each is cheap to close now and costly to find on Tuesday.

1. **Where `/api/me` gets the name and email (the shell is blank without it).** Every signed-in screen shows
   "Jordan Rivera / j.rivera@example.com", "Good morning, Jordan", and the Status screen shows "Updates to
   j.rivera@example.com". Names and emails live only in `cis.customer_account` (Investigator, "leaves out"), and no
   internal endpoint returns them. The card never says where `/me` gets them. If it is token claims, the Keycloak
   realm and the Entra test user must carry the same name and email as the CIS seed. If they differ, the header
   shows one email and the confirmation goes to another, live in front of the panel. **Ask:** say the source in the
   yaml's `/me` description (I suggest token claims for name, givenName and email; CIS stays the source for
   notifications), and flag the realm and seed cards to use the same values.
2. **Calendar dates must stay dates.** `dueDate`, `postedOn`, `periodStart`/`periodEnd`, `issuedOn` and the
   requested start and stop dates must be `format: date` (the draft already says `YYYY-MM-DD`). Then the portal must
   never parse them as instants, or a browser in Eastern time shows "Due December 17" instead of December 18. **Ask:**
   one line in the yaml's conventions, and one test in NIS-9's plan. Size: nothing.
3. **The amount due example depends on NIS-6's open balance decision.** The design shows $128.47, and the summary
   example uses it. The rule in `database.md` gives $32.27; NIS-6 proposes "sum of statements minus sum of
   payments", which gives $128.47, and John has not decided. **Ask:** the yaml describes `amountDue` as "the account
   balance (rule: `database.md`)" and does not restate the rule. The example stays $128.47. Ratification waits for
   John's answer on NIS-6, so the mocks and the seed cannot show different amounts on the Overview. The BILL activity
   item's `occurredAt` ("Bill issued · Nov 28") also needs NIS-6's `statement.issued_on`. Name it as a dependency of
   the example data.
4. **The ops clerk sees only an address id for a stop.** D10 echoes the resolved stop address to the customer, but
   the work-queue row carries `details` as submitted: `stop.serviceAddressId` ("SA-0001") and no address. No design
   screen exists for the queue (Investigator). In the demo, the clerk confirms "stop service at SA-0001", which
   reads as unfinished. **Ask:** the work-queue item echoes the same read-only `details.stop.address` as D10. Mock CIS
   holds the addresses, so this adds one field and no new seam.

Smaller items, for the yaml author:
- Examples use reserved values only: `@example.com` emails, `555-01xx` phone numbers, account ids starting
  `0000-`, and the design's addresses as they are.
- Keep `correlationId` on the request resource (Status, "Quote this reference"). The draft has it; the
  resolutions do not repeat it.

## Smallest right version
The plan as amended by D1-D17, plus the four asks: about 20-40 more yaml lines and no new endpoint. Asks 1 and 3
are description text and a cross-card flag, not schema.

## Slope
Flat for the user. Each field it adds is drawn on a screen, and the one endpoint no screen used was cut. Nothing
here builds a feature the demo audience will not see. The ops settings endpoint stays: the auto-confirm switch lets
the move flow finish on stage without going to the console (PRD §3).

## Recommendation
Ratify with the four asks folded into the yaml. Hold the merge on John's NIS-6 balance answer (ask 3), and do not
hold anything else for it. Ranked: 1 (the visible header and email), 3 (the visible amount due), 4 (the clerk's
screen), 2 (cheap, avoids an off-by-one day).

## What would change my mind
- On ask 1: if NIS-8 or NIS-21 already says where `/me` gets the name and email, ask 1 becomes a pointer.
- On ask 4: if the demo script shows the auto-confirm path only and never the clerk confirming a stop, ask 4 drops
  to a gap ("if we do nothing: the clerk sees an address id on a screen nobody shows").
