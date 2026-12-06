# NIS-37 counsel: Risk steward (plan v1, 99ef969)

Read 2026-12-06 against the worktree at 99ef969, the Investigator's report, and the code paths each check touches.

## Read

I found no mechanism in the never-exempt class. The plan's riskiest item, the `amount_posted` widening, is itself the fix for a class-3 gap. I walked each failure that could happen:

- **amount_posted overflow (item 3).** Today, 101 or more maximum-size rows post at the CIS, and then the final UPDATE (PaymentRunService:204-208) overflows numeric(14,2). The run stays RUNNING. After the widening, a re-run sends every row again, each comes back DUPLICATE with the same run id, each is counted POSTED once (:161-166), and the run finishes. Nothing posts twice and no row is lost. Widening the precision at the same scale needs no table rewrite in Postgres. Keep the item.
- **Dropping reason_text (item 4): drop is safe. Making it nullable instead buys nothing for risk.** The only failure: a processor image still writing reason_text runs against a V2 schema. Its quarantine INSERT fails, the transaction rolls back, and the run stays RUNNING. Re-running it on the new image recovers it through the same DUPLICATE path. One image carries both the migration and the code, Flyway runs before the watcher starts, and no Azure database is at V1 (NIS-34 is not Done). So the overlap can only happen briefly during an Azure revision swap, and it recovers. Nothing else reads the column: no main code, no seed, and PR #32 selects named columns. cis_svc's table-level grant survives the drop.
- **started_at / status_reason (items 1-2).** The only INSERT sets started_at. The only status_reason write is BAD_HEADER together with REJECTED (:98). The payment_ops seed conforms: its one REJECTED row has BAD_HEADER, and every row has started_at. No running write starts failing.
- **reject_reason_code (item 5).** The consumer writes `reasonCode().name()` from the typed contracts-java enum (EventConsumers:81-82), so every value it writes today passes. The risk is drift later. If someone adds a code to RejectReasonCode without a V3, every rejection carrying it fails the CHECK and its transaction. The message is then redelivered on the results partition and blocks every confirmation and rejection behind it. That is not never-exempt, but it is a silent stall in the demo's main flow.
- **work_item (item 8).** The CIS seed's CONFIRMED SR-10311 has CIS-771093 and decided_by AUTO, so it passes. PR #32's confirm and reject write rows that pass.
- **correlation_id md5 rewrite (item 7).** The value is only stored and served (ServiceRequestStore:62,135). Rewriting it breaks no join and no idempotency key, and costs a trace link to a seed row. Harmless.
- **Seed (item 9) and class 4.** The phone is a 555 sample number, and the payload is "never logged" (V1 comments). Editing R__ re-runs the whole file, but every other insert has a unique conflict target: activity_one_per_object, cis.payment's key, and customer_account's key. So a re-run duplicates no feed row and no payment. DO UPDATE touches only SR-10311's payload and correlation_id.
- **Secrets:** none touched.

## What cannot be undone, and where the rigour goes

The only irreversible part is the forward-only V2 on a database that already holds data. Today that means John's local compose volumes, which can be wiped (`down -v` plus SEED). No Azure database is at V1. So:
- **Rigour:** the payment_ops checks (a flagged path). Prove each guard by deleting it, and fix the existing tests the Investigator lists: the RUN template without started_at, the reason_text insert, the 'c-%s' and 'corr-test' correlation ids, and the decided_by tests that item 8 would mask. A masked test is a guard proof that silently stops proving anything.
- **Speed:** item 13 (the upgrade-path test) protects against a harm a volume wipe undoes. I'd swap it for one recorded manual run: the new images against John's existing local volume, showing Flyway applying V2 in the log and SR-10311 served with a 32-hex correlationId. Keep the md5 rewrite (one line), because it is what keeps that volume booting.

## Smallest right version

Plan v1, minus item 13, plus one drift test. Roughly 60 SQL lines, about 20 Java lines and about 120 test lines.

## Recommendations (ranked)

1. **Drop reason_text** (answering the plan's question). It is safe, as walked above. The nullable column keeps the copy and adds no safety.
2. **Add one drift test in place of the hard-coded CHECK lists:** db-schema-tests reads each enum CHECK's allowed set from `pg_constraint` and compares it with `RejectReasonCode.values()` (both tables) and the openapi statusReason enum. It replaces nothing, but costs about 15 lines and closes the stall described above. Test 13's lines pay for it.
3. **Replace item 13 with the recorded manual upgrade run** above. Bring the test back if NIS-34 lands a V1 Azure database before this merges.

## Slope

Flat to falling. It removes a copy of the reason texts (the portal's display.ts copy, the Investigator's fourth, stays, and rightly: it is the display). It adds two enum guard copies, which the drift test keeps honest.

## What would change my mind

- If an Azure Postgres already holds V1 with data (a read-only check by the Deploy lane), restore test 13 and switch the reason_text drop to nullable-then-drop. Revision overlap becomes real then.
- If the payments watcher has no retry on an unexpected exception, so a RUNNING run needs a manual re-drop, item 4's overlap needs a line in the runbook. It still would not be a finding.
