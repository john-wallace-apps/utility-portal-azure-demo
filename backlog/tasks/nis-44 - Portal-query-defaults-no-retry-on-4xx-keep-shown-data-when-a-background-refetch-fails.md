---
id: NIS-44
title: >-
  Portal query defaults: no retry on 4xx, keep shown data when a background
  refetch fails
status: Done
assignee:
  - ui
created_date: '2026-12-05 20:36'
updated_date: '2026-12-06 00:41'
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
- [x] #1 QueryPanel keeps showing data when a refetch fails (test: data, then a failing refetch, data still shown)
- [x] #2 The production QueryClient does not retry 4xx and retries 5xx at most once (test on the defaults)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (UI / nisource-interview-77, 2026-12-05 19:29)

**Still wanted?** Yes. John said "1. yes" to building it before NIS-11 (request status page), so that page renders through QueryPanel on these defaults instead of writing its own failure policy (NIS-11 counsel, Architect). If we do nothing: a backend blip swaps a loaded panel for its error state, a failed read takes about 7 s to show, and NIS-11 would write a second policy.

**Scope.** Two defaults, each with one home. (1) A new `src/api/queryClient.ts` exports `createQueryClient()` and `shouldRetry(failureCount, error)`. An ApiError below 500 is never retried; a 5xx or network error is retried once. main.tsx uses `createQueryClient()` in place of `new QueryClient()`. (2) QueryPanel shows its error state only when there is no data. When a refetch fails while data is shown, the children stay, with a small inline notice above them: "Couldn't refresh your <what>." plus Try again. Done means both ACs, Vitest green, and driven on MSW.

**Approach.** queryClient.ts is about 15 lines and panels.tsx changes by about 10. renderApp.tsx keeps `retry: false` (an error shows at once in tests), but builds on `createQueryClient()` so the rest of the defaults are shared.

**Reversibility.** Display and client defaults only; no persisted format or contract.

**What already knows this.** ApiError.status (client.ts) is the one source of the HTTP status. The /me query already sets its own `retry: false` and `staleTime: Infinity` (useSession.ts), which win over the defaults, so it is unchanged. QueryPanel is the one place panel states are written (panels.tsx), and Overview and Billing use it. The wizard's DetailsStep and AddressFields check `isError` themselves (below).

**Forest signals and grade.** The forest tool is not adopted. Grade: CLEAN. Retry policy has one home (queryClient.ts) and panel states one (QueryPanel).

**Debt.** Removes one: the bare client that retried 401s, each retry calling signIn. Adds none.

**NOT DOING.**
- The wizard's own isError checks (DetailsStep's addresses, AddressFields' check). If we do nothing: a failed background refetch during the wizard shows its warning, but the wizard is open for a minute, and both queries are fetched once.
- A stale-data timestamp. If we do nothing: the notice says only that a refresh failed.

**The way out.** Try again on the inline notice and on the error state; the data stays readable meanwhile.

**Other handlers on the same event.** None.

**For the implementer.** The notice shows fixed copy, never error.message or the problem body (NIS-9 counsel). No logging.

**Tests (unflagged).**
- queryClient.test.ts: shouldRetry is false for 400, 401, 403, 404 and 422; true once and false on the second attempt for 500 and 503 and for a TypeError (network); createQueryClient's defaults use it.
- panels: a panel with data, then a failing refetch, keeps the data and shows the notice; Try again refetches; with no data, an error still shows the error state.

**Size band.** S (up to 100). Estimate ~35 code lines.

**Re-plan trigger.** About 200 code lines, or review round 3.

**Counsel.** No: an S card with no contract, seam or rule change (counsel.md).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 19:36 (UI / nisource-interview-77): built and driven; PR #18 at 7978be3.
- Driven at ui.localhost:5184 on MSW, signed in as jordan (NIS-21's realm in a throwaway Keycloak, container nis44-keycloak-throwaway, still running for NIS-11's drive). window.fetch was patched in the page: summary returned 404, activity failed on the network; then Billing → Overview. Calls: summary +0 and +267 ms (no retry); activity +267 and +1269 ms (one retry). Both panels kept their data under "Couldn't refresh your …". Try again on activity cleared its notice. Screenshot: docs/evidence/NIS-44/refresh-failed.png.
- The first drive found an off-by-one: `failureCount < 2` retried twice (+0, +1 s, +3 s), because TanStack passes 0 on the first failure. Fixed to `< 1`; the test now counts real calls through the client (4 of 12 fail on the old line).
- Next: independent review.

## Review dispositions — round 1 (c11c877..7978be3)
Reviewer: the `reviewer` agent type. It found no FIX NOW and proved all three guards by deletion in a scratch clone.
- F1 A refetch that fails with a 4xx keeps the old data under the mild notice (I1): GAP. The card's AC #1 makes no status exception, and a 403 or 404 on a read that just succeeded needs a mid-session revoke the demo never does. If we do nothing: after a mid-session 403 or 404, a panel keeps its last data under "Couldn't refresh" instead of an error.
- F2 The knowledge-base note names only DetailsStep (I3): DROPPED, per the reviewer. It is an example, and the card's NOT DOING names both.
- F3 408 and 429 are never retried (I4): GAP. That is the plan as written. If we do nothing: a throttled read shows its error at once, not after one retry. NIS-27 (APIM rate limits) has the poll-rate note.
- I2 (DetailsStep isError), I5 (non-ApiError retried), I6 (test hangs rather than miscounts), I7 (other tests use a bare QueryClient): DROPPED, per the reviewer: NOT DOING / as planned / still fails / outside the range.
- CodeQL: configured; 0 open alerts on refs/pull/18/merge (javascript-typescript 0, java-kotlin 0).
- Checks: CI green at 7978be3 (portal, services, stack, tools, CodeQL).
- examined: "Range origin/main...7978be3, 9 files, +130/-20 (one PNG). Read in full: queryClient.ts and test, main.tsx, panels.tsx, renderApp.tsx, the OverviewPage.test diff, the journal and knowledge-base diffs, the screenshot, client.ts (401 path), account/queries.ts, auth/useSession.ts, AddressFields.tsx, DetailsStep.tsx; the card, code-review.md, card-review.md, nis-implement §3, reviewer.md. Commands: gh pr view 18, git diff, npm test (175 passed) and typecheck in the worktree, three guard deletions in a scratch clone, gh pr checks, CodeQL alerts and analyses (GET), /code-review high, git status and rev-parse before and after."

2026-12-05 19:41 (UI / nisource-interview-77): Done. PR #18, squash 5e72d35.
Shipped: `createQueryClient()` / `shouldRetry` in apps/portal/src/api/queryClient.ts (no retry on a 4xx ApiError; a 5xx or network failure retried once), used by main.tsx and the tests' renderApp. QueryPanel shows its error state only with no data; with data, a failed refresh keeps it under "Couldn't refresh your <what>." with Try again. Driven in the browser (notes above). The drive caught an off-by-one in the retry count, now tested through the real client.
Size: planned S -> actual 32 code / 11 comment / 64 test / 0 prose
Review: one round, no FIX NOW. Two GAPs: 4xx refetch keeps stale data; 408/429 not retried. CI green; CodeQL 0 alerts.
Unblocks NIS-11 (request status page), which is next.
<!-- SECTION:NOTES:END -->
