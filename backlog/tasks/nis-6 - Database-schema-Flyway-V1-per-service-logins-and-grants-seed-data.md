---
id: NIS-6
title: 'Database schema: Flyway V1 per service, logins and grants, seed data'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 08:05'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
  - NIS-2
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-14, NIS-15, NIS-16, NIS-17, NIS-19.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Data ↔ Services. This card holds the contract; the Services lane restates it here.

From `docs/contracts/database.md` (DRAFT): Flyway `V1__*.sql` under each owning service (`account`, `cis`, `payment_ops`), a Postgres init script creating the three logins with rights on their own schema only (and `cis_svc` SELECT on `payment_ops`), and seed migrations (`R__seed*.sql` or a seed profile) for ~50 accounts, the demo customer and the design's sample statements and payments.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Each service's Flyway migrations apply cleanly against Postgres 16 in a Testcontainers test
- [ ] #2 A test proves account_svc cannot write cis or payment_ops, and cis_svc can only read payment_ops (guards proven by deletion)
- [ ] #3 cis.payment has its primary key on payment_id; payment_run has the count check constraint
- [ ] #4 Seed data matches the design (demo account 0000-1234-56, its statements and three payments)
- [ ] #5 The Services lane has restated the schema on this card; counsel convened
- [ ] #6 docs/contracts/database.md marked RATIFIED
<!-- AC:END -->
