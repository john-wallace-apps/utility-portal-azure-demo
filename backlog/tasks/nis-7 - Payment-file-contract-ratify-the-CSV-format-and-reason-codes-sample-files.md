---
id: NIS-7
title: 'Payment file contract: ratify the CSV format and reason codes; sample files'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:49Z'
updated_date: '2026-12-05 18:40'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-13, NIS-19.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Data ↔ UI (the ops screen's reason texts). This card holds the contract; the UI lane restates the reason texts here.

Ratify `docs/contracts/payment-file.md`. Write `local/sample-files/` with a generator script: a clean file, the 1,845-row file with exactly three bad rows (account not found, duplicate payment id, bad amount), and a bad-header file.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 docs/contracts/payment-file.md marked RATIFIED
- [ ] #2 Generator produces the three sample files deterministically
- [ ] #3 The UI lane has restated the reason codes and texts on this card
- [ ] #4 Counsel convened; synthesis and John's decision on the card
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (Data, nisource-interview-3a, 2026-12-05)

**Still wanted?** Yes. It blocks NIS-19 (Payment Processor) and NIS-13 (ops console). If we do nothing, the processor has no ratified format, and the demo has no file to drop.

**Scope.** The smallest version that unblocks both cards:
1. Ratify `docs/contracts/payment-file.md`, settling the open points below.
2. Add `local/sample-files/`: a deterministic generator plus its three committed outputs.
3. Add one Testcontainers test that checks the committed files against the seeded database.
4. Mark the Database row of `docs/contracts/README.md` "(RATIFIED, NIS-6)", as NIS-6 round 3 F1 promised.

Done means: the four acceptance criteria are checked, and UI has restated the reason texts here.

**Goal.** Contracts first, then parallel lanes. This is the last unratified seam on the payment path, and it serves the Sunday milestone "a payment file from drop to posted".

**Approach: the contract.** The draft keeps its shape. It settles these points:
- **Sample names.** `PAY-20261201`, `-1202` and `-1203` are seeded history (John, 2026-12-05). Re-dropping one is a duplicate run.
  - This clash is wider than the card note says. The draft's bad-header sample, `PAY-20261201.csv`, is also a seeded run (REJECTED), so re-dropping it would never reach the header check.
  - New live names:
    - `PAY-20261204.csv`: the demo drop, 1,845 rows, 3 bad.
    - `PAY-20261205.csv`: clean, 60 rows.
    - `PAY-20261206.csv`: bad header.
  - All ids are fresh, `BANK-<file date>-NNNNNN`.
- **Row number.** `rowNumber` is the 1-based data row: the file's line number minus 1, because the header is line 1. The API says only `minimum: 1`, and NIS-19 and NIS-13 must agree on it.
- **Row positions in PAY-20261204.** The bad rows sit at the API example's positions:
  - row 212: ACCOUNT_NOT_FOUND, `0000-9981-02`, 54.10;
  - row 877: DUPLICATE_PAYMENT_ID, repeating `BANK-20261203-000877` / `0000-4410-77` / 120.00;
  - row 1503: BAD_AMOUNT, `0000-2307-15`, "12O.50".
  - The 1,842 good rows total exactly 171306.18, the example's `postedAmount`.
  - **Proposed, for John:** one good row pays the demo account: `BANK-20261204-000117`, `0000-1234-56`, 128.47, paid 2026-12-03.
    - Effect: the live drop takes Jordan's balance from 128.47 to 0.00, adds the payment to the feed and sends the payment email. That is the PRD's "payments arriving by bank file" story.
    - Without it, the customer side of the demo shows nothing from the file.
  - So the ops screen built from the spec's mock and the live run show the same numbers.
- **Precedence, when a row has several faults.**
  - Order: BAD_ROW (wrong column count, or a malformed payment_id) → BAD_AMOUNT → BAD_DATE → BAD_METHOD → ACCOUNT_NOT_FOUND (a malformed account id included) → DUPLICATE_PAYMENT_ID.
  - The ratified database CHECK fixes six codes, so no new code is added. Malformed ids map onto existing codes.
- **Duplicates within one file.** The first occurrence is processed. Each later one is DUPLICATE_PAYMENT_ID.
- **Lexical rules.**
  - No quoting. A quoted field fails its own column's check.
  - A leading UTF-8 BOM is tolerated.
  - One trailing newline at end of file is allowed. Any other blank line is a BAD_ROW.
  - Amount: positive, at most 10 integer digits (`numeric(12,2)`) and 2 decimals. Zero or negative is BAD_AMOUNT.
- **Reason texts** (UI restates these):
  - DUPLICATE loses its `{date}` placeholder. The portal maps reason code to text, and the API's `QuarantinedRow` gives the date only inside the ops-only `detail` string, so no field could fill it. New text: "Duplicate payment ID (already posted)". The date stays in `detail`.
  - BAD_AMOUNT becomes "Amount is missing or isn't a valid positive amount", to cover zero and negative.
  - BAD_ROW becomes "Row is malformed (wrong number of columns or a bad payment ID)".

**Approach: the generator and its check.**
- `local/sample-files/generate.mjs`: Node, no dependencies. A fixed-seed PRNG (mulberry32) writes the three files with `\n` endings, byte-identical on every run.
  - Good rows cycle the 50 seeded accounts.
  - Amounts are drawn, then the last good row is adjusted so the total is exact.
  - `node generate.mjs --check` regenerates into memory and diffs against the committed files.
- `services/db-schema-tests/.../SampleFilesTest.java` starts the seeded schema (NIS-6's harness) and reads the committed CSVs. It asserts:
  - every good row's account exists;
  - the row-212 account does not exist;
  - the row-877 row equals a seeded `cis.payment` (id, account, amount);
  - no other payment_id in any sample is in `cis.payment`;
  - no sample file name is a seeded `payment_run`;
  - the row counts, the bad-row positions and the 171306.18 total.

**Options considered (for the one-holder rule on seed values).**
- (a) Parse the seed SQL from the generator. One holder, but it parses SQL text with regexes: brittle, and it breaks on a reformat.
- (b) A shared values file read by the seed and the generator. Flyway SQL cannot read JSON without placeholders or templating, which touches every service's migration setup. Too much for this card.
- (c) The generator queries a seeded Testcontainers DB. One holder, but regenerating a sample then needs Docker and Maven.
- **(d) Chosen.** The generator keeps the few constants it needs. A test checks them against the seeded database, the real holder; the seed header comment is itself a copy. The copy is checked, so it cannot drift silently. A seed change that breaks the samples fails CI with the exact mismatch.
- The predecessor's line, "never a second hand-typed copy", is honoured in spirit: no unchecked copy. The counsel weighs (c) against (d).

**Reversibility.** The file format and the reason codes are a persisted, cross-lane contract. Once NIS-19 parses them and NIS-13 shows them, a change is its own card. Hence the precedence, row numbering and texts are settled now, not left to the parser. The sample files themselves are cheap to regenerate.

**What already knows this.**
- Sources:
  - the bank file itself (the only input);
  - the API's `PaymentRun` and `QuarantinedRow` examples (`contracts/account-api.openapi.yaml` 569–606), which this plan adopts;
  - `cis-internal.openapi.yaml` `postPaymentsBatch`: per-row POSTED / DUPLICATE / ACCOUNT_NOT_FOUND. NIS-19 maps these onto the file's codes, and this card does not change them.
- Holders and deciders:
  - `payment_ops.quarantined_row.reason_code` CHECK (six codes) and `reason_text NOT NULL` (database.md, ratified);
  - `payment_run.file_name UNIQUE` and the run-status CHECKs;
  - `cis.payment` payment_id pattern and `amount > 0`;
  - the seed's pinned values and run history;
  - the API's `QuarantinedRow.reasonCode` enum;
  - NIS-13 AC #2: texts match this contract exactly.
- Inherited rules:
  - a duplicate is quarantined, never dropped, and the ledger is never touched twice (class 3);
  - every row ends with exactly one outcome (class 3);
  - `detail` holds ids and dates only, never names (class 4).
- Forest: `tools/forest` is not adopted here (dev-practices.json notes). Grade by judgement only: CLEAN. The reason codes live in the DB CHECK, the API enum and this doc. That is three holders of one concern, but each is enforced and ratified, and there is no coupled or recurring signal to measure: MINOR at most. The test above ties the sample files to the DB.

**Debt.** Adds the generator's checked constants, a copy guarded by a test. Removes the clash in the draft. Nothing festers.

**NOT DOING.**
- A 200,000-row scale file (PRD headroom). *If we do nothing:* the load claim stays unmeasured until a card adds `--rows`, a few lines.
- Duplicate-run reporting (how a re-drop is surfaced). *If we do nothing:* NIS-19 decides it inside its own card. The contract already says "not processed again".
- Encoding other than UTF-8, quoted CSV, PGP. *If we do nothing:* a real bank file would need them; out of the demo.

**Way out.** None needed: this card refuses no user anything.

**Other handlers.** None: no input handling.

**Conflicts with principles.** "Fake brand, sample data": the files carry account ids and amounts only, no names. No conflict found.

**For the implementer.**
- Class 3: the samples must exercise a duplicate that exactly matches a seeded posted payment.
- Class 4: no names, emails or addresses in the files, and `detail` stays ids and dates only.
- Stay in Data's paths: `local/sample-files/`, `services/db-schema-tests`, `docs/contracts/payment-file.md`, plus the README index row.
- Write the journal and knowledge base last.

**Risk flag: flagged** (payment posting inputs). Guards proven by planting:
- a duplicate row whose amount drifts from the seed;
- a good row on an absent account;
- a reused file name;
- a total off by one cent.

Each must fail `SampleFilesTest`.

**Size band: M** (101–300 code). Estimate about 150 code (the generator), about 150 test lines, plus contract prose.
**Re-plan trigger:** about 600 code lines, or review round 3 not converging.

**Counsel:** yes (contract and seam). The core four only. No situational trigger: no Azure, auth or real customer data.

**Seams.** UI restates the reason texts and the row-number rule on this card (AC #3). Services (NIS-19's holder) is told the precedence and row-number rules. They are inputs to its parser, not a change to its ratified API.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, nisource-interview-d4, from NIS-6, now Done) — inputs and promises for this card:
1. PROMISED (NIS-6 review round 3, F1 GAP): in this card's PR, mark the Database row of docs/contracts/README.md "(RATIFIED, NIS-6)".
2. The seed pins the values below (database.md "Seed data", and the header of services/mock-cis/.../db/seed/R__seed.sql). The generator must READ them from there, never restate them.
   - Demo account 0000-1234-56. Its PAY-20261202 payment is BANK-20261202-000117, 96.20, paid 2026-12-01.
   - PAY-20261204's duplicate row repeats BANK-20261203-000877 (0000-4410-77, 120.00, posted 2026-12-03 from PAY-20261203.csv).
   - The bad-amount row uses 0000-2307-15 ("12O.50").
   - The not-found row uses 0000-9981-02, which is absent from the seed on purpose.
3. CONTRACT CLASH to resolve here. payment-file.md says sample PAY-20261202.csv is "clean, includes the demo account's $96.20". But the seed already has PAY-20261202.csv as a FINISHED run (POSTED, 1,977 rows), and the payment as posted (John, 2026-12-05: seed the run history). Re-dropping it is reported as a duplicate run and never processed. Reword the contract so PAY-20261202 is history, not a live demo drop. The live demo file is PAY-20261204.csv (1,845 rows, 3 bad). Any other clean sample must use a new file name and fresh payment ids.
4. Run ids are opaque uuids. payment_ops.quarantined_row has reason_code (payment-file.md's 6 codes, CHECKed), reason_text and detail (ops-only, e.g. "already posted on Dec 3").
5. UI restates the reason texts (AC #3). The UI lane holder is on the roster.

## UI restatement: ops reason texts (AC #3) — 2026-12-05, UI / nisource-interview-92
Agreed, checked against the design's ops screen (Admin.dc.html: "Account not found in billing system", "Duplicate payment ID (already posted Dec 3)", "Amount isn't a number").
- I agree all six texts as proposed: DUPLICATE_PAYMENT_ID "Duplicate payment ID (already posted)", ACCOUNT_NOT_FOUND "Account not found in billing system", BAD_AMOUNT "Amount is missing or isn't a valid positive amount", BAD_DATE "Payment date is missing, malformed or in the future", BAD_METHOD "Unknown payment method", BAD_ROW "Row is malformed (wrong number of columns or a bad payment ID)".
- NIS-13 shows the reason text, then the ops-only `detail` in secondary text when it is present. That keeps the design's "(already posted Dec 3)" information without a {date} placeholder. Please make sure DUPLICATE rows carry the earlier posting date in `detail`.
- The portal maps `reasonCode` to these texts. An unknown code shows the raw code, never a blank.
- rowNumber is the 1-based data row (the file line minus 1): agreed. The column header reads "Row".
- PAY-20261204.csv matching the account-api example (rows 212, 877 and 1503 bad; 1,842 posted for 171306.18): agreed, and NIS-13's screenshot will show it.
<!-- SECTION:NOTES:END -->
