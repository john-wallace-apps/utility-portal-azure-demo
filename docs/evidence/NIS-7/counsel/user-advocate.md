# NIS-7 counsel: User advocate

Seat: the customer, the ops clerk and the demo audience. Inputs: the plan and draft at 98ea3da, the UI restatement (04649b9), and the Investigator's report, whose corrections I take as fact.

## My read

**This is the next thing.** It is the last unratified contract on the payment path (handoff §4, Saturday). It blocks NIS-19 (Payment Processor) and NIS-13 (ops console), and the Sunday milestone "a payment file from drop to posted" (prd.md:103) depends on it. Renaming the live samples away from the seeded runs is necessary: the draft's demo drop would have come back "duplicate run" on stage.

**The proposed 128.47 row for the demo account: yes, strongly.** Without it, the file story ends on the ops screen and the customer never sees it. With it, the audience sees one drop change three things: Jordan's balance goes from 128.47 to 0.00, the payment history shows "PAY-20261204" as its bank file (prd.md:40), and the payment email arrives. That one row is what ties the integration story to the customer. John has to say yes to it (it is marked "for John").

**The gap that would embarrass the demo (Investigator, "left out").** Good rows "cycle the 50 seeded accounts", and that set includes 0000-1234-56. Spread evenly, that is about 37 rows for the demo account. Under John's running-ledger rule ("all statements − all posted payments"), its balance would drop to roughly minus $3,000 on screen: a dead giveaway of fake data, and confusing for a customer. The demo account must be left out of the cycle and appear exactly once, as the 128.47 row. The test should check that.

**Ops clerk: the duplicate row's `detail`.** The UI will show the reason text and then `detail` in secondary text (04649b9). No document fixes `detail`'s format. The API example, `Already posted 2026-12-03 in <run uuid>`, would put a uuid in front of the clerk and the audience. A clerk thinks in files, not uuids. NIS-19's note says an in-file repeat's `detail` never says "already posted", but no wording is given for that case either. Two lines in the contract settle it:
- a ledger duplicate: `Already posted 2026-12-03 from PAY-20261203.csv`;
- an in-file repeat: `Repeats row <n> of this file`.
Ids and dates only, so it stays inside class 4.

**Rehearsal.** The demo runs once per database: `file_name` is UNIQUE, and after one drop Jordan's balance already reads 0.00. John will rehearse more than once before Wednesday. Nothing here has to build a reset. But the plan should list it in NOT DOING with a named owner (Data, or Platform for the Azure database). If we do nothing: the second rehearsal, or the live demo after a rehearsal, shows "duplicate run" and a balance that is already 0.00.

**Smaller points (no change to scope):**
- Each posted row sends one email, so one drop sends about 1,842 (Investigator). In Mailpit, Jordan's email is buried among them. That is for the NIS-18 (notification worker) holder and the demo script to know about, not for this card. One line in the Services seam message is enough.
- Correct the plan's claim that the mock screen and the live run "show the same numbers": that holds for the PAY-20261204 row only. The history rows differ (Investigator #6). The live screen is what gets demoed, so this is not a blocker.
- The API's "running" example is named `PAY-20261205.csv`, the same name as the clean sample. That is harmless, because the mock never meets the live system. If the clean sample becomes `PAY-20261207.csv`, nobody ever has to ask.
- Every `paid_on` should be on or before 2026-12-04, so no sample row can ever turn BAD_DATE under "not in the future".
- The draft's column heading "Customer-safe text (ops screen)" should read "Ops text". Customers never see these texts.

## Smallest right version

The plan as written, plus the three changes below. That is about 10 lines of contract prose, about 3 lines in the generator, and one test assertion. The M band is unchanged.

## Slope verdict

Flat. The plan settles what two lanes would otherwise each decide, and the changes add no mechanism.

## Recommendation, ranked (at most three)

1. **Leave the demo account out of the cycled good rows. It gets exactly one row, 128.47, if John agrees to the row.** `SampleFilesTest` asserts the demo account appears exactly once. Without this, the customer screen shows a large negative balance.
2. **Fix the duplicate `detail` format in the contract**: date plus file name, never a uuid, and give the in-file repeat its own line. This is the one thing the clerk reads that nobody has defined yet.
3. **Put "rehearsal reset" in NOT DOING with an owner** and its if-we-do-nothing line.

## Steelman and what would change my mind

The Pragmatist may say the `detail` format belongs to NIS-19. But the UI already depends on `detail` to keep the design's "already posted Dec 3", so it is part of the seam, and leaving it to NIS-19 means it gets decided twice. I would drop item 2 if John says he does not care what the secondary text says. I would drop the 128.47 row if John would rather keep the customer side untouched by the file. Then item 1 still holds: the demo account stays out of the cycle entirely.
