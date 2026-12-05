---
id: NIS-7
title: 'Payment file contract: ratify the CSV format and reason codes; sample files'
status: Done
assignee:
  - data
created_date: '2026-12-05T05:34:49Z'
updated_date: '2026-12-05 20:16'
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
- [x] #1 docs/contracts/payment-file.md marked RATIFIED
- [x] #2 Generator produces the three sample files deterministically
- [x] #3 The UI lane has restated the reason codes and texts on this card
- [x] #4 Counsel convened; synthesis and John's decision on the card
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

## Senior Counsel — contract (2026-12-05)

**Seats:** the Investigator, then the core four: User advocate, Risk steward, Architect and Pragmatist. No situational trigger applied (no Azure resource, no auth, no real customer data). All typed agents. Worktree checked clean apart from the reports. Reports: docs/evidence/NIS-7/counsel/.

**Facts (Investigator):**
- 17 of the plan's 20 claims are confirmed.
- WRONG: "the mock and the live ops screen show the same numbers". That holds only for PAY-20261204. The seeded history disagrees with the API example: 1202 posted 183412.55 in the seed vs 183940.55 in the example, 1203 149870.30 vs 149872.40, and the finish times differ.
- STALE: the in-file duplicate rule missed NIS-19's qualifier "first occurrence actually SENT".
- PAY-20261205 is also the API's "running" example name.
- UNCHECKABLE: the design artifact (private). John can check it.

**Agreement (every seat):**
- Right card, right size (M), in lane.
- The demo account must be left out of the cycled good rows: about 37 rows would push Jordan's running balance far below 0. Already fixed in the draft generator, and the test asserts the demo account appears exactly once.
- Option (d) beats (c): constants checked by a database test, not a generator that needs Docker.
- The demo drop works once per database, so a reset belongs in NOT DOING with an owner.
- Three seats: `generate.mjs --check` guards nothing, because CI never runs it.

**Splits:**
- VALUE (John): one good row paying the demo account its 128.47, so the drop zeroes Jordan's balance and shows on the customer side. Every seat supports it.
- No safety split. Risk's three class-3 findings (F1 to F3) are all FIXED in the contract here, none softened.

**Slope:** flat. With the changes below, the card removes drift (the duplicate rule, the re-drop rule, the hand-typed test numbers) rather than adding it.

**Recommendation, adopted (the smallest change, ranked):**
1. (Risk F1, Architect 1) Precedence in two stages that match the seam.
   - Stage 1, decided in the processor: BAD_ROW, then BAD_AMOUNT, BAD_DATE, BAD_METHOD, then a malformed account id as ACCOUNT_NOT_FOUND (never sent), then an in-file repeat as DUPLICATE_PAYMENT_ID.
   - Stage 2: the CIS outcome as returned (ledger DUPLICATE or ACCOUNT_NOT_FOUND). Which wins when both apply is the CIS's call.
2. (Risk F2) In-file dedupe compares only against the first occurrence actually sent, in NIS-19's words.
   - `detail` takes two forms: "Already posted YYYY-MM-DD in <runId>" (the run part dropped when unknown), and "Repeats row N".
   - This also meets UI's ask for the date.
3. (Risk F3) The re-drop rule points at database.md: a FINISHED file name is a duplicate run, and a RUNNING one resumes. No restatement.
4. (Architect, Pragmatist) Small settlements:
   - "not in the future" is judged on the America/New_York business date at processing;
   - `file_name` is the base name (Azure passes a blob path);
   - the amount pattern is `^\d{1,10}(\.\d{1,2})?$`, parsed as a decimal, never a float;
   - the column heading becomes "Ops text".
5. Samples renamed:
   - PAY-20261204 (demo);
   - PAY-20261206 (clean), away from the "running" example's name;
   - PAY-20261207 (bad header).
