# NIS-7 counsel: Architect

Material: the NIS-7 plan and the payment-file.md draft at 98ea3da; the Investigator's report; contracts/cis-internal.openapi.yaml `postPaymentsBatch` (lines 145-160); account-api.openapi.yaml `PaymentRun`/`QuarantinedRow`; database.md:92; the NIS-19 notes; lanes.md:12-13; architecture.md section 3.2 and line 158. Checked on origin/main fda51c9, 2026-12-05.

## Read

The plan has the right shape and is in the right lane. Fixing row numbering, precedence and texts before NIS-19 parses them is correct, because they are hard to change later. One thing must change before ratification: **the precedence as written does not agree with the ratified batch seam.** The plan orders `... BAD_METHOD -> ACCOUNT_NOT_FOUND -> DUPLICATE_PAYMENT_ID` as one list. The two codes are decided in different places, though:

- **In-file repeats** are removed by the processor *before* batching (cis-internal:153-157). They are compared against the first occurrence actually *sent* (NIS-19 note, class 3).
- **Malformed account ids** cannot be sent at all: they fail the `AccountId` pattern, and that is a 422 for the whole batch.
- **Ledger duplicates and ACCOUNT_NOT_FOUND** come back from the CIS. The CIS contract does not say which one wins when a row is both.

So an in-file repeat on an absent account comes out DUPLICATE, whatever the list says. The contract must describe the mechanism, or NIS-19 and NIS-16 will each decide it differently.

Azure (ADR-006): the format survives. Two small assumptions need naming:
- **"Not in the future" needs a clock.** Container Apps runs in UTC. Between 19:00 and 24:00 ET, a UTC "today" accepts tomorrow's ET date. Use the America/New_York business date of processing, which is database.md's rule for `postedOn`.
- **`file_name` is the base name.** In Azure the Logic App hands over a blob path (`payments-inbox/PAY-...csv`). The UNIQUE duplicate-run key must not depend on that path.

## What already knows this (graded by section 3; forest not adopted, so judgement only)

- **Reason texts: MINOR.** Three holders: the contract table (the home), the portal map (the ratified API says "the portal maps them"), and `quarantined_row.reason_text NOT NULL`. NIS-19 must fill that column from a Java copy, and no API field reads it. It is a holder with no reader, so it will drift unseen. This is not this card's concern: card it.
- **Seed values in the generator, option (d): MINOR. I back (d) over (c).** (c) makes regenerating a file depend on Docker and Maven. Under (d) the copy is checked by a test that runs in `mvn verify` (db-schema-tests is in the reactor, services/pom.xml:28).
  - The evidence that unchecked copies drift is already in the repo. The API example and the seed disagree on the 1202 and 1203 history: amounts 183940.55 vs 183412.55 and 149872.40 vs 149870.30, and the finishedAt seconds differ. So the plan's claim that the mock and the live data show the same numbers holds only for the 1204 run.
  - The plan also types 171306.18 and the row positions a third time, in the test.
- `generate.mjs --check` is run by nothing (CI is Platform's path). The test reads the committed CSVs, so generator drift is harmless. Do not present `--check` as a guard.

**Challenge the frame.** I tried three framings:
- **Serve the texts from the server**, with `reason_text` as the one home. Rejected: it contradicts the ratified API and still needs a Java copy.
- **Have the generator query the database** (option c). Rejected for its Docker coupling.
- **Make the OpenAPI example the one home for the demo run's numbers.** Adopted: change 2 below.

Beyond that, the frame holds.

## Smallest right version: the plan plus about 25 lines of contract prose and about 20 test lines (still M)

**Changes, ranked:**

1. **Write precedence as two stages that match the seam.**
   - Stage 1, local checks: BAD_ROW -> BAD_AMOUNT -> BAD_DATE -> BAD_METHOD -> malformed account (ACCOUNT_NOT_FOUND, decided locally and never sent) -> in-file repeat of the first occurrence *sent* (DUPLICATE_PAYMENT_ID).
   - Stage 2: the CIS outcome as returned (ledger DUPLICATE or ACCOUNT_NOT_FOUND). The contract says the CIS decides when a row is both.
   - Fix the `detail` formats:
     - ledger duplicate: `Already posted YYYY-MM-DD in <runId>`, as in the API example; drop ` in <runId>` when `original.runId` is null;
     - in-file repeat: `Repeats row N`.
   - Add the two Azure rules above: the America/New_York clock, and `file_name` as the base name.
2. **One home per number in `SampleFilesTest`.**
   - Read the 1204 expectations (the three rows, 1,842 rows, 171306.18) from the account-api.openapi.yaml example. Do not retype them.
   - Assert that the demo row's amount equals the seeded ledger balance (the SeedTest query). Do not type 128.47.
   - Exclude 0000-1234-56 from the cycled good rows. Otherwise its about 37 rows drive the running-ledger balance negative.
3. **Record, do not build:**
   - Card a Data S card: drop or relax `quarantined_row.reason_text`. That is a database contract change and its own card.
   - Either align the seed history to the API example (Data path, a repeatable `R__` file, 4 values) or strike the "same numbers" claim.
   - Fix architecture.md:158, which says sample files are Platform's lane. lanes.md:12 gives them to Data. One line, in this PR.

**Slope:** flat. The card removes a clash and adds one checked copy. Changes 1 and 2 make it remove a drift rather than add one.

**Not mine, flagged:** the demo runs once per database (`file_name` UNIQUE, the seed's `ON CONFLICT DO NOTHING`), in Azure as well as locally. NOT DOING should carry the reset, with "if we do nothing: the second rehearsal shows a duplicate run".

**What would change my mind:**
- If the Mock CIS (NIS-16) already pre-validates accounts for the processor, a single precedence list could stand.
- If the portal's MSW mocks do not use the OpenAPI examples, the history mismatch no longer matters.
