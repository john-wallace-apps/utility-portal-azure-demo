# NIS-7 counsel: Pragmatist

Mode: contract. Material: the NIS-7 plan and the payment-file.md draft at 98ea3da, with the Investigator's corrections taken as fact.

## Read

The plan is about the right size. It has four parts: the contract prose, a generator of about 150 lines, one Testcontainers test of about 150 lines, and the README row. All of it sits in Data's paths. It fits Saturday, and it must, because NIS-19 (Payment Processor) is Sunday's work and parses this format. The settled points (row number, precedence, lexical rules, texts) each cost a line or two of prose now. Leaving them to the parser would cost a cross-lane argument in NIS-19 or NIS-13 review later, so settling them is not over-engineering. Two things are wrong and must change before code (1 and 2 below). One thing can go (3). One gap needs an owner, but not on this card (4).

## Smallest version that is right (about 280 lines of code and test, plus prose; band M holds)

1. **Defect: keep the demo account, and the named accounts, out of the good-row cycle.** "Good rows cycle the 50 seeded accounts" gives about 37 rows to 0000-1234-56. Under John's running ledger (2026-12-05), Jordan's balance would go far below 0.00 on demo day. Cycle only the 47 generated accounts (0000-5004-04 to 0000-5050-50). Add the single 128.47 demo row if John says yes. That is one line in the generator and one assertion in the test ("only the pinned row touches 0000-1234-56"). I support the 128.47 row: it is the only thing that shows the bank file on the customer side, and the PRD story needs it.
2. **Wording that must not be trimmed (class 3): the in-file duplicate rule.** Investigator #14: NIS-19's ratified-side note says dedupe compares against the first occurrence actually *sent*. If that occurrence was quarantined, a later valid repeat is posted. The plan says "first occurrence processed". One sentence fixes it. It also stops NIS-16 (in progress, which cites this rule) from building on the old wording.
3. **Cut `generate.mjs --check`.** Investigator: nothing runs it, and adding a CI step is Platform's path (`.github/`). The guard that matters is SampleFilesTest under `mvn verify`, which checks the committed files against the real seed. *If we do nothing:* someone who edits the generator and forgets to regenerate sees it in their own git diff. Saves about 20 lines and one moving part. Assert the 171306.18 total inside the generator as it writes, and in the test. Do not add a third check.
4. **Gap, not this card: resetting for a rehearsal.** `file_name` is UNIQUE, so PAY-20261204 drops once per database. *If we do nothing:* a Monday Azure rehearsal makes Tuesday's live drop a "duplicate run" in front of the panel. That is a demo-killing failure, so it needs a home: a line on the Platform deploy or runbook card ("reset payment_ops and cis to seed before the demo"), raised to John. Do not build a `--date` re-skin of the file here.

**Cheap and worth a line now** (each one sentence in the contract, so they cost less than a later disagreement):
- Fix the duplicate `detail` format, e.g. `Already posted YYYY-MM-DD`. Today three documents show three formats, and UI asked for the date (04649b9).
- `paid_on` "not in the future" is judged against today's date in America/New_York, the same zone database.md uses for `postedOn`.
- Rename the clean sample away from `PAY-20261205.csv`, the API's "running" example file name (Investigator #2). Use PAY-20261206 for the clean file and PAY-20261207 for the bad header. It costs nothing and avoids a confusing mock-vs-live screen.

**Defer, with their cost:**
- **History totals differ between the API example and the seed** (Investigator #6: Dec 2 and Dec 3 postedAmount and finishedAt). *If we do nothing:* the ops screen built against MSW shows different Dec 2 and Dec 3 numbers from the live run. Nobody sees it unless they compare the two. Fixing the API is a gated contract change, and the seed belongs to NIS-6, which is Done. Drop the plan's claim that both sources show "the same numbers" and narrow it to the PAY-20261204 row.
- **About 1,842 emails per drop** (one per posted row, through NIS-18). *If we do nothing:* Mailpit fills up locally, and Azure only logs them. Basic tier is fine at that volume. It is NIS-18's concern.
- The plan's NOT DOING list stands as written (the 200k-row file, duplicate-run reporting, other encodings).

## Slope

This card adds a contract, one generator and one test, and nothing festers. Option (d), a constants copy checked against the database, is the cheap right answer. Option (c) would make every regeneration need Docker and Maven for no demo gain. Option (d) honours NIS-6's "no unchecked second copy" because the copy is tested. Do not let the lexical rules grow: no encodings, no quoting variants, no tests for every combination of faults. Testing precedence is NIS-19's job, not this card's.

## Size honesty and the loop

Growth will come from the prose, as each counsel point becomes a paragraph, not from the code. The re-plan trigger is right: about 600 lines, or round 3. Aim for round 1 to close it. Each fix above is one line, so do not open a round 2 to re-review the wording of a one-line fix.

## Recommendation

Ratify tonight with fixes 1 and 2, cut 3, and route 4 to Platform through John. Take the three one-line settlements. Defer the history-total mismatch with its line.

## What would change my mind

- If John wants the history runs on the ops screen to match the mock exactly in the demo, a seed tweak becomes worth doing. Data owns the seed, so it is about four values, as a follow-on card.
- If CI could run Node in Data's paths without touching `.github/`, `--check` would be free to keep.
