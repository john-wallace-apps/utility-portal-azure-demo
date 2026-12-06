---
id: NIS-40
title: >-
  DB tests: switch db-schema-tests to services/test-support ServiceDatabase;
  delete SchemaDatabase
status: In Progress
assignee:
  - data
created_date: '2026-12-05 18:40'
updated_date: '2026-12-06 06:26'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-9d): ServiceDatabase.ensurePrepared does not remember a first failure. If bootstrap.sql fails in one test class, every later class reports "role azure_admin already exists" instead of the real error. When switching over, store the first exception and rethrow it (about 5 lines).
<!-- SECTION:NOTES:END -->
