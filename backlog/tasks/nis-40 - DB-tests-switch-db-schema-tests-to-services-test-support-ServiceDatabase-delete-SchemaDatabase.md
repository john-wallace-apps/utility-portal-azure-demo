---
id: NIS-40
title: >-
  DB tests: switch db-schema-tests to services/test-support ServiceDatabase;
  delete SchemaDatabase
status: In Progress
assignee:
  - data
created_date: '2026-12-05 18:40'
updated_date: '2026-12-06 06:27'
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
<!-- SECTION:NOTES:END -->