6. (Architect 2) SampleFilesTest reads PAY-20261204's expectations (bad rows, counts, total) from the account-api example rather than retyping them. The demo row is checked against the seeded balance.
7. Drop `--check`. A generator edit without a regenerate shows in the author's own diff.
8. architecture.md:158 says sample files are Platform's. Fixed to Data, as lanes.md says.

**Recorded, not built:**
- The `reason_text NOT NULL` column is a third copy of the texts that nothing reads. Added to NIS-37 (DB: tighten checks to the API enums), already a gated database-contract change.
- The history runs differ from the API example. GAP. If we do nothing: the mock and live ops screens differ only on the Dec 2 and Dec 3 rows.
- Rehearsal reset: ROUTED to Platform as a note. If we do nothing: a second drop of PAY-20261204 on the same database shows "duplicate run".
- One drop sends about 1,842 payment emails: ROUTED as a note to NIS-18's (notification worker) holder.

**Dropped:** none.

**Mechanism:** the class-3 qualifier lived only on another card's notes. The cheapest fix is nothing new: the contract now holds it, so the next reader finds it in one place.

changed: precedence (one list → two stages), the in-file dedupe wording, the re-drop rule, the sample names, the test's source of numbers, `--check` cut.
became: a contract NIS-19 can build without deciding class-3 behaviour itself.
counsel paid: yes. F1 would have produced a run record counting a payment twice while the ledger held it once.

2026-12-05 (Data): built and in review.
- PR #12 at 7ef1143. Review round 1 is running (typed reviewer).
- Suite: db-schema-tests 73 run, 0 failed. 8 guards proven by planting (docs/evidence/NIS-7/guards-proven.txt).
- Driven: the generator ran twice and was byte-identical (shasum -c OK on all three files). Rows 117, 212, 877 and 1503 were read back as planned, and the good rows total 171306.18. There is no processor yet (NIS-19), so nothing downstream can be driven.
- Size: card-size reports 2011 "code", of which 1,920 are the generated CSVs (unknown extension). The real code is about 91 lines, so the M band holds.
- Adopted from the counsel, by synthesis: all items 1-8.
- Open for John: the 128.47 demo-account row in PAY-20261204 (built in; easy to remove).
- Routed: rehearsal reset to Platform (nisource-interview-95); reason_text to NIS-37; email volume to Services for NIS-18.
- UI restatement (04649b9) also asked that DUPLICATE detail carry the date: the contract's detail table does.

## Review dispositions — round 1 (3ed0e1f..7ef1143)
- F1 The contract allowed amounts with 0 or 1 decimals, which the CIS Money pattern (`^-?\d+\.\d{2}$`) rejects as a whole-batch 422: FIXED in 1f9dd4d. A valid amount is sent as a two-place decimal string (96.2 → 96.20). Also in 08c6813, from Services' NIS-16 review: a paid_on before 1900-01-01 is BAD_DATE in stage 1, because the batch API now 422s it for the whole batch.
- F2 The recorded proof of the duplicate-row guard was a container crash, not an assertion: FIXED in 1f9dd4d and 08c6813. prove-guards.sh now names the test method that must fail. Any error is INCONCLUSIVE, never PROVEN. The file-name plant copies rather than moves, so no sibling test errors. Re-run at 08c6813: 8/8 PROVEN, each by its named assertion.
- F3 The PR conflicted with main, so no CI and no CodeQL: FIXED in cda9243. Merged origin/main; only journal.md and knowledge-base.md conflicted (append-only, both sides kept). CI and CodeQL to be read at the round-2 head.
- F4 AC #4 is open: John has not yet decided on the row-117 demo payment: GAP until John answers. It blocks the merge through the DoD. If he says no, I remove the row before merge, not after ratification.
- F5 architecture.md:158 relabelled all of local/ as Data's: FIXED in 1f9dd4d ("nginx, keycloak realm (Platform lane); sample-files/ (Data lane)").
- F6 The test's quarantine regex scanned the whole API file and unboxed with no null check: FIXED in 1f9dd4d. It is scoped to getQuarantinedRows' example, and fails naming the example if a code is missing or repeated. The bad rows' values are still typed in the test: they are the planted faults, and the same values sit in the contract's sample list. DROPPED that half, for the reviewer's DEFER reason.
- F7 prove-guards.sh is macOS-only (BSD sed): DROPPED, for the reviewer's reason. The script now says so in a comment.
- F8 PAY-20261206 is dated a Sunday: DROPPED, for the reviewer's reason.
- F9 The seeded history differs from the API examples: out of range; already a GAP (counsel).
- CodeQL: no analysis on refs/pull/12/merge at 7ef1143 (because of the conflict); to be read at the round-2 head.
- examined: all 17 files in the range; cis-internal.openapi.yaml 144-265; account-api.openapi.yaml 569-606 and 799-820; V1__cis_schema.sql; R__seed.sql; database.md:92; lanes.md:12-13; ci.yml; codeql.yml; the card. Commands: git diff, mvn suite (73/0), scratch-clone regeneration, prove-guards.sh, git merge-tree, gh pr view/checks, the code-scanning API, a regex comparison, PII and secret greps, /code-review high.
- Suite at 08c6813: 73 run, 0 failed.

