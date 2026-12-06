# NIS-37 counsel: User advocate (plan v1, 99ef969)

Written 2026-12-06 (ET), using the Investigator's report as fact.

## My read

**Is it the next thing?** Yes, with some slack. Data's ready queue holds only NIS-43 (payment-file
contract wording) besides this card. Monday is the Azure day (handoff §4), and NIS-34 (Azure Postgres
roles and schemas) has not run V1 in Azure yet (Investigator #17). If this V2 lands before Monday,
the Azure database starts at V2 and is never a "V1 database to upgrade". That is the strongest timing
argument for building it today.

**What the demo audience actually sees.** Only items 7 and 9:
- The seeded SR-10311 is the Overview feed's "Confirmed by billing system" item. Its Status page shows
  `correlationId` in the "FOR SUPPORT, quote this reference" box (RequestStatusPage.tsx:61-63). Today
  that box reads `corr-2b81d0e4-5c1a`, while every live request shows 32 hex characters. John will be
  telling a tracing story ("look this id up in Jaeger or App Insights"), and an odd-looking id on the
  one seeded request invites a question he does not need. The fix makes it look like the rest.
- The missing `meterAccess` does not show on any screen (no screen renders it). It matters as a
  contract story: "the demo's one seeded request fails our own API contract" is the kind of thing a
  reviewer finds by running the contract test live.

Items 1-6, 8 and 10-13 are invisible to the customer and the clerk. Item 4 (drop `reason_text`) makes
no difference to anyone's screen: the ops screen takes its text from the portal's map
(display.ts:204-209, the 4th copy the Investigator found). Dropping the column versus making it
nullable makes no difference to what a user sees, so I leave that choice to the Architect and the
Pragmatist.

## The gap from my seat: the clerk's copy of SR-10311

The plan fixes the customer-side seed only. mock-cis R__seed.sql:80-88 seeds `work_item` SR-10311 with
no `meterAccess`, plus extra keys (`requestId`, `accountId`, `submittedAt`). NIS-17 (Mock CIS work
queue, PR #32) serves that payload as `WorkItem.details` under the clerk's CONFIRMED filter. So the same
demo request fails the contract on the ops side. "The CIS never needed it" is true of the event, not
of the clerk's screen. Fix it in the same card: make the payload match the account seed, and add one
SeedTest case validating it against the schema next to AC #2. That is about 5 lines.

## Smallest right version

- **Demo-critical core (~15 lines plus 2 tests):** items 7 and 9, plus the CIS seed fix above.
- **The full plan** (M, ~80 code lines) is fine, given Data's empty queue and Sunday-morning slack.
- **Cut line:** if the card is not merged by Sunday night (the end-to-end-locally milestone), ship the
  core alone and move items 3, 4, 12 and 13 to a follow-on.

## Sample data (never-exempt 4 and the fake brand)

- The seed phone: use the fictional 555-01xx range (for example 614-555-0142), not just any 555
  number.
- `notes`: plain sample text with no name (for example "Side gate, meter on the left").
- The new correlation_id: any random 32-hex value, not all zeros. All zeros reads as a placeholder
  on screen.

## Slope

Neutral to good. The card removes the seed/API mismatch on a screen the demo shows. The CHECKs it adds
are the database's half of contracts that already exist. It adds no feature, no screen and no step.

## Recommendation

Build plan v1 now, with John's go-ahead as recorded ("2. yes"):
1. Add the CIS work_item SR-10311 seed fix and its SeedTest case.
2. Use the sample-data values above.
3. Land before NIS-34 applies V1 in Azure. If the card slips past Sunday night, ship the core alone.

## What would change my mind

- NIS-34 has already applied V1 to an Azure database: then the upgrade-path test (13) becomes
  demo-critical, not optional.
- NIS-17 merges first and its review rejects the extra payload keys: then the CIS seed fix becomes the
  card's first item.
- A UI or Services card on the move flow (NIS-23's Playwright video) needs Data's help today: that
  comes first, because the move flow is the demo's centrepiece.
