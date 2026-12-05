---
id: NIS-36
title: >-
  card-lock: put-back window lets two holders in after a stale-lock reclaim (CI
  flake, test case 10)
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 17:05'
updated_date: '2026-12-05 17:30'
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

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05 12:58 ET, nisource-interview-fa)

**Still wanted?** Yes. If we do nothing, the required `tools` check flakes for every lane, and a crashed holder plus three or more waiters loses a card note on the real board.

**Reproduced (before any change).** A scratch harness reproduces it 3 of 3, with no change to card-lock. A is a live holder. B has read a dead pid; CARD_LOCK_TEST_RACE hands it A's fresh lock before its rename, and a PATH shim makes `ln` sleep 0.6 s. C is a plain waiter. C runs while A still holds the lock. The control (same setup, no B) runs C after A, 2 of 2. So the mechanism on the card is right: the lock path is empty between `mv` (line 50) and `ln` (line 56).
Also found: macOS shlock never removes an existing lock, even one naming a dead pid ("lock time changed", exit 1). So every stale reclaim goes through card-lock's own code; shlock's own unlink is not a second race.

**Scope.** Close the two-holder window by removing pid-file reclaim altogether. card-lock takes a kernel `flock` through `/usr/bin/lockf`. Done: the deterministic two-holder test fails on today's card-lock and passes on the new one, and case 10 passes 50 consecutive local runs and in CI.

**Options considered.**
1. RECOMMENDED: lockf(1), the replacement shlock's own man page names. The kernel releases the lock when its holder's file descriptor closes, so a crashed holder never leaves a stale lock. No reclaim code, no pid checks, no put-back. "In no event will lockf break a lock that is held by another process." Its timeout exit is 75 (EX_TEMPFAIL), the same busy code card-lock already uses. card-lock gets shorter.
2. A guard lock (shlock on `$lock.reclaim`) around the read-check-reclaim. It keeps today's design, but the guard is itself a pid file that can go stale (macOS shlock never reclaims), so it needs its own stale handling: the same problem one level down, or a manual cleanup step.
3. Never empty the path (ln-based reclaim with an inode compare). It is still check-then-remove, a time-of-check/time-of-use race, only narrower.

