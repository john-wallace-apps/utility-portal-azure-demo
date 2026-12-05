# NIS-7 counsel: Investigator

Material checked: the NIS-7 plan at 98ea3da and the `docs/contracts/payment-file.md` draft at 98ea3da. Checked against origin/main 847b40c (fetched 2026-12-05) and the board. "seed" means the `R__seed.sql` files. Since 98ea3da the only change that bears on this is 04649b9 (the UI restatement on NIS-7).

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | PAY-20261201/1202/1203 are seeded runs. 1201 is REJECTED/BAD_HEADER, so re-dropping the draft's bad-header sample would never reach the header check | CONFIRMED | payment-processor `R__seed.sql` inserts all three. V1 has `file_name text NOT NULL UNIQUE`. database.md:102 says a re-drop is a duplicate run |
| 2 | The new names PAY-20261204/05/06 are not seeded | CONFIRMED, with a caveat | Not in the seed. But `PAY-20261205.csv` is the fileName of account-api.openapi.yaml:575, the "running" example (runId …1205) |
| 3 | The API says only `rowNumber minimum: 1`, and nothing defines it | CONFIRMED | account-api:1193. DB `row_number > 0`. Neither the draft nor database.md defines it. UI agreed to "line − 1" (04649b9) |
| 4 | Rows 212/877/1503 and their values match the API example | CONFIRMED | account-api:604–606: 0000-9981-02 '54.10'; 0000-4410-77 '120.00'; 0000-2307-15 `12O.50` |
| 5 | 1,842 posted for 171306.18 | CONFIRMED | account-api:569 |
| 6 | "The ops screen built from the spec's mock and the live run show the same numbers" | CONFIRMED for the 1204 row, WRONG for the history rows | The API example and the seed disagree. postedAmount for 1203: 149872.40 (API) vs 149870.30 (seed). For 1202: 183940.55 vs 183412.55. finishedAt also differs: 07:05:37Z vs 02:05:39-05, and 07:06:41Z vs 02:06:44-05. The 1204 example runId `…1204` is a pinned uuid, but a live run gets its own |
| 7 | Six row codes are fixed by the DB CHECK and the API enum. BAD_HEADER is file-level | CONFIRMED | V1 `quarantined_row.reason_code` CHECK. account-api:1196. `PaymentRun.statusReason` enum [BAD_HEADER, null] |
| 8 | `QuarantinedRow` has no text or date field. The date is only in `detail` | CONFIRMED | account-api:1191 lists the required fields `rowNumber, accountId, amountRaw, reasonCode, detail`. `reason_text NOT NULL` is in the DB, but no API field serves it |
| 9 | Amount: at most 10 integer digits | CONFIRMED | `cis.payment.amount numeric(12,2) CHECK (amount > 0)`. Note: the API `Money` pattern `^-?\d+\.\d{2}$` needs exactly 2 places, while the file allows "max 2" |
| 10 | Demo balance 128.47; one 128.47 row takes it to 0.00 | CONFIRMED | Statements 58.12+64.85+96.20+128.47 = 347.64. Payments 219.17 (mock-cis seed; database.md:83). SeedTest `theDemoOwesTheDesignsAmount` |
| 11 | A posted row puts the payment in the feed and sends the payment email | CONFIRMED | topics.json:9: the `payments` consumers are account-service and notification-worker. NIS-18 description: "Consume confirmed, rejected and posted events … enqueue an email command" |
| 12 | 50 seeded accounts | CONFIRMED | 3 named + `generate_series(4,50)` → `0000-5004-04`…`0000-5050-50`. SeedTest asserts 50 |
| 13 | The duplicate row repeats a seeded posting | CONFIRMED | `BANK-20261203-000877`, 0000-4410-77, 120.00, run …1203 (mock-cis seed:75) |
| 14 | In-file duplicates: "the first occurrence is processed; each later one is DUPLICATE_PAYMENT_ID" | STALE | NIS-19 note (Services, from NIS-4 review round 2, class 3) says in-file dedupe compares only against the first occurrence actually SENT. If that one was quarantined, a later valid repeat is sent, and an in-file repeat's `detail` never says "already posted". cis-internal:156–160 has the whole-file rule. The plan does not carry the "sent" qualifier |
| 15 | NIS-6 promised the README Database row "(RATIFIED, NIS-6)" here | CONFIRMED | NIS-6 card line 349 (round 3 F1). README row 10 has no marker today |
| 16 | The seed header lists the pinned values. NIS-6 says the generator must READ them, "no second definition" | CONFIRMED | mock-cis seed:5–16. NIS-7 note 2. NIS-6 Debt line 141. The plan's option (d) departs from this and says so |
| 17 | UI restated the texts and the row rule (AC #3) | CONFIRMED (after 98ea3da) | 04649b9: all six texts agreed. Asks that DUPLICATE rows carry the earlier posting date in `detail`. The design's texts were "Duplicate payment ID (already posted Dec 3)" and "Amount isn't a number" |
| 18 | The design's ops screen | UNCHECKABLE | Private artifact (handoff:18). Quoted only via NIS-6 investigator and 04649b9. John can check |
| 19 | PRD headroom of 200,000 rows | CONFIRMED | prd.md:89. handoff:103 |
| 20 | Forest not adopted | CONFIRMED | dev-practices.json `notes`: "forest and review-card are not adopted yet" |

## What the material leaves out (facts)

- **Good rows "cycle the 50 seeded accounts".** That set includes 0000-1234-56, 0000-4410-77 and 0000-2307-15. 1,842 rows over 50 accounts is about 37 per account. The plan does not say whether the demo account is excluded, apart from its proposed one 128.47 row. Under the running-ledger rule (John, 2026-12-05), any extra demo row takes the balance below 0.00.
- **Effect of one drop on other components.** Each posted row is one `payment.posted.v1` event (payment.posted.v1.schema.json:5). NIS-18 turns each into a contact lookup plus an email command on the real Service Bus `email-outbound` queue (NIS-33: the dev namespace, Basic tier). One demo drop is therefore about 1,842 emails: Mailpit locally, log-only in Azure.
- **The demo runs once per database.** `file_name` is unique and the seed is `ON CONFLICT DO NOTHING`. After one drop of PAY-20261204, a second drop is a duplicate run until the database is reset. The plan does not say how a rehearsal is reset.
- **`detail` for a duplicate.** UI wants the date in it (04649b9). NIS-19's note (1) says an in-file repeat's `detail` never says "already posted". The API example shows `'Already posted 2026-12-03 in <run uuid>'`, the DB comment shows "already posted Dec 3", and NIS-7 note 4 shows "already posted on Dec 3". No document fixes the format.
- **`paid_on` "not in the future".** No clock or time zone is named. database.md fixes America/New_York only for `postedOn`.
- **Holders of the reason texts.** The portal's map (NIS-13 AC #2) and `quarantined_row.reason_text NOT NULL`, which NIS-19 writes but no API serves. Both copy the contract table.
- **`generate.mjs --check` is run by nothing.** CI (`.github/workflows/ci.yml`) runs `tools/dev/mvn verify` and the portal's npm steps. No step runs the generator, and `.github/` is Platform's path (lanes.md:13). `SampleFilesTest` would run under `mvn verify`.
- **Lane paths.** lanes.md:12 gives Data `services/payment-processor/`, migrations, `local/sample-files/` and seed data. `services/db-schema-tests/` is listed in no lane. It was created by a Data card (NIS-6, 83c7362). `docs/contracts/` is in no lane's paths. README:11 names Data as holder of the payment-file contract.
- **Open cards on the same files.** NIS-16 (In Progress) cites payment-file.md's in-file repeat rule (card lines 95, 111, 191). NIS-19 and NIS-13 (queued) build on this contract. No other open card edits `docs/contracts/README.md` or `local/sample-files/`. The forest tool is not adopted, so no tool measure exists.
- **Inherited rules the contract obeys, with their reasons.** Class 3: the `cis.payment` PK, `rows_posted + rows_quarantined = rows_total`, a duplicate quarantined and never dropped. Reason: no payment posted twice or lost. Class 4: `detail` holds ids and dates only, and `raw` is never logged (database.md "Customer data"). Reason: no customer data in logs or across accounts. "Fake brand, sample data": the files carry ids and amounts only.
