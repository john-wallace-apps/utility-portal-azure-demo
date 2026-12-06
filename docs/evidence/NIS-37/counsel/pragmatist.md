# NIS-37 counsel: Pragmatist (plan v1, 99ef969)

Written 2026-12-06 10:15 ET. Sunday: the target is end to end locally tonight. Uses the Investigator's report (same folder).

## My read

The card started as six lines of SQL plus a seed fix. Plan v1 has 13 items across three services, and that includes a change to payment-processor main code. Only part of it is on the demo path. The SR-10311 seed breaks the account API on the one seeded request the Status page shows (Investigator #11). That part is demo-critical. Per the Investigator, the CIS seed has the same gap, and the plan leaves it out. Everything else is a value no code writes today (checked by the Investigator, #2, #3, #9, #10, #12). Those are cheap guards. Two items are polish or extra work: item 4 (drop reason_text) and item 12 (GrantsTest F3). Item 13 (upgrade test) is the most expensive item for the least demo value. The card is labelled `later-ok` and priority low. Data's queue holds only NIS-43 (payment file contract wording) after it, so the lane has time today. But each extra item adds review rounds on a contract card.

## Smallest version that is right (rough size)

Keep:
- **Items 1, 2, 5, 6, 7 and 8**: the CHECKs, about 35 SQL lines. Each matches what today's code writes.
- **Item 3**: amount_posted widened to numeric(18,2). This is never-exempt class 3 (a payment row lost without an outcome), so it is not trimmed. 1 line.
- **Item 9 plus the CIS seed**: the CIS seed gets `meterAccess`, and its extra keys go only if NewStartRequest refuses extra properties. About 6 seed lines across two seeds.
- **The md5 rewrite and DO UPDATE**: each about 1 line. Together they keep every lane's local stack booting on an old volume without a reset. Also update database.md:55-56 (the "DO NOTHING, never blocks a later V2" sentence), which the plan's doc list misses.
- **Tests 10 and 11**: plus the existing tests the new checks break, none of which the plan names (Investigator: BillingReadsTest:112, ConstraintsTest:21-24/112/119/145). Also re-point the decided_by tests (:126-138) so their deletion proof still bites once item 8's order-number CHECK exists.

Rough size: about 45 SQL, 0 Java main, tests 150 to 200. **Name the broken tests in the plan now.** They are where the test count will grow.

Defer (each to the card's notes or a Later card):
- **Item 4, drop quarantined_row.reason_text.** If we do nothing: one unused copy of fixed texts stays, and PaymentReasonContractTest keeps it in step with payment-file.md, so it cannot drift silently. Dropping the column touches payment-processor main code (PaymentRunService:230), PaymentReason and its contract test. It is also the only Java the plan adds, on a flagged path, for no demo effect. A 4th copy is in the portal anyway (Investigator #6), so "the copy problem" needs its own small card if anyone wants it. Not "make it nullable" either: that is a change with no effect.
- **Item 12, GrantsTest F3.** If we do nothing: a future column-level grant into payment_ops goes unseen. No column grants exist today (Investigator), and no open card adds one. Keep it only if it is truly a 3-line query edit. Otherwise defer it.
- **Item 13, the upgrade-path test.** If we do nothing: the md5 rewrite and DO UPDATE are proven by hand, not by CI. Instead, prove them once: boot account-service on an existing V1 local volume and record the Flyway log plus the SR-10311 row (evidence folder). No Azure database holds V1: NIS-34 (Azure Postgres roles and schemas) is not Done (Investigator #17), so Azure gets V1 and V2 fresh. The audience for this test is the four lanes' local volumes, all disposable seed data. This is a rare case, not a risky path in the never-exempt sense.

## Slope

Item 4 and item 12 are "while I was here". Each is a fair finding from earlier reviews. Together they turn an SQL-and-seed card into one that edits processor code and catalog tests. The CHECK copies of RejectReasonCode are fine. database.md names the API enum as their source, which is the guard half of the contract, not a copy with no home.

## Size band and trigger

M holds without item 4. With it, Java grows from 0 to about 40 lines (main plus test rewrites). Keep the re-plan trigger at about 400 code lines, and add one more: **NIS-17 (Mock CIS work queue, PR #32) merges mid-build.** Rerun mock-cis then, and do not chase its tests in a loop. Stop at review round 2 for anything not FIX NOW.

## Recommendation (ranked)

1. Defer item 4 and item 13 (replace 13 with one recorded manual upgrade run). This cuts the processor Java change and about 60 test lines.
2. Add the CIS seed's meterAccess, the database.md:55-56 sentence, and the named broken tests to the plan.
3. Build the seed fix and the correlation CHECK first, so a stop at 6 PM still leaves the demo path fixed.

## What would change my mind

- A Deploy note that an Azure database will reach V1 before this card merges. Then keep item 13: the upgrade path becomes a real environment.
- The Architect showing the reason_text copy actually misleads ops. Then do item 4, as a drop rather than nullable.
