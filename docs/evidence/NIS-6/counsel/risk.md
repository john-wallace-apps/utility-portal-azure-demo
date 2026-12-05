# NIS-6 counsel: Risk steward (2026-12-05)

Material: NIS-6 (database schema, logins, grants, seed) plan v1 and `docs/contracts/database.md` at 9c4820d, with the Investigator's report.

## Read

The plan aims its rigour at the right places: the PK on `payment_id`, the per-login grants proven by deletion, and passwords from env. The part that cannot be undone is the **ratified contract** that NIS-7, 16 and 19 will build on. Three holes in it are reachable step by step, all in never-exempt class 3 (a payment posted twice, or a row lost without an outcome). The rest of the plan is proportionate.

## Findings (all class 3, so they go to John: fix in this card. Each is small.)

1. **Seeded payment ids vs the sample file: a double posting on stage.** payment-file.md says `PAY-20261202.csv` is "clean, includes the demo account's $96.20". The plan seeds that same payment as already posted, but never says which `payment_id` it has. Steps: the seed gives it any id other than the file row's (say `SEED-0003`), the presenter drops PAY-20261202, and the PK sees a new id, so $96.20 posts a second time. The demo account then shows $32.27 due. **Fix:** the contract's seed section pins every seeded payment id (the demo's three, and `0000-4410-77`'s Dec 3 one), e.g. `BANK-20261202-000117` from events.md. NIS-7 reads them from there, and a seed test asserts them. Knock-on for NIS-7: that file then gives a DUPLICATE and a NEEDS_REVIEW run, not "clean". NIS-7 must drop the row or reword; it must not change the id.
2. **`file_name UNIQUE` plus a crash: rows lost with no outcome.** NIS-19 AC #3 says a crash mid-file, then a rerun, posts every row once. payment-file.md:42 says "a file name already processed is reported as a duplicate run and not processed again". Steps: the run crashes after 900 of 1,845 rows, leaving a `RUNNING` row that holds the file name. The rerun hits the unique key, the processor follows the contract and reports a duplicate run, and 945 rows never get an outcome. The schema is fine. The **words** are the hole. **Fix (one sentence in database.md):** a file whose run is unfinished (`finished_at IS NULL`) is resumed under the same `run_id`. Only a finished run makes a re-drop a duplicate.
3. **The count check lets a broken run through.** `CHECK (finished_at IS NULL OR posted + quarantined = total)` passes when any count is NULL (Investigator: NIS-4 makes them nullable), and it keys on `finished_at`, not on `status`. A run saved as `POSTED` with `finished_at` NULL, or with `rows_total` NULL, breaks NIS-19 AC #4 unseen. **Fix (~4 lines):** `(status = 'RUNNING') = (finished_at IS NULL)`. Counts are NOT NULL and add up unless `status = 'REJECTED'`. Prove it by deletion: a POSTED run with a NULL total must fail. In the same spirit and nearly free: an FK from `cis.payment.account_id` to `customer_account(id)`, so the ledger cannot hold a payment for an account that does not exist. The processor's ACCOUNT_NOT_FOUND check stays the first guard.

## Smaller notes (no new mechanism)

- **Grant tests:** tests 2–4 never check `cis_svc` against `account`, or `payment_svc` against `account`. One parameterised test over 3 logins × 3 schemas (expected allow or deny) covers every pair, and costs less than the three listed tests.
- **Class 4 wording:** the implementer note says "names and emails". Addresses and a phone number also sit in `service_request.payload`, `work_item.payload` and the outbox payloads. Say "no payload or raw column is ever logged". Whether addresses belong in events is a question for the events contract card, not this one.
- **Init script:** pass passwords with `psql -v` and `:'pw'`. No `set -x`, and no echo of a password. The test uses throwaway literals.
- **Azure roles:** no card creates them (Investigator #20). This is not never-exempt. The likely failure is that under deadline every service connects as the admin login, and ADR-005's isolation silently vanishes. Card it in the Platform lane at medium.
- **Ceremony to drop:** "revoke CREATE on public" does nothing on PG16 (Investigator #12). `cis_svc` reading `flyway_schema_history` is harmless (no customer data). Default privileges that cover only tables `payment_svc` creates fail closed. Add no guard for any of these.

## Smallest right version, slope, recommendation

The plan as written, plus findings 1–3: about 3 contract sentences, ~6 SQL lines and 3 tests (~40 lines). Still band L. **Slope: clean.** It creates the one holder and adds nothing a senior developer would cut. **Recommend:** proceed with 1–3 folded in before ratification. Each is cheap now and becomes a gated contract card once other lanes build on the contract.

**What would change my mind:** on finding 1, if NIS-7 commits to leaving the $96.20 out of PAY-20261202. On finding 2, if NIS-19's design never leaves a RUNNING row behind (say, one transaction per file). Neither is written down today.
