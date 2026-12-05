---
id: NIS-7
title: 'Payment file contract: ratify the CSV format and reason codes; sample files'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:49Z'
updated_date: '2026-12-05 18:36'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-13, NIS-19.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Data ↔ UI (the ops screen's reason texts). This card holds the contract; the UI lane restates the reason texts here.

Ratify `docs/contracts/payment-file.md`. Write `local/sample-files/` with a generator script: a clean file, the 1,845-row file with exactly three bad rows (account not found, duplicate payment id, bad amount), and a bad-header file.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 docs/contracts/payment-file.md marked RATIFIED
- [ ] #2 Generator produces the three sample files deterministically
- [ ] #3 The UI lane has restated the reason codes and texts on this card
- [ ] #4 Counsel convened; synthesis and John's decision on the card
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, nisource-interview-d4, from NIS-6, now Done) — inputs and promises for this card:
1. PROMISED (NIS-6 review round 3, F1 GAP): in this card's PR, mark the Database row of docs/contracts/README.md "(RATIFIED, NIS-6)".
2. The seed pins the values below (database.md "Seed data", and the header of services/mock-cis/.../db/seed/R__seed.sql). The generator must READ them from there, never restate them.
   - Demo account 0000-1234-56. Its PAY-20261202 payment is BANK-20261202-000117, 96.20, paid 2026-12-01.
   - PAY-20261204's duplicate row repeats BANK-20261203-000877 (0000-4410-77, 120.00, posted 2026-12-03 from PAY-20261203.csv).
   - The bad-amount row uses 0000-2307-15 ("12O.50").
   - The not-found row uses 0000-9981-02, which is absent from the seed on purpose.
3. CONTRACT CLASH to resolve here. payment-file.md says sample PAY-20261202.csv is "clean, includes the demo account's $96.20". But the seed already has PAY-20261202.csv as a FINISHED run (POSTED, 1,977 rows), and the payment as posted (John, 2026-12-05: seed the run history). Re-dropping it is reported as a duplicate run and never processed. Reword the contract so PAY-20261202 is history, not a live demo drop. The live demo file is PAY-20261204.csv (1,845 rows, 3 bad). Any other clean sample must use a new file name and fresh payment ids.
4. Run ids are opaque uuids. payment_ops.quarantined_row has reason_code (payment-file.md's 6 codes, CHECKed), reason_text and detail (ops-only, e.g. "already posted on Dec 3").
5. UI restates the reason texts (AC #3). The UI lane holder is on the roster.
<!-- SECTION:NOTES:END -->
