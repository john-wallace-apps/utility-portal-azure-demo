# Payment file contract

**Status:** DRAFT. Ratified by NIS card "Payment file format" (Data lane holds it; UI lane restates
it for the ops screen's reason texts).

A nightly CSV from the bank, one file per business day, named `PAY-YYYYMMDD.csv`, UTF-8, comma
separated, `\n` or `\r\n` line endings, first line a header.

## Header (exact, in this order)

```
payment_id,account_id,amount,paid_on,method
```

A file whose header differs in any way is **rejected whole**: run status `REJECTED`, nothing posted,
reason `BAD_HEADER`.

## Columns

| Column | Format | Example |
|---|---|---|
| `payment_id` | bank's unique id, `[A-Z0-9-]{6,40}` | `BANK-20261202-000117` |
| `account_id` | `\d{4}-\d{4}-\d{2}` | `0000-1234-56` |
| `amount` | positive decimal, max 2 places, no currency sign or thousands separator | `96.20` |
| `paid_on` | `YYYY-MM-DD`, not in the future | `2026-12-01` |
| `method` | `BANK_BILL_PAY` \| `ACH` \| `LOCKBOX` | `BANK_BILL_PAY` |

## Row outcomes and reason codes

Every row ends in exactly one outcome; a run's counts must add up to its row count.

| Outcome | Reason code | Customer-safe text (ops screen) |
|---|---|---|
| POSTED | — | — |
| QUARANTINED | `DUPLICATE_PAYMENT_ID` | Duplicate payment ID (already posted on {date}) |
| QUARANTINED | `ACCOUNT_NOT_FOUND` | Account not found in billing system |
| QUARANTINED | `BAD_AMOUNT` | Amount isn't a number |
| QUARANTINED | `BAD_DATE` | Payment date is missing, malformed or in the future |
| QUARANTINED | `BAD_METHOD` | Unknown payment method |
| QUARANTINED | `BAD_ROW` | Row has the wrong number of columns |

A duplicate (already in the ledger, or repeated within the same file) is quarantined, not dropped, so ops sees it; the ledger is never touched twice. A file name already
processed is reported as a duplicate run and not processed again.

## Run status

`POSTED` (no quarantined rows), `NEEDS_REVIEW` (one or more quarantined), `REJECTED` (bad header).

## Sample files (Data lane provides under `local/sample-files/`)

- `PAY-20261202.csv`: clean, includes the demo account's $96.20.
- `PAY-20261204.csv`: 1,845 rows with exactly 3 bad rows (one per `ACCOUNT_NOT_FOUND`,
  `DUPLICATE_PAYMENT_ID`, `BAD_AMOUNT`), matching the ops screen in the design.
- `PAY-20261201.csv`: bad header.