**Approach (tools/board/card-lock).**
- Open the lock on fd 9 (`exec 9>>"$lock"`), then `lockf -s -t "$wait_s" 9`. This is lockf's fd form: the lock is held by card-lock's open fd and outlives the lockf process. Exit 75 means print the same BUSY message and run nothing.
- Then run `"$@" 9>&-`: the command does not inherit fd 9. A background child (for example a detached `git gc --auto` from board-commit's git calls) can then never hold the board lock after card-lock exits. card-lock waits for the command, so the lock is held for exactly the command's run, as today.
- The command's exit status passes through, unambiguously: lockf's status and the command's are now separate, unlike `lockf cmd`.
- The lock file moves to `nis-card.flock` in the git common dir. A different name means an old shlock copy never meets the persistent flock file and "reclaims" it, and the reverse.
- Kept: CARD_LOCK_FILE, CARD_LOCK_WAIT (default 30), exit 2 for usage, no lock directory, or a lock path that cannot be opened (a directory). Exit 2 also when lockf is missing, as for shlock today.
- Removed: shlock, holder_alive, the reclaim loop, CARD_LOCK_TEST_RACE, the pid-checked EXIT trap.

**Tests (tools/board/test-card-lock.sh). Flagged: written before the code.**
- NEW, deterministic: the two-holder scenario above, as a case. It must FAIL on today's card-lock (proven by running the new test file against main's card-lock) and pass after.
- NEW: an overlap detector in the rmw edit (mkdir of an "inside" marker; a second holder fails it). Cases 2, 10 and 13 then catch two holders directly, not only through lost notes.
- Case 10 stays and is not weakened: a SIGKILLed holder (stale) plus 6 waiters, all notes survive. Run 50 times in a row locally.
- Cases 4 and 5 (dead pid; reused pid) are replaced by "a holder killed with SIGKILL mid-edit does not block the next waiter". That is the real-world stale case; pid files no longer exist.
- Cases 9 (put-back) and 11 (pid-checked release) test the removed mechanism. They are retired, with a comment naming why. This is not weakening: the property they guarded (never steal a live lock; never release another's) is now the kernel's, and the new deterministic case covers the steal directly. Flagged for counsel and John.
- Case 12: a directory at the lock path refuses with 2, nothing run. The empty-file half goes (no longer meaningful).
- Case 13: the worktree and main share `nis-card.flock`; checked by `lockf -t 0` returning 75 while a worktree edit holds it.
- NEW: a background child of the command does not keep the lock after card-lock exits (guards `9>&-`). Each guard is proven by deletion: remove `9>&-`, `-t`, and the shared common-dir path in turn; watch the matching case fail; record it on the card.
- test-board-commit.sh passes unchanged (it uses CARD_LOCK_FILE).

**Reversibility.** Easy: one script, and lock files are not persisted state. Rollout hazard: during the root refresh, a card-lock already running from the old copy and a new one would not exclude each other. That needs an edit in flight at that very second. Mitigation: refresh the root at merge and tell the live lanes (the rule-change step).

**What already knows this.** The lock path and mechanism are held by tools/board/card-lock (one place). Read by board-commit.sh (exec card-lock), test-card-lock.sh, test-board-commit.sh (CARD_LOCK_FILE), and docs/knowledge-base.md line 51 (names `.git/nis-card.lock`: updated in this PR). Inherited rule: one lock board-wide, shared by main and every worktree (NIS-1, case 13). Kept. No other holder.

**Forest signals and grade.** tools/forest is not adopted in this repo. By hand: card-lock and its test have one commit (NIS-1), with no hotspot or coupling. CLEAN.

**Debt.** Removes some: about 25 lines of reclaim logic and a test hook go, and one deprecated dependency (shlock) is replaced by its named successor. Adds none.

**NOT DOING.**
- Linux portability (/usr/bin/lockf is BSD and macOS). If we do nothing: nothing changes, since card-lock already needs shlock, also BSD, and CI runs it on macOS.
- Naming the holder's pid in the BUSY message (a flock has no pid file). If we do nothing: the busy message says "busy" without a pid; the fix is to run it again, as today.
- Edits that skip card-lock (John's drag, a bare edit), as today.

**The way out.** Busy still refuses with 75 and "run it again". A crashed holder no longer strands anyone, because the kernel frees the lock.

**For the implementer.** Flagged path (a lost card edit). Never weaken case 10. The status passes through. Nothing runs on refusal. One lock for main and every worktree.

**Size band.** S (code under 100: about 15 lines added, about 30 removed). **Re-plan trigger:** about 200 code lines, or review round 3.

**Gate.** John's word before changing card-lock (AC #3). Counsel convened first (process tooling).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 John: "2. yes": NIS-36 goes ahead of NIS-33 in the Platform queue (ordinal 3300, top). Next holder: start here.

2026-12-05 13:08 ET, plan premises prototyped (scratch, no repo change), each on its own lock file:
- fd form: while A holds (exec 9>>f; lockf -s -t 0 9), another lockf -t 0 gets 75; after A exits, 0.
- A SIGKILLed holder whose child ran with 9>&-: next lockf -t 1 gets 0 (no stale lock).
- A background child started with 9>&-: lock free after the holder exits (0). WITHOUT 9>&-: still held (75). So the guard is real: an inheriting child keeps the board lock. A first, tainted run showed exactly this (an orphan sleep held fd 9).
- A directory at the lock path: exec 9>> fails (rc 1), so card-lock maps it to exit 2.
Next: /nis-counsel on the plan, then John's word (AC #3).
<!-- SECTION:NOTES:END -->
