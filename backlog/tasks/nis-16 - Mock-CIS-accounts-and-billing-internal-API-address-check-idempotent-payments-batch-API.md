---
id: NIS-16
title: >-
  Mock CIS: accounts and billing internal API, address check, idempotent
  payments batch API
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-6
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The legacy system of record stand-in. Internal endpoints only (client-credentials auth, not routed by the gateway). `POST /internal/payments:batch` takes up to 500 rows and returns POSTED or DUPLICATE per row; the ledger's primary key on payment_id is the guard (never-exempt class 3).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The same batch posted twice posts each payment once; the second call reports DUPLICATE for every row (test, guard proven by dropping the key)
- [ ] #2 Partial failure in a batch leaves no half-posted row (transaction test)
- [ ] #3 Internal endpoints reject a customer token
- [ ] #4 Balance derived as latest statement minus payments since
<!-- AC:END -->
