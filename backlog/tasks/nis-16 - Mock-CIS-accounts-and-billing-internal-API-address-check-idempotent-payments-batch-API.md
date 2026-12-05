---
id: NIS-16
title: >-
  Mock CIS: accounts and billing internal API, address check, idempotent
  payments batch API
status: Services
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-05 16:59'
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
- [ ] #4 Balance (amountDue) = sum of all statements minus sum of all posted payments (running ledger; 128.47 for the demo account). Test with the seed.
- [ ] #5 Batch results per NIS-4's cis-internal.openapi.yaml: exactly one result per row, POSTED | DUPLICATE (with original runId/postedOn) | ACCOUNT_NOT_FOUND; >500 rows is 422 for the whole batch
- [ ] #6 Internal endpoints accept only audience cis-internal + role cis.internal; a user token on /internal/** is 403 and an internal token on /api/** is 403 (guards proven by deletion)
- [ ] #7 Batch: a non-positive amount, or the same paymentId twice in one request, is 422 for the whole batch, with nothing posted (NIS-4 review F1/F2)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-58): AC #4 replaced with the ledger balance rule (John, 2026-12-05, via Data on NIS-6). Added the batch-result and caller-identity criteria from NIS-4's counsel (class 2 and 3; John agreed 2026-12-05).
<!-- SECTION:NOTES:END -->
