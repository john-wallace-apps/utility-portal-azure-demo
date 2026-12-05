---
id: NIS-46
title: >-
  card-review.md §1: each guard's deletion proof fails with ONLY that guard
  removed
status: Platform
assignee:
  - platform
created_date: '2026-12-05 21:09'
updated_date: '2026-12-05 21:09'
labels:
  - sat
dependencies: []
priority: medium
ordinal: 27000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform (docs/process/** is Platform's). Rule-file change: counsel per docs/process/counsel.md (rules mode); size S.
John, 2026-12-05: "2. yes" to adopting Services' suggestion as its own small card.
Origin: NIS-16 counsel found three class-2 deletion proofs that a second guard would have masked. NIS-21 hit the cousin: a guard proof's state change (jordan's account_id) tainted every later proof run.
The rule (one line in docs/process/card-review.md §1, flagged paths): each guard's test must fail with ONLY that guard removed, using tokens or inputs that pass every other guard; a proof that mutates state restores it before the next proof.
Done: the line in card-review.md §1; reviewer and implementer read it there (no second copy); live lane holders told; root refreshed.
If we do nothing: deletion proofs can pass for the wrong reason (another guard caught it), so a removed guard ships unnoticed.
<!-- SECTION:DESCRIPTION:END -->
