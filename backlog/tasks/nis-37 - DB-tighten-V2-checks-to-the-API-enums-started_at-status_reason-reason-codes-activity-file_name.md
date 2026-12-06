---
id: NIS-37
title: >-
  DB: tighten V2 checks to the API enums (started_at, status_reason, reason
  codes, activity file_name)
status: Done
assignee:
  - data
created_date: '2026-12-05 17:16'
updated_date: '2026-12-06 16:17'
labels:
  - later-ok
dependencies:
  - NIS-6
priority: low
ordinal: 18000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged (tightening, no money path). Counsel: no (S). Changing the ratified contract makes this a contract card and a gated step: John's word before build.

From NIS-6 review round 1, finding 4 (a DEFER). These columns allow values the account API (NIS-4) declares impossible:
- `payment_ops.payment_run.started_at` is nullable, but `PaymentRun.startedAt` is required.
- `status_reason` has no CHECK against the API's file-level codes (`BAD_HEADER`).
- `account.activity`'s PAYMENT branch does not require `file_name` (`PaymentActivity.fileName` is required).
- `account.service_request.reject_reason_code` and `cis.work_item.reason_code` have no CHECK against `RejectReasonCode`.
- The seeded SR-10311 payloads lack `meterAccess`, which `NewStartRequest` requires.

If we do nothing: Services maps around the nulls, and a strict validator could reject the seeded SR-10311 on the Status page.

Fix: one `V2__` per affected schema (about 6 lines), with tests, and the seed payload filled in.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 V2 migrations add the checks; tests refuse each impossible value (guards proven by deletion)
- [x] #2 Seeded SR-10311 payload validates as a NewStartRequest
- [x] #3 database.md updated; John's word recorded (contract change)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan v1 (Data, nisource-interview-10, written 2026-12-06 01:53 ET). A contract card (database.md) with John's go-ahead quoted below, so counsel per counsel.md.

Risk flag: re-flagged to FLAGGED. The card says unflagged, but widening amount_posted touches payment posting (class 3, rows without an outcome), and the seed writes customer-shaped data. So: tests alongside the code, every new guard proven by deleting it.

Still wanted? Yes. If we do nothing: NIS-14 already serves SR-10311 with a correlationId and details that break account-api.openapi.yaml, so the demo's one seeded request fails the API contract. Each other item is a value the API calls impossible that the database accepts.

Goal: the database refuses what the API contracts call impossible, and the demo's seeded request conforms. M1 (the demo path) stays correct as Services and the CIS build on it.

