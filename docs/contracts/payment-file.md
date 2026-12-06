# Payment file contract

**Status:** RATIFIED by NIS-7 (payment file contract), 2026-12-05. The Data lane holds it. The UI lane
restated the reason texts and the row number on the card (board commit 04649b9). The Services lane
builds against it in NIS-19 (Payment Processor). `local/sample-files/` holds the samples; a change
here is its own card, with the same restatement. **Amended by NIS-43** (2026-12-06): the file-name rule,
the run's business date, the in-file repeat sentence and two ops texts; UI restated the texts on NIS-43.

The bank sends a nightly CSV, one file per business day, named `PAY-YYYYMMDD.csv`. It is UTF-8, comma
separated, with `\n` or `\r\n` line endings, and its first line is a header.

## File name and re-drops

- `file_name` is the base name (`PAY-20261204.csv`), never a path. In Azure the trigger passes a
  blob path; the processor strips it.
- **The name rule.** The base name must match `^PAY-[0-9]{8}\.csv$`, the `payment.posted.v1` event's
  `fileName` pattern (this contract is the rule's home; `PaymentRunServiceFileNameTest` holds the
  processor and the schema to it). The pattern fixes the length at 16. The eight digits are not
  checked as a date.
- A file with any other name is **refused before a run exists**: nothing is parsed, posted or
  quarantined, and no run appears to ops. The way out is to rename the file to the rule and drop it
  again. How the refusal is reported (exit code, logs) is the processor's
  (`services/payment-processor/README.md`).
- Which re-drops are duplicate runs is `docs/contracts/database.md`'s rule (`payment_run.file_name`
  is unique):
  - re-dropping a FINISHED file is a duplicate run and is never processed again;
  - a run left RUNNING by a crash resumes under the same run id.
  How a duplicate run is reported is NIS-19's.

## Lexical rules

- A leading UTF-8 byte-order mark is ignored.
- A single newline at the end of the file is allowed. Any other empty line is a row, and it is a
  `BAD_ROW`.
- There is no quoting or escaping. A field that contains quotes fails its own column's check.
- Fields are not trimmed. A space is part of the value, so it fails the column's check.

## Header (exact, in this order)

```
payment_id,account_id,amount,paid_on,method
```

A file whose header differs in any way is **rejected whole**: run status `REJECTED`, nothing posted,
reason `BAD_HEADER`.

## Row number

`rowNumber` (API) and `row_number` (database) count data rows from 1: **the file's line number minus 1**.
The header is line 1, so row 212 is line 213.

## Columns

| Column | Format | Example |
|---|---|---|
| `payment_id` | the bank's unique id, `^[A-Z0-9-]{6,40}$` | `BANK-20261202-000117` |
| `account_id` | `^\d{4}-\d{4}-\d{2}$` | `0000-1234-56` |
| `amount` | `^\d{1,10}(\.\d{1,2})?$` and greater than zero. Parsed as a decimal, never a float. No sign, currency symbol or thousands separator. A valid amount is **sent to the CIS as a two-place decimal string** (`96.2` → `96.20`, `96` → `96.00`), because the batch API's `Money` is `^-?\d+\.\d{2}$` and one malformed row is a 422 for the whole batch. | `96.20` |
| `paid_on` | `YYYY-MM-DD`, a real date, not before 1900-01-01 (the batch API refuses earlier years for the whole batch) and not after the **run's business date** (below) | `2026-12-01` |
| `method` | `BANK_BILL_PAY` \| `ACH` \| `LOCKBOX` | `BANK_BILL_PAY` |

