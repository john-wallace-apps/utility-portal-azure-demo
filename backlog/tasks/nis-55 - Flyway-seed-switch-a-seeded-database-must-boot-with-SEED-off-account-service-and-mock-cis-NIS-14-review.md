---
id: NIS-55
title: >-
  Flyway seed switch: a seeded database must boot with SEED off (account-service
  and mock-cis; NIS-14 review)
status: Services
assignee:
  - services
created_date: '2026-12-06 04:13'
updated_date: '2026-12-06 04:14'
labels: []
dependencies:
  - NIS-14
priority: medium
ordinal: 34000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: unflagged. Counsel: no (S).

From the NIS-14 review, round 1, finding 5 (DEFER). FlywaySeedConfig in account-service (NIS-14) and in mock-cis adds db/seed only when SEED=true. A database first migrated with SEED=true, then started with SEED unset, fails Flyway validation ("applied migration not resolved locally": R__seed), and the service does not boot. Fix: ignoreMigrationPatterns("*:missing") when the seed is off, or always resolve db/seed and gate the SQL another way; the same in both services (payment-processor has its own copy: tell Data).
If we do nothing: turning SEED off on a seeded Azure database stops the service at boot (clear in the logs).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A database migrated with SEED=true boots with SEED=false (test), in account-service and mock-cis
<!-- AC:END -->