## Review dispositions — round 2 (7ef1143..08c6813)
- No FIX NOW; the findings converge. All of round 1's FIXED items hold. The reviewer re-ran the guards at 08c6813: 8/8 PROVEN by named assertion. Suite 73/0. CI green (portal, services, tools, analyze x2, CodeQL). CodeQL: 0 open alerts on refs/pull/12/merge (analyses on merge 89db829, a child of 08c6813).
- F1 The 1900 bound (and NIS-16's other whole-batch 422 rules) live in NIS-16's code, not in the ratified cis-internal.openapi.yaml: ROUTED to Services for NIS-16 (mock CIS batch), to write its whole-batch 422 rules into the CIS contract (a gated contract change). If we do nothing: payment-file.md stays the only written home of the 1900 bound; NIS-7's stage-1 check is safe either way.
- F2 SampleFilesTest's `from < 0` check runs after the substring that would already throw: DROPPED, for the reviewer's reason (the test still fails loudly).
- F3 prove-guards.sh's comment promises more than the code checks (a compile failure reads NOT CAUGHT, not INCONCLUSIVE): DROPPED, for the reviewer's reason (it can never give a false PROVEN).
- F4 prove-guards.sh has no trap to undo a plant on Ctrl-C: DROPPED, for the reviewer's reason (plants show in git status).
- F5 The merge put the NIS-7 KB bullet under the NIS-10 heading, the journal lacks a blank line, and the journal has no line for the review rounds: DROPPED as a separate fix. The journal entry for the review rounds and the KB placement ride the final main merge before the squash, with a round-3 review of that delta.
- examined: the card; code-review.md, card-review.md, reviewer.md; payment-file.md; SampleFilesTest.java 60-219; prove-guards.sh; guards-proven.txt; architecture.md:158; cis-internal.openapi.yaml 225-250; account-api.openapi.yaml 582-614 and 799-807; NIS-16 PaymentBatchService.java 55-110; the journal and KB merge resolution. Commands: gh pr view/checks, git diff/show, the merge-side diffs, mvn (73/0), prove-guards.sh in a scratch clone (8/8), jshell, the code-scanning API, PII and secret greps, /code-review high.
- WAITING on John: AC #4, the row-117 demo-account payment (128.47) in PAY-20261204. Asked 14:03, again 14:24. Merge after his answer: merge main, add the journal and KB lines, run a round-3 review of that delta, then squash with --match-head-commit.

2026-12-05 (John, verbatim, to "Should row 117 of the demo file PAY-20261204.csv pay Jordan's 128.47 ...?"): "1. yes"
- AC #4 closes: the counsel's VALUE split is decided; the row stays.

## Review dispositions — round 3 (08c6813..10cee08)
- No FIX NOW; converged (3 FIX NOW, then 0, then 0). The delta is a main merge plus the journal and KB lines promised in round 2 (author's part: journal +20/-17, KB +14/-8, read with --remerge-diff). Suite 73/0; the samples regenerate byte-identical; round 2's 8/8 PROVEN stands (no test, sample or generator change).
- F1 The KB "Seams (NIS-7)" entry quotes the CIS schema's Money pattern, not the validator's stricter `^-?\d{1,10}\.\d{2}$`: DROPPED, for the reviewer's reason. payment-file.md, NIS-19's note and NIS-41 hold the real bounds.
- F2 KB and journal layout nits (blank lines; the NIS-5 bullets under an NIS-8 heading, misplaced before this card): DROPPED (style). Round 2's F5 promise holds: the NIS-7 bullets now sit under their own Data heading.
- F3 A merge commit's own content is invisible to `git log -p`: DROPPED. The squash puts it in the PR diff.
- CodeQL: 0 open on refs/pull/12/merge (analysis on 25d4995, a child of 10cee08). CI green: portal, services, tools, analyze x2, CodeQL.
- examined: reviewer.md, code-review.md, card-review.md, nis-implement §3; the card; the journal and KB resolution; payment-file.md 13, 49-50, 74; PaymentBatch.java 25-32; PaymentBatchService.java 62-79; the NIS-19, NIS-41 and NIS-16 card diffs. Commands: gh pr view/checks, the code-scanning and commits APIs, git diff/log/show --remerge-diff/merge-tree, mvn (73/0), the generator in a scratch clone, a secrets/email grep, /code-review high.

## Closing note (2026-12-05, Data, nisource-interview-3a)
Shipped in PR #12, squash-merged as 1ddd49f at reviewed head 10cee08.
- What shipped:
  - docs/contracts/payment-file.md RATIFIED: row number (line − 1); two-stage precedence (processor, then CIS); in-file dedupe against the first row sent; detail formats; lexical rules; amounts sent as two-place strings; paid_on from 1900 to today's New York business date; file_name as the base name; the re-drop rule by reference to database.md.
  - local/sample-files/generate.mjs (deterministic) and three samples:
    - PAY-20261204: the demo, matching the account-api examples, with row 117 paying Jordan's 128.47 (John: "1. yes");
    - PAY-20261206: clean;
    - PAY-20261207: bad header.
  - services/db-schema-tests SampleFilesTest (10 tests): the samples against the seeded database and the API examples.
  - Contracts README: Database and Payment file marked RATIFIED (NIS-6's promise kept). architecture.md: local/ lanes corrected.
- Tests: 73 run, 0 failed. 8 guards proven by planting, each by its named assertion (docs/evidence/NIS-7/).
- Checks: CI green at 10cee08; CodeQL 0 open.
- Size: planned M -> actual 2011 code / 17 comment / 196 test. 1,920 of the "code" lines are the generated CSVs (card-size counts the unknown extension as code); the generator is about 91 lines of code, within M.
- Review: 3 rounds by the typed reviewer.
  - Round 1: 3 FIX NOW, all FIXED (two-place amounts, guard-proof script, conflict). Also FIXED: the architecture line and the test regex scope.
  - Round 2: clean. The CIS whole-batch rules were routed to Services, now NIS-41 (CIS contract wording).
  - Round 3: clean.
- Follow-ons:
  - NIS-19 (Payment Processor) is unblocked on this contract.
  - NIS-13 (ops console) is unblocked on the texts.
  - NIS-40 (DB tests: switch to ServiceDatabase) is ready now that NIS-16 has merged.
  - Rehearsal reset: routed to Platform.
  - reason_text column: on NIS-37 (DB: tighten checks to the API enums).
<!-- SECTION:NOTES:END -->
