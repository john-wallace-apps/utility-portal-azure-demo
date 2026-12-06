---
id: NIS-40
title: >-
  DB tests: switch db-schema-tests to services/test-support ServiceDatabase;
  delete SchemaDatabase
status: Done
assignee:
  - data
created_date: '2026-12-05 18:40'
updated_date: '2026-12-06 06:45'
labels: []
dependencies:
  - NIS-16
priority: low
ordinal: 21000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged (test harness only; the tests' assertions stay). Size: S.

Debt from NIS-16 (Mock CIS batch): Services adds services/test-support/ ServiceDatabase, which runs the same steps as db-schema-tests' package-private SchemaDatabase. Two holders of the database bootstrap for tests would drift. Once NIS-16 merges, switch db-schema-tests to ServiceDatabase (keeping the extra-role hook for `intruder`) and delete SchemaDatabase. Proposed by NIS-16's counsel via Services (nisource-interview-9d), 2026-12-05; agreed by Data.

If we do nothing: a bootstrap change (a new login or grant) must be made twice, and the schema tests could pass on a setup the services no longer use.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan v1 (Data, nisource-interview-10, 2026-12-06 01:35 ET). S, unflagged. No counsel: an S card, not a contract or seam card (counsel.md).

Still wanted? Yes. If we do nothing, a new login or grant has to be added in two places, and the schema tests could pass on a setup the services no longer use.

Scope: db-schema-tests stops preparing its own database. It calls test-support's ServiceDatabase.ensurePrepared("intruder") for the container, admin, logins and bootstrap.sql, then runs its own extras on top: a second bootstrap run (the idempotency check) and Flyway as each login over that service's real migration and seed folders. SchemaDatabase is deleted. Every existing assertion stays as it is. Done means the module's suite is green with the same test count, and a planted grant deletion still fails GrantsTest.

Approach:
- services/test-support ServiceDatabase (Services' path; Services' agreement is asked for on this card before merge):
  (a) remember the first failure and rethrow it on every later call, instead of "role azure_admin already exists" (the card's note);
  (b) a public runBootstrap() that the prepare step also uses, so db-schema-tests can run it a second time without its own copy of the psql call;
  (c) a later call asking for an extra login that the first call did not create fails loudly instead of being silently ignored. That is what keeps the extra-role hook honest.
- services/db-schema-tests: new package-private SchemaFixture with only what is schema-test specific: SCHEMA_OF and SERVICE_OF, prepare() (ServiceDatabase plus the second bootstrap plus migrate), flyway(login), and the assertion helpers (inRolledBackTx, assertRefused, queryOne). The 4 test classes switch their imports to it. Add the test-support dependency (test scope) to the pom. Delete SchemaDatabase.java.

Reversibility: test code only. One revert undoes it.

What already knows this: the test database bootstrap (admin, logins, bootstrap.sql through psql) has two holders today, SchemaDatabase and ServiceDatabase. After this card it has one, ServiceDatabase. Which login owns which schema stays in SchemaFixture, as the only test-side copy (the services' Flyway configs are the runtime holders).

Forest: not adopted in this project (dev-practices.json notes: "forest ... not adopted yet"). Grade by inspection: MINOR (two holders of one concern), fixed in this card.

Debt: removes the second holder. Adds none.

NOT DOING: no new schema assertions; no change to bootstrap.sql or the migrations; no change in how the services' own tests use ServiceDatabase (the signature stays). If we do nothing about those, nothing changes.

The way out: n/a (test harness). Other handlers: n/a.

For the implementer:
- No credential literals; passwords stay random per run.
- Prove the harness did not get weaker. With the swap in place, delete one grant guard (a REVOKE or GRANT in local/postgres/bootstrap.sql) and watch GrantsTest fail. Restore it. Record the command and the failure here. A harness connecting as a more powerful role would otherwise turn those tests green for the wrong reason.
- Also run the services that use ServiceDatabase (account-service, mock-cis, payment-processor) to show (a)–(c) did not break them.

Size: S (est. ~60 code lines in main code; tests are mostly import changes). Re-plan trigger: about 200 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): ServiceDatabase.ensurePrepared does not remember a first failure. If bootstrap.sql fails in one test class, every later class reports "role azure_admin already exists" instead of the real error. When switching over, store the first exception and rethrow it (about 5 lines).

2026-12-06 01:41 ET (Data, nisource-interview-10): Services agreed, in its words (nisource-interview-60): "agreed to NIS-40's three ServiceDatabase changes: (a) remember and rethrow the first failure, (b) a public runBootstrap() that ensurePrepared also uses, (c) a later ensurePrepared(extra...) naming an uncreated login throws." Services checked that today no caller passes extra logins. Heads-up from Services: if NIS-17 (Mock CIS work queue, PR #32) merges first, rerun mock-cis's suite, because it adds MockCisTest and PaymentRunsTest.

Built and checked locally on branch NIS-40-db-tests-service-database:
- db-schema-tests: 73 tests, 0 failures (SampleFiles 10, Constraints 21, Grants 26, Seed 16). That is the same count as main, which I ran with the changes stashed.
- Harness not weaker (planted guard): deleted the "REVOKE ALL ON DATABASE ... FROM PUBLIC" line in local/postgres/bootstrap.sql, then ran `tools/dev/mvn -f services/pom.xml -pl db-schema-tests -am test -Dtest=GrantsTest -Dsurefire.failIfNoSpecifiedTests=false`. Result: "GrantsTest.anyOtherLoginCannotConnect:152 Expecting code to raise a throwable", 26 run, 1 failure. Restored the line; git status is clean.
- (a) driven: appended "SELEC broken_on_purpose;" to bootstrap.sql. All 4 classes report "bootstrap.sql as azure_admin failed: ... syntax error at or near "SELEC"" (4 of 4). None reports "role azure_admin already exists". Restored.
- Next: the account-service, mock-cis and payment-processor suites (running), then the PR.

2026-12-06 01:31 ET (Data, nisource-interview-10): correction to two times I guessed instead of reading the clock. The note above stamped "01:41" was written at 01:30. Plan v1's "01:35" was committed at 01:26 (commit 6adc76b).

## Review dispositions — round 1 (1e8f221..42ab0ee), PR #34. Reviewer: the `reviewer` agent type.
- F1 The PR conflicted with main in docs/journal.md (NIS-38's entry), so CI and CodeQL never ran: FIXED. Rebased on origin/main bc09cc0 and kept both journal entries. New head 3a2a2d9. `git range-diff 42ab0ee~1..42ab0ee bc09cc0..3a2a2d9` differs only in docs/journal.md context. The reviewer: "After a rebase that touches only the journal, I don't need another round; just read CI and CodeQL green before merging." CI and CodeQL are to be read at 3a2a2d9 before merge.
- F2 No test covers ServiceDatabase's rethrow (a) and its uncreated-login check (c): GAP. If we do nothing, a regression in (c) turns a clear message into an authentication error in a test harness. (a) was driven by hand (4 of 4 classes show the real error).
- F3 The cached exception is the same instance on every later call (addSuppressed noise): GAP. If we do nothing, failure reports are noisier when the bootstrap is already broken. A 1-line fix whenever someone next touches ServiceDatabase.
- Dropped by the reviewer: catching Error; runBootstrap unsynchronized; PASSWORD set before CREATE ROLE (not reachable); SchemaFixture not caching its failure; idempotency checks exit code only (pre-existing; NOT DOING); extra logins not checked against ADMIN or SERVICE_LOGINS (pre-existing, Services').
- CodeQL: not run on 42ab0ee (the PR was not mergeable); to be read at 3a2a2d9.
- Reviewer reproduced it at 42ab0ee: the 4 suites green (99/40/66/73), and the REVOKE plant fails GrantsTest.anyOtherLoginCannotConnect:152.
- Examined (reviewer's list): all 9 files in the range; bootstrap.sql:40; GrantsTest:140-160; the card and plan; reviewer.md, code-review.md, card-review.md, nis-implement §3; gh pr view, git diff, grep of SchemaDatabase and ensurePrepared callers, git merge-tree, gh api pulls/check-runs/code-scanning, gh pr checks; a full suite run and the plant in a scratch clone; /code-review high.

2026-12-06 01:45 ET (Data, nisource-interview-10): Done. PR #34 squash-merged as a7906d7 (--match-head-commit 3a2a2d9).
Shipped: db-schema-tests now prepares its database through test-support's ServiceDatabase, so the test bootstrap has one holder. SchemaFixture keeps only the schema tests' extras: the intruder login, a second bootstrap run, Flyway as each login, and the assertion helpers. SchemaDatabase is deleted. ServiceDatabase now rethrows the first failure, has a public runBootstrap(), and throws when a later call names an extra login the first call did not create (Services agreed).
Checks: CI success and CodeQL success at 3a2a2d9, 0 open alerts (analysis of refs/pull/34/merge, 0 results). Local at 42ab0ee: account-service 99, mock-cis 40, payment-processor 66, db-schema-tests 73, all green. The REVOKE plant fails GrantsTest.
Review: 1 round. F1 FIXED (journal conflict, rebase only); F2 and F3 GAP.
Size: planned S -> actual 32 code / 14 comment / 285 test / 0 prose (journal excluded).
<!-- SECTION:NOTES:END -->
