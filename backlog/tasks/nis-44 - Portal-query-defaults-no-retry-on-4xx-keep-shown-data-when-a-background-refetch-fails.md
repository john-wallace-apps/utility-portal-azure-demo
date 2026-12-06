---
id: NIS-44
title: >-
  Portal query defaults: no retry on 4xx, keep shown data when a background
  refetch fails
status: In Progress
assignee:
  - ui
created_date: '2026-12-05 20:36'
updated_date: '2026-12-06 00:29'
labels:
  - sat
dependencies: []
ordinal: 25000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: UI. Risk flag: unflagged. Size: S. From NIS-9's review, round 1 (findings F1 and F2, PR #15).

Two portal-wide query behaviours, one home (main.tsx's QueryClient and pages/shared/panels.tsx's QueryPanel):

1. **Production retries 4xx and shows errors late.** main.tsx builds a bare `new QueryClient()`: retry 3 with backoff, so a failed account read keeps the skeleton up about 7 seconds, and 401, 403 and 404 are retried (a 401 calls auth.signIn again on each retry). Fix: default `retry` to a function that never retries an ApiError with status < 500, and retries 5xx once.
2. **A failed background refetch hides good data.** TanStack v5 keeps `data` and sets `isError` when a refetch fails, and QueryPanel checks `isError` first. With refetch-on-focus on, a gateway blip while the presenter switches tabs replaces a loaded panel with "We couldn't load your …". Fix: show the error state only when there is no data (`isError && data === undefined`); optionally a small inline notice when stale.

If we do nothing: during the demo, a backend blip can swap a loaded panel for its error state until Try again, and a failed read takes about 7 seconds to show.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 QueryPanel keeps showing data when a refetch fails (test: data, then a failing refetch, data still shown)
- [ ] #2 The production QueryClient does not retry 4xx and retries 5xx at most once (test on the defaults)
<!-- AC:END -->
