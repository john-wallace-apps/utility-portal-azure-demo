---
id: NIS-36
title: >-
  card-lock: put-back window lets two holders in after a stale-lock reclaim (CI
  flake, test case 10)
status: Done
assignee:
  - platform
created_date: '2026-12-05 17:05'
updated_date: '2026-12-05 18:23'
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
- [x] #1 A deterministic test reproduces two holders after a stale reclaim, and fails without the fix
- [x] #2 Case 10 passes 50 consecutive local runs and in CI
- [x] #3 John's word recorded before card-lock changes (NIS-1 mechanism)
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

## Senior Counsel — plan (2026-12-05)
**Seats:** Investigator, then the core four (User advocate, Risk steward, Architect, Pragmatist). No situational seat: no Azure, auth, secrets or customer data. Inputs: the card at board commit 7dcb7e1, the code at b30eb01. Reports: docs/evidence/NIS-36/counsel/ (they ride in the PR). Calibration: counsel.md does not trigger on an S card or on tools/; convened because the card said "Counsel: yes".
**Facts that changed the plan (Investigator):**
- shlock DOES remove a dead-pid or empty lock after about 1 s ("lock is invalid, removing"). My "never removes" was wrong, so there are two reclaim paths today.
- A directory at the lock path is exit 75 today, not 2. The new exit 2 is a deliberate change.
- test-board-commit.sh unsets CARD_LOCK_FILE; it is unaffected because it never names the lock file.
- The rulesets are already live, so the flake can block merges now.
- Case 10 plants a dead pid today; it needs a real SIGKILLed holder.
- Cases 2 and 3 assert the lock file is gone after release.
- Docs the plan missed: the ci.yml line-61 comment, card-lock's header, and nis-implement's busy text (unchanged, exit 75 kept).
**Agreement (all four):** Option 1, lockf in fd form. It removes BOTH reclaim paths; options 2 and 3 leave shlock's own reclaim or only narrow the window. S band holds. The slope is downhill: a mechanism, a test hook and a deprecated dependency go, nothing is added. tools/lanes/lanes.py already locks the roster with a kernel flock on a persistent file, so both locks will match (Architect).
**New failure modes named, and folded in:**
1. Deleting the lock file splits the lock: flock binds the inode. A `lockf <file> cmd` without -k deletes the file, and so does a habitual `rm` of a stale lock. Every test probe and doc uses the fd form or -k. card-lock's header and the knowledge base say: never delete nis-card.flock; a crashed holder frees it by itself. (Architect, Risk, Pragmatist)
2. Fail closed: a failed open, or any lockf status other than 0 or 75, exits 2 and runs nothing. Tested with a stub lockf exiting 64; the guard is proven by deletion. (Risk)
**Safety split for John (retired tests):** Case 9 (put-back) is retired: its code is deleted. Case 11 (never release another's lock) is REPLACED, not retired, by: after release and after a SIGKILLed holder, the lock file still exists with the same inode. Cases 2 and 3 are flipped to assert the file persists. (Risk; the others defer to it)
**Amended test list:**
- The deterministic two-holder scenario is evidence: the new suite fails against main's card-lock and passes on the new one. The permanent suite keeps "C never enters while A holds" through the overlap detector.
- Case 10: same 6 waiters, same assertion, stale holder = SIGKILLed card-lock.
- Fail-closed case. Background-child case (guards 9>&-). Case 11 replacement. Cases 2/3 flipped. Directory: exit 2.
- Test estimate up to about 60 added and 40 removed.
**Dropped:** deleting the old .git/nis-card.lock (Pragmatist: leave it; it is inert. If we do nothing: one unused file). Porting to Stocker (out of lane).
**Kept as recorded GAPs:**
- The dev-practices.json fork note gets one line: NIS-36 replaced the pid-file design; Stocker TASK-889's copy may have the same window (unchecked, not on this machine). If we do nothing: a dp-sync could bring the race back. Done in this PR; flagged to John, who owns Stocker.
- Time-box about 2 h. If CI's macOS image lacks lockf's fd form, stop and ask John (fallback: lockf -k file form). (User advocate)
**Mechanism:** none needed.
changed: two reclaim paths, not one; fail-closed and never-delete guards added; case 11 replaced rather than retired; exit 2 for a directory stated as a change.
became: Option 1 with the amendments above.
counsel paid: yes. Without it the build would have shipped a case-13 probe that deletes the board lock, and an unlocked-run path on an unexpected lockf status.
Next: John's word on AC #3 (change card-lock) and on the case 9/11 split.

2026-12-05 12:36 ET, correction: the times in my earlier notes were guessed, not read from date. From the board commits: plan 12:2x (not 12:58), seam-note batch and prototype note about 12:30 (not 13:05/13:08), counsel synthesis 12:36. Times from `date` only from here on.

2026-12-05 12:45 ET: a second flake, reported by Data (nisource-interview-d4). CI run 47549260301 (17:41:47Z) on PR #8 (NIS-6, which touches nothing under tools/): "FAIL main and worktree: notes lost (5 of 6)", case 13. Data re-ran the job.
Case 13 starts with NO stale lock, so the put-back window needs a reclaim to begin with. Most likely, then, the liveness check misread a LIVE holder: holder_alive = kill -0 plus a ps|grep for card-lock, a false negative under CI load. card-lock then renames the live lock aside, finds the same pid, and removes it: a steal. Not reproduced; inference from the code. The lockf design has no liveness check and no reclaim, so it removes this path too. AC #2 widens: the whole suite, not only case 10, passes 50 consecutive local runs and in CI.

2026-12-05 12:45 ET, John (verbatim): "1. yes. Does this change need to be reported to the Shoebox (shoebox-11) or to Stocker (kassandra-v2-76)? 2. yes 3. yes, although discuss that first with the Shoebox and Stocker agents listed above"
- 1 = change card-lock to lockf as amended (AC #3 met).
- 2 = retire case 9, replace case 11.
- 3 = the dev-practices.json fork-note line, after discussing it with Shoebox (shoebox-11) and Stocker (kassandra-v2-76). Messaging both now.

2026-12-05 12:53 ET: built; PR #10 at 8afcc06; reviewer round 1 running; CI running; 50-run loop running in the background.
- AC #1: the new suite FAILS against main's card-lock (case 7 "two holders: C ran 'WHILE' A held") and PASSES on the new one (18 checks). test-board-commit.sh PASS.
- Guards proven by deletion (outputs in docs/evidence/NIS-36/guard-proofs/): without 9>&- case 15 fails; without the fail-closed branch case 14 fails; with the lock outside the common dir case 13 fails; without lockf 7 cases fail.
- Driven on the real common dir: probe 75 while held, 0 after; a concurrent editor gets BUSY with 75.
- Stocker (kassandra-v2-76) confirmed the same window in its card-lock and commit-lock.sh, carded as Stocker TASK-1299; its fork-note wording is used verbatim. Shoebox (shoebox-11) runs no card-lock; nothing to do there. Both said not upstream: card-lock is not a dev-practices tool.
- Size: S, 39 code / 26 comment / 123 test.

## Review dispositions — round 1 (b30eb01..8afcc06)
Reviewer: the `reviewer` agent type (loaded in this session).
- F1 CI and CodeQL never ran: the PR conflicted with main in docs/journal.md: FIXED. Merged main and kept both journal sides (278b5b2); both suites pass locally. CI runs on 278b5b2.
- F2 SIGTERM to card-lock alone freed the lock while its edit ran (the INT/TERM trap had been dropped): FIXED in 5fa1363. Reproduced first ("second-ran" before "first-done"). New case 16 failed before the fix (rc 143, "TERM freed the lock mid-edit"; that failure is also its deletion proof) and passes after it (exit 130). `trap 'exit 130' INT TERM HUP`. Header and knowledge base: a SIGKILLed wrapper still frees the lock mid-edit, so kill the process group.
- F3 Rollout: old copies in pre-NIS-36 worktrees use shlock on nis-card.lock and do not exclude the new flock, for hours, not seconds: DEFER, folded into the merge notice. Every lane is told to run card-lock and board-commit only by the refreshed ROOT checkout's path, never a worktree copy, and to rebase open worktrees. If we do nothing: a lost note is possible while any lane edits through an old worktree copy.
- F4 knowledge-base line 75 still said "BSD shlock": FIXED in 5fa1363 (touched anyway).
- Inner nit 3 (case 7's dead hook and shim): DROPPED. The reviewer's reason: kept on purpose as the black-box proof that fails on main's card-lock (AC #1), and the comment says so.
- Inner nits 4 and 5: DROPPED. Nit 4 is covered by F2's doc line; nit 5 is evidence, not executed.
- Evidence note: the first 50-run loop was tainted (I edited the test file mid-loop and bash reads scripts incrementally). Runs 1-38 passed; 39 and 40 were invalid. Stopped; re-running 50 on a frozen copy of 278b5b2.
- CodeQL: not run on 8afcc06 (no analysis); read on 278b5b2 before merge.
- examined (the reviewer's list): the card; code-review.md; card-review.md; reviewer.md; nis-implement §3; card-lock (full and diff); test-card-lock.sh (full); the diffs of the knowledge base, journal, ci.yml and dev-practices.json; repro.sh and bin/ln; guard-proofs/no-fd-close.out; the PR body. Commands: both suites; a 25-run loop (25/0); git grep; gh api (alerts, analyses, check-runs, runs, pull); git merge-tree; man lockf; /code-review high.

## Review dispositions — round 2 (8afcc06..278b5b2)
Clean round: no FIX NOW. Round 1's fixes verified: F1 (CI run 47551661663 on 278b5b2, all five checks green, MERGEABLE/CLEAN); F2 (trap deletion fails case 16); F4.
- F3 (round 1, rollout): GAP. If we do nothing: a lost note is possible while any lane edits through a pre-NIS-36 worktree copy. Mitigation: the merge notice tells every lane to use the root checkout's path only and to rebase open worktrees.
- R2-1 Case 16 uses a fixed 0.4 s sleep before the TERM: GAP. If we do nothing: case 16 may flake on a very slow runner (startup about 10 ms; 25/25 locally, green in CI). Fix then: poll for a "started" marker.
- R2-2 A TERMed card-lock exits 130 even after a successful edit; the header says "the command's own status": GAP. If we do nothing: a caller that TERMs card-lock alone, stays alive and retries may append a note twice (duplicated, never lost). Fix then: `trap ':' INT TERM HUP` (the reviewer showed the lock still holds and the status passes through), plus flip case 16's rc assertion.
- R2-3 Case 16 does not assert the second editor ran; INT and HUP are untested: DROPPED. The reviewer's reason: case 15 guards a leaked fd, and INT and HUP share the trap line.
- R2-4 The knowledge base's "kill the whole process group" swaps risks (a SIGKILLed backlog mid-write): GAP. If we do nothing: an agent that SIGKILLs the group can truncate a card (recoverable from git). Reword with R2-2.
- R2-5 Case numbering out of order: DROPPED (style).
- Guard proofs re-run on post-fix code at 278b5b2 (docs: scratch proofs2): no 9>&- fails 4 (incl. the background-child case); fail-open fails case 14; the lock outside the common dir fails case 13; no trap fails case 16.
- CodeQL: 0 open alerts on refs/pull/10/merge (java-kotlin 0, javascript-typescript 0, merge b5ceea80).
- examined (the reviewer's list): the card; reviewer.md; code-review.md; card-review.md; nis-implement §3; card-lock and test-card-lock.sh (full); the knowledge-base and journal diffs; the board-commit.sh call site. Commands: gh pr view; git log --graph and diff stats; git grep; both suites; a 25-run loop (25/0); trap-deletion and no-op-trap checks in a scratch clone; gh api (alerts, analyses, run head_sha, merge parents); gh run view --log (tools job); /code-review high.

2026-12-05 13:23 ET, DONE: PR #10 squash-merged as e313f54 (--match-head-commit 278b5b2).
Shipped: card-lock takes a kernel flock via lockf on fd 9 (nis-card.flock in the git common dir); the command runs with 9>&-; trap INT/TERM/HUP holds the lock until the edit ends; fail closed (2) on an unopenable path or an unexpected lockf status. No pid files, no reclaim. Tests: 19 checks, including the deterministic two-holder case (fails on the old card-lock), a killed holder, inode kept, fail closed, background child, TERM. Case 9 retired and case 11 replaced (John "2. yes").
AC #1: case 7 fails on the old card-lock, passes on the new. AC #2: 50/50 locally on a frozen 278b5b2; CI 47551661663 green. AC #3: John "1. yes".
Size: planned S -> actual 40 code / 29 comment / 132 test (plus evidence and counsel reports, not banded).
Review: 2 rounds (r1: F1 conflict and F2 TERM, both FIXED; r2 clean). GAPs: rollout via old worktree copies; case 16's fixed sleep; exit 130 after a TERMed successful edit; the knowledge base's kill advice.
Stocker carded the same window as Stocker TASK-1299; Shoebox is unaffected. The first card using the new lock is this Done edit, from the refreshed root.
<!-- SECTION:NOTES:END -->