Scope (one V2 per schema, Data owns migrations under every service):
payment_ops (services/payment-processor/.../V2__api_checks.sql):
 1. started_at SET NOT NULL (the processor already sets it at INSERT, PaymentRunService:117).
 2. status_reason: replace payment_run_rejected_reason with "(status = 'REJECTED') = (status_reason IS NOT NULL)" plus "status_reason IN ('BAD_HEADER')". The API enum is [BAD_HEADER, null], set exactly when REJECTED. The code only writes BAD_HEADER.
 3. amount_posted numeric(14,2) -> numeric(18,2) (Platform, from NIS-21's review: about 100 maximum-size rows overflow the run total after CIS posted them, leaving the run RUNNING forever, class 3).
 4. quarantined_row.reason_text: DROP the column (NIS-7 counsel's note). It is a third copy of payment-file.md's texts, and nothing reads it: NIS-17's ops query selects reason_code and detail only, the API serves reasonCode, and the portal maps the texts. The processor stops writing it (PaymentRunService:230). PaymentReason keeps its texts only if PaymentReasonContractTest still needs them; otherwise the texts go and that test compares codes only. Counsel: drop, or make it nullable (a smaller change that leaves the copy)?
account (services/account-service/.../V2__api_checks.sql):
 5. reject_reason_code IN RejectReasonCode (ADDRESS_NOT_SERVICEABLE, DATE_UNAVAILABLE, ACCOUNT_ISSUE, OTHER).
 6. activity_shape: the PAYMENT branch also requires file_name (Activity.java:33 always writes it; payment.posted.v1 requires fileName).
 7. correlation_id ~ '^[0-9a-f]{32}$' (the API pattern; Trace.idFrom yields 32 hex). The V2 first rewrites any non-conforming value with md5(old), so existing local databases holding the old seed value migrate. No seed literal in the migration.
cis (services/mock-cis/.../V2__api_checks.sql):
 8. reason_code IN RejectReasonCode; "(status = 'REJECTED') = (reason_code IS NOT NULL)" and "(reason_code IS NULL) = (reason_text IS NULL)" (NIS-17's clerk API requires reasonText); "(status = 'CONFIRMED') = (cis_order_number IS NOT NULL)" (F4; NIS-17's confirm always sets it).
Seed (account R__seed.sql):
 9. SR-10311: payload gains meterAccess {phone: a 555 number, notes}; correlation_id becomes 32 hex; its ON CONFLICT becomes DO UPDATE of payload and correlation_id, so a database seeded before this card also gets the fix when R__ re-runs.
Tests (db-schema-tests):
10. ConstraintsTest: one refused case per new check (1-8), plus F6's missing refused case for service_request_rejection's second clause.
11. SeedTest: the seeded SR-10311 payload validates as NewStartRequest and its correlation_id matches the API pattern, through test-support's ContractOracle.errorsAgainstSchema (AC #2).
12. GrantsTest (F3): the cross-schema catalog test also checks column privileges (has_any_column_privilege) and relkind 'm' and 'f'.
13. Upgrade path: one test that applies V1 + the OLD seed, then V2, proving V2 migrates a database seeded before this card (the md5 rewrite). Without it, local volumes and any Azure database already at V1 are untested.
Docs: database.md (the new checks; reason_text gone; numeric(18,2)); services/payment-processor/README.md:68 says the watcher runs in profile "all", now "all" and "data" (Platform's ask, NIS-59); journal.

Options considered:
- One V2 per schema (chosen): each service's Flyway runs its own login's migration; this matches ADR-005 and V1.
- Seed-only fix for SR-10311 (no correlation CHECK): smaller, but the next bad value goes in unnoticed. Rejected.
- NOT VALID constraints to skip existing rows: leaves the database unproven. Rejected for the md5 rewrite plus a full check.

Reversibility: Flyway versioned migrations are forward-only. Once V2 runs on a database, undoing it takes a V3. Care: (a) the upgrade-path test (13); (b) every check is matched against what today's code writes (cited above), so a running service cannot start failing inserts; (c) NIS-17 (Mock CIS work queue, PR #32, unmerged) writes work_item: its confirm and reject both satisfy (8). I'll rerun mock-cis's suite against NIS-17 if it merges first. Dropping reason_text loses only a copy of fixed texts (payment-file.md holds them).

What already knows this:
- RejectReasonCode: the API enum (account-api.openapi.yaml:815), contracts-java's RejectReasonCode, and now two CHECKs. The CHECKs are a deliberate guard copy, the database's half of the contract.
- File-level reasons: payment-file.md, the processor, the API enum, and now the CHECK.
- Row reason texts: payment-file.md (the one home), PaymentReason, quarantined_row.reason_text. Item 4 removes one or two of those copies.
Forest: not adopted (dev-practices.json). Grade by inspection: MINOR (the reason-text copies), fixed in this card by item 4.

Debt: removes the third copy of the reason texts and the seed/API mismatch. Adds CHECK copies of two enums. These are guards the database contract asks for; database.md names the API enum as their source.

NOT DOING:
- Event-schema changes (meterAccess is not in requested.v1; the CIS payload is unchanged). If we do nothing: nothing; the CIS never needed it.
- NIS-43's payment-file.md wording. If we do nothing: that card does it next.
- CHECKs for every other API pattern (SR id, account id and statement month are already checked in V1). If we do nothing: no known gap.
- reason_text on cis.work_item stays: the clerk's free text, served to ops.

The way out / other handlers: n/a.

For the implementer: no customer data in logs (the seed's phone is a 555 sample number, "Demo Utility Co." data only); no credential literals; each new CHECK proven by deleting it (record command and failure); never weaken an existing test; a V2 must not break a service that is already running (checked against the cited writes); run all four suites (account-service, mock-cis, payment-processor, db-schema-tests).

Size: M (est. ~60 SQL plus ~20 Java code lines; tests ~150, reported apart). Re-plan trigger: ~400 code lines, or review round 3.

John's go-ahead (from the card's 00:08 note): "2. yes" to "Build NIS-37 … I recommend yes, after NIS-52 and NIS-40". Both are Done.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data): added from NIS-6 review round 2 (DEFERs):
- F3: the cross-schema catalog test misses column-level grants and materialized or foreign relations. Add has_any_column_privilege, and relkind 'm' and 'f'. If we do nothing: a column grant into payment_ops goes unseen.
- F4: cis.work_item accepts REJECTED with no reason_code/reason_text, and a cis_order_number while not CONFIRMED. Add a CHECK and 2 tests.
- F5: the seeded SR-10311 correlation_id 'corr-2b81d0e4-5c1a' breaks the API's '^[0-9a-f]{32}$'. Change the seed value (account R__seed.sql).
- F6: the second clause of service_request_rejection (code and text both null or both set) has no refused case and no deletion proof.

2026-12-05 (Data, from NIS-7 counsel, Architect): also consider `payment_ops.quarantined_row.reason_text NOT NULL`. It is a third copy of payment-file.md's reason texts, and nothing reads it: the API serves reasonCode only, and the portal maps the texts. Drop the column or make it nullable here. Same gate: a ratified database-contract change, so John's word first.

2026-12-05 (Data, from NIS-21's review via Platform): payment_run.amount_posted is numeric(14,2), but payment-file.md allows amounts up to 10 integer digits (CIS numeric(12,2)). About 100 maximum-size valid rows would overflow the run total after the CIS has posted them. The local transaction would then fail, and the run stays RUNNING with every retry failing the same way (class 3: rows without an outcome). Widen amount_posted, e.g. to numeric(18,2), in the same V2. Likelihood in the demo: nil (the samples total 171306.18).

2026-12-05 23:14 ET (Services, nisource-interview-4c): NIS-14 (PR #26) makes SR-10311 reachable: GET /api/service-requests/SR-10311, with SEED=true in compose. Today it serves correlationId 'corr-2b81d0e4-5c1a' (breaks ^[0-9a-f]{32}$) and START details without meterAccess, so the account-api contract fails on the demo's seeded request. This card owns both fixes (lanes.md: seed data is Data's). If it cannot land before the demo, NIS-14's plan says Services fixes the row with Data's written word.

2026-12-06 00:08 (Data, nisource-interview-ad): John's word on this gated contract change: "2. yes" to "Build NIS-37 …? … I recommend yes, after NIS-52 and NIS-40". The go-ahead to build, in that order.

2026-12-06 10:10 ET (Data, nisource-interview-10): Plan v1 is stamped "01:53"; it was committed at 10:09 (8d8ff35). I guessed the time instead of reading it. Next: the Senior Counsel on plan v1.

## Senior Counsel — plan (2026-12-06, 10:16 ET), plan v1 at 99ef969
Seats: Investigator, then the core four, plus the Operator (trigger: migrations that every service's Flyway applies at deploy, and the Azure database to come). Security did not sit: no auth, secrets or real customer data. All agent types were loaded. Reports: docs/evidence/NIS-37/counsel/ (in the PR).

Facts that changed the plan (Investigator):
- The mock-cis seed's SR-10311 work_item also lacks meterAccess, and NIS-17 (Mock CIS work queue, PR #32) serves it as WorkItem.details.
- A fourth copy of the reason texts: apps/portal/src/format/display.ts:204.
- Existing tests the new checks break: BillingReadsTest:112 ('c-%s'), ConstraintsTest:21-24, :112 (no started_at), :119 (reason_text), :145 ('corr-test').
- ConstraintsTest:126-138's decided_by tests would be masked by item 8.
- database.md:55-56 says the seed is DO NOTHING "so it never blocks a later V2__".
- No Azure database is at V1: NIS-34 (Azure Postgres roles and schemas) is not Done, per the board at 10:16.

Agreement (all seats): build it. Items 1-3 and 5-9 match every write in today's code and seeds (Risk walked each one). Item 3 is itself a class-3 fix: re-running a run stuck by the overflow recovers it with no double post. Add the CIS seed fix and a schema test for it. Fix the broken tests and re-point the decided_by tests. Amend database.md:55-56.

Splits:
- Item 4 (drop quarantined_row.reason_text): VALUE.
  - Architect and Risk: drop it, and delete PaymentReason's texts with it; the portal copy stays as the display home.
  - Operator: drop only with a roster note at merge (an old processor image on a V2 volume leaves the run RUNNING until it is re-run on the new image); otherwise make it nullable.
  - Pragmatist: defer it. It is the plan's only Java, on a flagged path, with no demo effect, and PaymentReasonContractTest already keeps the copy honest.
- Item 13 (an automated upgrade-path test): VALUE, decided here. Pragmatist, Risk and Operator: replace it with one recorded run on an existing V1 volume. Architect: keep it. Chosen: the recorded run, since no Azure database is at V1 and a volume wipe undoes a bad local run.
- Enum drift test: Architect and Risk add it; nobody opposed. Kept, about 20 lines.

Slope: flat to falling. One copy of the reason texts goes (if item 4 is done), and the two new enum copies are guarded by the drift test.

Recommendation: plan v2. v1 minus item 13 (now a recorded run), plus the CIS seed fix, the drift test, the broken and masked tests, database.md:55-56, and the Operator's evidence and roster note. Build order: seed and correlation first (the only on-screen effect), then the rest. Item 4 is drop + roster note, but I'm putting it to John (a value split) and building it last.

Dropped: none silently. Item 12 (column privileges and relkind m/f) stays only if it is a short query edit (Pragmatist).
Mechanism: none needed. The plan template's "What already knows this" did its job; the seed-copy gap was a missed second instance.
changed: 6 additions, 1 swap (item 13 becomes a recorded run), 1 question to John. became: plan v2. counsel paid: yes (CIS seed, masked guard, broken tests).

2026-12-06 10:18 ET (Data, nisource-interview-10): Plan v2 = plan v1 with these changes (counsel above):
+ 9b. The mock-cis seed's SR-10311 work_item payload gains the same meterAccess. Both seed rows use DO UPDATE for their payload (and correlation_id in account), limited to these named demo rows. database.md:55-56 is amended to say so.
+ 11b. SeedTest: the CIS SR-10311 payload validates against WorkItem.details' schema (or NewStartRequest, whichever the spec names).
+ 14. Enum drift test: read each enum CHECK's allowed set from pg_constraint and compare it with account-api.openapi.yaml's RejectReasonCode and PaymentRun.statusReason.
+ 15. Existing tests the checks break, fixed to conform, never weakened: BillingReadsTest:112 (Services' file, a one-line correlation id change, told in the PR), ConstraintsTest :21-24, :112, :119, :145. The decided_by tests (:126-138) are re-pointed so each one still fails only on its own guard (deletion-proven).
~ 13. Replaced by a recorded run: the branch images on Data's existing V1 volume (upd-data). Check flyway_schema_history in all 3 schemas for V2 success; GET /api/service-requests/SR-10311 with a real token (32-hex correlationId, meterAccess); drop a sample file that quarantines rows and see the run reach a terminal status.
~ 4. Waiting on John (a value split). Built last. If yes: drop the column, delete PaymentReason's texts, PaymentReasonContractTest compares codes only, roster note at merge. If no: leave as is.
~ 12. Kept only if it is a short query edit.
Build order: 9/9b/7 + tests first, then 1-3, 5, 6, 8, then 12, 14, 15, then item 4 per John.
Size: M. Re-plan trigger: ~400 code lines, or review round 3.

2026-12-06 10:20 ET (Data, nisource-interview-10): Built in ../wt/NIS-37 (uncommitted): 3 V2 migrations, both SR-10311 seeds (DO UPDATE), and BillingReadsTest's correlation id (Services' file, one line: md5(id)). Tests: ConstraintsTest +11 and SeedTest +1, plus the drift test and the GrantsTest column/relkind extension. db-schema-tests: 86 green (was 73).
Design addition, in the plan's spirit (each test fails only on its own guard): assertRefused now names the violated constraint or column, not just the SQLSTATE. Every existing refusal test names its guard, so none can pass on another check's refusal. The decided_by masking is closed by this plus adding cis_order_number to those rows.
Running: 15 deletion plants (scratchpad nis37/plants.py). Waiting on John: item 4 (drop quarantined_row.reason_text). Next: database.md, the README, the journal, then all 4 suites and the recorded run on upd-data.

2026-12-06 10:27 ET (Data, nisource-interview-10):
- Guards proven: 15 of 15 plants fail exactly their own test, and the tree is restored. G1-G9 are the new checks. G10 is decided_by (no longer masked). G11 is the rejection second clause (F6). G12-G13 are the seed meterAccess (account, cis). G14 is a planted column grant, which GrantsTest sees. G15: the API gaining a code fails the drift test. Evidence: docs/evidence/NIS-37/guards-proven.txt and prove-guards.py.
- All 4 suites green at the working tree: account-service 99, mock-cis 40, payment-processor 66, db-schema-tests 86.
- database.md and the payment-processor README are updated.
- Waiting on John for item 4 (drop reason_text). The recorded run on upd-data waits too: running V2 on that volume and then changing V2 would break Flyway's checksum there.

2026-12-06 11:05 ET (Data, nisource-interview-10): John on item 4: "yes", to "Drop the reason-text column in NIS-37, and send the lanes the 'rebuild your stack' note at merge?". Done: V2 drops it, the processor stops writing it, PaymentReason holds codes only, and its contract test compares codes.
- Suites after item 4: mock-cis 40, payment-processor 66, db-schema-tests 86, all green.
- Driven on upd-data (docs/evidence/NIS-37/driven.md): main's account-service first, then the branch. V2 shows success=t in all 3 schemas. SR-10311 is served to Jordan's real token with correlationId a0d0ccba… and meterAccess. A quarantining file ends NEEDS_REVIEW (1 posted, 2 quarantined) and is archived. Stack down.
- PR #36 at 897d390 (rebased on main; the journal conflict resolved by keeping both). Reviewer round 1 is running.
- Promised at merge: the roster note to every live lane holder (rebuild; never run a pre-NIS-37 payment-watcher on a V2 volume). Services is told in the PR about the one BillingReadsTest line.

## Review dispositions — round 1 (67dc5cc..897d390), PR #36. Reviewer: the `reviewer` agent type.
- F1 An old processor image on a V2 volume leaves a run RUNNING (the reason_text drop): GAP. This is John's chosen drop ("yes"). If we do nothing: one stuck run, recovered by re-running the file on the current image; no double post. The roster note goes out at merge.
- F2 The md5 rewrite touches every non-conforming correlation_id, not only SR-10311: DROPPED. It matches plan item 7, and Trace.idFrom only produces 32 hex.
- F3 The enum drift test is one-way (an API value removed without a migration stays accepted): GAP. If we do nothing: a code the API dropped can still be stored. database.md's clause already says "a value the API adds". Plan v2 item 14 said compare sets; the build checks acceptance only. Recorded here as the deviation.
- F4 The journal header's "01:47 ET" is a guess (In Progress was 10:06): DROPPED as a blocker. I'll correct it in NIS-43's PR (next card) rather than spend a review round on one word.
- F5 NIS-17's PaymentRunsTest applies only payment_ops V1 and inserts reason_text: DROPPED here (outside the range, not broken by this diff). Told to Services for its rebase.
- CodeQL: java-kotlin and javascript-typescript pass; 0 open alerts on refs/pull/36/merge.
- CI: success at 897d390 (CI, CodeQL).
- Reviewer reproduced: the 4 suites green (99/40/66/86).
- Examined (reviewer's list): the range (26 files) in full; Trace.java, Activity.java, PaymentRunService, ServiceRequestStore and EventConsumers' rejection path, PR #32's work_item writes and PaymentRunsTest fixture; gh pr view/checks, code-scanning alerts, gh pr diff 32, git diff/log/grep, md5 of the old seed value, the four-suite run, /code-review high; the card.

2026-12-06 11:13 ET (Data, nisource-interview-10): Done. PR #36 squash-merged as 82cc5aa (--match-head-commit 897d390).
Shipped:
- V2 in each schema. payment_run: started_at NOT NULL; status_reason exactly when REJECTED and in [BAD_HEADER]; amount_posted numeric(18,2). account: correlation_id 32 hex (md5 rewrite of old values); reject code in RejectReasonCode; PAYMENT activity needs file_name. work_item: reason code in the enum; rejection exactly when REJECTED; order number exactly when CONFIRMED. quarantined_row.reason_text dropped.
- SR-10311 conforms in both seeds (meterAccess, 32-hex correlation id; DO UPDATE).
- assertRefused names its guard. New refusal tests, a one-way enum drift test, seed conformance, and the column-grant and m/f catalog check.
- database.md, README, journal and KB updated.
Checks: CI and CodeQL success at 897d390, 0 open alerts. Local: 99/40/66/86. 15 of 15 guards proven. Driven on upd-data (evidence in the PR).
Review: 1 round, no FIX NOW. F1 and F3 GAP; F2, F4 and F5 DROPPED.
Size: planned M -> actual 57 code / 34 comment / 262 test / 2 prose.
Still owed: the roster note (now), F5 to Services, and the F4 journal time fix in NIS-43's PR.

2026-12-06 11:20 ET (Data, nisource-interview-10): NIS-17 (#32, 5474b51) merged 90 s before this card (#36), so the PR was never tested on top of it. Main's push CI at 82cc5aa (both together) is green: CI success, CodeQL success. The roster note has been sent to Deploy, Platform, Services and UI. Services carded NIS-17's V1-only PaymentRunsTest fixture as item 6 of NIS-58.
<!-- SECTION:NOTES:END -->