**The run's business date** is the date of `payment_run.started_at` in America/New_York
(`docs/contracts/database.md`). It is fixed when the run is created and is the same on every pass, so
a run resumed after midnight decides stage 1 as its first pass did. It is not the posting's business
date (`postedOn`, which `detail`'s "Already posted" shows); after a resume past midnight the two can
differ. Rows already quarantined in the run are final: a resume never re-judges or resends them.

## Row outcomes and reason codes

Every row ends in exactly one outcome, and a run's counts add up to its row count. The six codes are
fixed by `payment_ops.quarantined_row`'s CHECK and the API's `QuarantinedRow.reasonCode`.

| Outcome | Reason code | Ops text (the portal shows it) |
|---|---|---|
| POSTED | — | — |
| QUARANTINED | `DUPLICATE_PAYMENT_ID` | Duplicate payment ID |
| QUARANTINED | `ACCOUNT_NOT_FOUND` | Account ID is malformed or not in billing system |
| QUARANTINED | `BAD_AMOUNT` | Amount is missing or isn't a valid positive amount |
| QUARANTINED | `BAD_DATE` | Payment date is missing, malformed or in the future |
| QUARANTINED | `BAD_METHOD` | Unknown payment method |
| QUARANTINED | `BAD_ROW` | Row is malformed (wrong number of columns or a bad payment ID) |

### Which code a row gets: two stages, by who decides

**Stage 1, in the processor, before anything is sent.** The first rule that applies wins:

1. `BAD_ROW`: not exactly five columns, or `payment_id` fails its pattern.
2. `BAD_AMOUNT`: `amount` fails its pattern or is zero.
3. `BAD_DATE`: `paid_on` fails its pattern, is not a real date, is before 1900-01-01, or is after the
   run's business date.
4. `BAD_METHOD`: `method` is not one of the three.
5. `ACCOUNT_NOT_FOUND`: `account_id` fails its pattern. It is decided here and never sent, because
   the batch API rejects a malformed account id with a 422 for the whole batch.
6. `DUPLICATE_PAYMENT_ID`: the same `payment_id` as an earlier row of this file that was **sent** to
   the CIS. A repeat of a row that stage 1 quarantined is not a duplicate: it is checked on its own,
   and sent if valid. In-file repeats are removed across the WHOLE file, never per batch chunk. A
   repeat of a row that was sent is `DUPLICATE_PAYMENT_ID` whatever the CIS answers for the first
   copy (even `ACCOUNT_NOT_FOUND`), which is why the text claims no posting: `detail` says which case.

**Stage 2, the CIS's answer for each row sent** (`contracts/cis-internal.openapi.yaml`,
`postPaymentsBatch`):

- `POSTED` is POSTED.
- `ACCOUNT_NOT_FOUND` is quarantined as `ACCOUNT_NOT_FOUND`.
- `DUPLICATE` whose original run is this run is a resend after a lost response, and counts as
  POSTED once.
- Any other `DUPLICATE` is quarantined as `DUPLICATE_PAYMENT_ID`.

The CIS decides which answer wins when a row is both.

A duplicate is quarantined, never dropped, so ops sees it. The ledger is never touched twice.

### `detail` (ops only: ids and dates, never names)

| Case | `detail` |
|---|---|
| Already in the ledger | `Already posted YYYY-MM-DD in <runId>`, the original posting's business date and run. Drop ` in <runId>` when the CIS returns no run. |
| A repeat within this file | `Repeats row N` |
| Every other code | null |

## Run status

- `POSTED`: no quarantined rows.
- `NEEDS_REVIEW`: one or more quarantined rows.
- `REJECTED`: bad header.

## Sample files (`local/sample-files/`, from `generate.mjs`)

Seeded runs (`database.md` "Seed data") are history:
- `PAY-20261201.csv`: REJECTED;
- `PAY-20261202.csv` and `PAY-20261203.csv`: POSTED.

Re-dropping any of them is a duplicate run. The samples therefore use new names and fresh ids
(`BANK-<file date>-<row, 6 digits>`):

- `PAY-20261204.csv`, **the live demo drop**: 1,845 rows. It matches the account-api ops examples
  (`getPaymentRuns`, `getQuarantinedRows`).
  - Row 212, `ACCOUNT_NOT_FOUND`: `0000-9981-02`, absent from the seed.
  - Row 877, `DUPLICATE_PAYMENT_ID`: repeats the seeded `BANK-20261203-000877` exactly.
  - Row 1503, `BAD_AMOUNT`: `12O.50`, with a letter O.
  - The other 1,842 rows post, for 171306.18.
  - Row 117 pays the demo account `0000-1234-56` its balance (128.47). This is its only row, so the
    drop takes Jordan's balance to 0.00.
- `PAY-20261206.csv`: clean, 60 rows. It never pays the demo account, so it can be dropped in any
  order.
- `PAY-20261207.csv`: bad header (`account_number` for `account_id`), 12 otherwise good rows.

`services/db-schema-tests` `SampleFilesTest` checks the committed files against the seeded database
and the API examples. Regenerate with `node local/sample-files/generate.mjs`; the output is
byte-identical on every run.

A file name can be processed once per database. A rehearsal needs a database reset before the live
drop: that is Platform's runbook, not this contract.
