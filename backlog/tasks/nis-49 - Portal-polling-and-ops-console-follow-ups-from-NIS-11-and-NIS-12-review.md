---
id: NIS-49
title: Portal polling and ops-console follow-ups from NIS-11 and NIS-12 review
status: UI
assignee:
  - ui
created_date: '2026-12-06 02:33'
updated_date: '2026-12-06 02:33'
labels:
  - sun
dependencies: []
ordinal: 20000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: UI. Risk flag: unflagged (display and polling; no auth or customer-data path changes). Counsel: no (S card or no trigger). Plan on this card before code.

Small fixes recorded as GAPs on NIS-11 (request status page), NIS-44 (portal query defaults) and NIS-12 (ops work queue), plus four nits Data routed from NIS-19's review. John, 2026-12-05: "2. yes" (card them as one follow-up behind NIS-13 and NIS-38).

Polling:
- Status page: stop polling after a permanent 4xx (401/403/404) even with a request on screen (NIS-11 GAP; Data nit 1).
- Status page: cap or back off polling on a long-open request (Data nit 2).
- Ops queue: stop polling when the first load failed with a 4xx, using the status page's pollInterval pattern (NIS-12 F3).

Ops console:
- Reject dialog: disable Cancel and ignore Escape and backdrop while the reject is in flight (NIS-12 R2-1).
- Auto-confirm: no save.reset() or input edits while a save is in flight (NIS-12 R2-2).
- Guard test: replace the fixed 50 ms settle with a positive wait, so the no-/ops-request check cannot pass vacuously (NIS-12 F2).

Wording:
- Timeline "Confirmed · email sent" reflects notifyEmail, not a sent email: reword, for example "we'll email you" (Data nit 3).
- Final bill: the "By email" fallback for MAIL with no address (unreachable, since the contract 422s; make it explicit) (Data nit 4).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Each item above is fixed or explicitly dropped with a reason on the card
- [ ] #2 Tests cover the polling stops and the in-flight dialog guard
<!-- AC:END -->
