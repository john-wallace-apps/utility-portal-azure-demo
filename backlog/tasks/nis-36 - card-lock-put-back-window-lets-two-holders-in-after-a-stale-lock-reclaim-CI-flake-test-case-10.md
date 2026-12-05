---
id: NIS-36
title: >-
  card-lock: put-back window lets two holders in after a stale-lock reclaim (CI
  flake, test case 10)
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 17:05'
updated_date: '2026-12-05 17:25'
labels: []
dependencies: []
priority: medium
ordinal: 3300
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: flagged (the board lock; a lost card edit). Counsel: yes (process tooling). Size S. NIS-1's mechanism: John's word before changing it.

**Evidence.**
- CI run 47545102627, `tools` job, macOS, on NIS-4's PR #6 (2026-12-05T16:59Z): `FAIL stale race: only 5 of 6 survive` in tools/board/test-card-lock.sh case 10.
- NIS-1 recorded a flake once in 15 local runs without the FAIL line; this is very likely the same one.
- Reported by Services, who re-ran the job.

**Suspected mechanism (from reading tools/board/card-lock lines 42-64; not yet reproduced).**
1. Waiters A and B both read the dead holder pid D.
2. A renames the lock aside, sees D, removes it, and takes the lock with shlock.
3. B then renames the lock aside, which is now A's fresh lock, sees "A" (not D), and starts putting it back with `ln aside lock`.
4. Between B's `mv` and its `ln` the lock file does not exist, so waiter C's shlock succeeds.
5. B's `ln` then fails because C's lock exists, and B `rm`s the aside, which is A's lock. Now A and C both believe they hold the lock.
6. Two read-modify-write edits overlap, and one note is lost. That is exactly what case 10 detects.

**Impact.** It needs a stale lock (a holder killed mid-edit) plus three or more waiters at once: rare on the real board, but a lost card note when it happens. In CI it makes the required `tools` check flaky for every lane, once the rulesets are applied.

**Scope.**
- Reproduce first: loop case 10, and add a deterministic case using the CARD_LOCK_TEST_RACE hook between the mv and the ln.
- Then close the window. For example, never let the lock path go empty: take a second guard lock (shlock on `$lock.reclaim`) around the read-check-reclaim, so only one waiter reclaims at a time. Or reclaim only when the content still equals D, by `ln`-ing a new lock under the guard.
- Prove the guard by deletion. Never weaken case 10.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A deterministic test reproduces two holders after a stale reclaim, and fails without the fix
- [ ] #2 Case 10 passes 50 consecutive local runs and in CI
- [ ] #3 John's word recorded before card-lock changes (NIS-1 mechanism)
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 John: "2. yes": NIS-36 goes ahead of NIS-33 in the Platform queue (ordinal 3300, top). Next holder: start here.
<!-- SECTION:NOTES:END -->
