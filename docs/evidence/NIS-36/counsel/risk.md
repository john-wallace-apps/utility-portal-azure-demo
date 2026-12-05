# NIS-36 counsel: Risk steward (plan mode)

## My read

**Never-exempt class: not touched.** No secret, auth, payment or customer data. `tools/board/**` is not in the
flagged-paths table (`card-review.md` §1); the card flags itself because a lost card note is the harm. That harm
is real but **recoverable**: the board is in git, a lost note can be written again, and every edit is followed
by a verified board commit. Nothing here is irreversible. So: rigour where it is cheap, no extra gates.

**The switch to flock is the right call on risk grounds.** The Investigator found (claim 5) that the plan's
premise is wrong in the other direction: macOS shlock DOES remove a dead-pid lock after about 1 s. So today
there are two reclaim paths (card-lock's mv/ln and shlock's own unlink), and Option 2 (a guard lock) would
keep the second one. Option 3 narrows a check-then-remove race without closing it. Option 1 removes every
reclaim path; the kernel does the work. I back Option 1.

## How the new design can MALFUNCTION (step by step)

1. **Two inodes = two holders.** A flock lives on an inode, not on a path. If anything unlinks
   `nis-card.flock` while A holds it, B's `exec 9>>` creates a new file and its lockf succeeds at once:
   A and B both hold, which is today's bug again. Who could unlink it: (a) **lockf's file form without `-k`**,
   which deletes the file after the command (Investigator, measured). The plan's case 13 checks the lock with
   `lockf -t 0 <file>`. On a free lock that call takes the lock, then unlinks the file. A person checking "is
   the board locked?" by hand would do the same. (b) A human or an agent `rm`-ing "the stale lock",
   out of habit from the shlock era. This is the one mechanism that brings the bug back.
2. **Opening the lock fails, and the command still runs.** `exec 9>>` on a directory returns 1 and the script
   carries on (Investigator, claim 9). If card-lock then checks only for 75, any other lockf status (bad fd,
   EX_USAGE, a lockf that does not support the fd form on the CI image: claim 8, uncheckable here) falls
   through and runs the edit with no lock. It must fail closed: **open fails, or lockf gives anything other
   than 0 or 75, means exit 2, nothing run.**
3. **Rollout.** For the length of the root refresh, an old card-lock (shlock on `nis-card.lock`) and a new
   one (flock on `nis-card.flock`) do not exclude each other. The skills say `cd <root> && tools/board/card-lock`,
   so only the root copy matters. The window lasts as long as the root is stale, plus any lane that
   runs a worktree's old copy. The plan's mitigation is enough: refresh the root at merge, and tell the live
   lanes even though `tools/board` is outside `.claude/**`.
4. **card-lock killed alone (SIGKILL) while its command runs.** With `9>&-` the command keeps going without
   the lock. This is the same as today (a dead pid can be reclaimed). Inheriting fd 9 would hold the lock
   for the command, but then a detached `git gc --auto` from board-commit could keep it for its whole run
   (prototype: an orphan held it). That costs availability only (BUSY, run again), not data. Either choice is
   acceptable. `9>&-` keeps today's semantics, so I accept it.

## Retiring cases 9 and 11 (safety split check)

- Case 9 (put-back): its incident is the mv/ln window, and that code is deleted. Retiring it is fine.
- Case 11 (never release another's lock): **the incident can still happen**, by unlinking the file
  (mechanism 1). Do not retire it bare. Replace it with: "after release, and after a SIGKILLed holder, the
  lock file still exists with the same inode". Cases 2 and 3 currently assert the file is GONE
  (Investigator, claim 13). Flip them to assert it persists. Do not just drop the assertion.

## Smallest right version (ranked changes, all in the plan's S band, about 10 lines)

1. **Fail closed** on a failed open and on any lockf status other than 0 or 75. Add a case for it (the
   directory case already exercises the open; add one with a stub `lockf` on PATH that exits 64). Prove it by
   deletion.
2. **Never unlink the lock.** Replace case 11 with the inode-persistence assertion, and flip cases 2 and 3.
   Every lockf call in tests and docs uses the fd form or `-k` (case 13 included). Add one line in card-lock's
   header and the knowledge base: "never delete nis-card.flock while anyone may hold it; a crashed holder
   frees it by itself".
3. Fix the facts the Investigator corrected before building: the directory case changes from 75 to 2 (this
   is a deliberate change, so say so); case 10 needs a new stale setup (a SIGKILLed holder, as planned), not
   "stays"; test-board-commit.sh passes because it does not depend on the file name, not because of
   CARD_LOCK_FILE; `.github/workflows/ci.yml` line 61 comment names shlock.

**Ceremony check.** None to add. Counsel was optional for an S card (Investigator, claim 18). The three
deletion proofs and the 50-run loop (about 18 min, can run in the background) are cheap and proportionate.
John's word (AC #3) stays because he asked for it. No new approval or state is warranted.

**Slope.** Good: about 25 lines of reclaim logic and a test hook go, and one deprecated dependency goes.
The concern keeps a single home, card-lock.

**Recommendation.** Go with Option 1, plus changes 1 and 2 above. No never-exempt finding goes to John.

**What would change my mind.** If CI's macOS image lacks lockf's fd form, the fallback is the file form
with `-k`, and then the "never unlink" rule carries all the weight. If a real flow is shown to SIGKILL
card-lock alone mid-edit, I would prefer inheriting fd 9 over `9>&-`.
