# NIS-36 counsel: Architect (plan mode)

Inputs: card at 7dcb7e1, code at b30eb01, Investigator's report (its corrections taken as fact: shlock
DOES reclaim a dead-pid or empty file after about 1 s; a directory gives 75 today, not 2; case 10 today
writes a dead pid and SIGKILLs nothing; the rulesets are already active, so the flake blocks merges now).

## Read

No seam is crossed (no contract, event, database or payment file); no ADR applies; Azure (ADR-006) does
not apply, because card-lock is developer tooling on John's Mac and the macOS CI runner, never in the
Azure build. Lane: `tools/` is Platform's (lanes.md line 13). Right home, right lane.

**Challenge the frame.** I tried three other shapes.
1. *Patch the reclaim (plan options 2 and 3).* Still pid files and check-then-act; and the Investigator
   shows shlock itself is a second reclaim path, so there are two reclaimers today, not one. Patching
   one leaves the other. Rejected.
2. *A Python `fcntl.flock` wrapper*, matching `tools/lanes/lanes.py` lines 153-165 (the roster lock,
   ported from the same Stocker source, already a kernel flock on a persistent file). It would run on
   Linux too. But it adds a language to a bash tool for portability the plan rightly puts in NOT DOING
   (CI is macOS; shlock is BSD already). Rejected, but it is evidence FOR the plan: after this card both
   locks in the repo use the same idiom (flock, persistent file, kernel release), where today they use
   two.
3. *Upstream first*: card-lock is a declared fork (dev-practices.json notes: "a known fork until
   dev-practices takes it", inventory #5), and Stocker TASK-889 very likely has the same window (the
   code is a port; UNCHECKED, Stocker's copy is not on this machine). Fixing it only here widens the
   fork. But NIS-36 cannot wait on another repo with the required `tools` check flaking today.

**The frame holds**: replace the mechanism (lockf fd form), do not patch it. The plan deletes a
mechanism instead of adding one, which is the direction counsel prefers.

**One home per fact.** The lock path stays decided in card-lock alone. Readers to update in this PR:
card-lock's header (lines 14-20, the pid-file design), `docs/knowledge-base.md` line 51, and
`.github/workflows/ci.yml` line 61 (the plan misses this one: it says the tools job is macOS "because
... BSD shlock(1)"; make it lockf(1)). Exit 75 stays the busy code, so `nis-implement` SKILL line 45 and
board-commit.sh line 28 stay true. Grade: one holder, no coupling or recurrence signal: **CLEAN**.

## Findings (ranked, at most three)

1. **lockf's file form unlinks the lock file, which splits the lock** (Investigator: `lockf f cmd`
   without `-k` deletes `f`; a later opener gets a new inode and a second, separate lock). The plan's
   case 13 probe ("`lockf -t 0` returning 75") is file form: on 75 it keeps the file, but the day it
   returns 0 it deletes the board's lock file. Fix in the card: every probe in the tests uses `-k` or
   the fd form, and card-lock's header says in one line "never take this lock with lockf's file form
   without -k: it unlinks the file". Cost: two lines. If we do nothing: a test or a hand-run probe can
   silently give the board two locks, the exact bug this card fixes.
2. **Record the fork's divergence, do not leave it implicit.** Add one sentence to the dev-practices
   fork note (or the card's notes for the next dev-practices sync) that NIS-36 replaced the pid-file
   design with lockf, and that Stocker's TASK-889 copy probably has the same two-holder window. Tell
   John in the synthesis; he owns Stocker. Not a card here. If we do nothing: when dev-practices takes
   card-lock it may take Stocker's broken version and dp-sync overwrites this fix.
3. **State the behaviour changes as changes, not "kept".** A directory at the lock path moves 75 to 2
   (Investigator #10); cases 2 and 3 assert the lock file is gone after release, which is no longer
   true (the file persists by design); case 10's setup becomes a real SIGKILLed holder. Each goes in
   the plan as a named change with its reason. The directory change is fine architecturally (2 already
   means "cannot take the lock at all"; board-commit passes it through as its own 2). The rename to
   `nis-card.flock` is right and needed: under the old name, an old shlock card-lock would see the
   empty persistent file as invalid after about 1 s, take it, and rm it on exit, splitting the lock.
   The stale `.git/nis-card.lock` left behind is harmless; deleting it is optional.

Not mine to judge (Risk's seat): retiring cases 9 and 11 is a safety split; the property moves to the
kernel and the new deterministic case covers the steal.

## Smallest right version

The plan as written plus findings 1 and 3 (a few lines) and the ci.yml comment. About the planned S
band (+15/-30 code lines, tests extra). Finding 2 is one note, no code.

## Slope

Good: removes a mechanism, a test hook and a deprecated dependency; converges with lanes.py's lock
idiom; adds no new concern. A senior developer racing to the deadline would do exactly this, because the
flake blocks every lane's merge today.

## Recommendation

Proceed with option 1 (lockf fd form), with findings 1 to 3 folded into the plan before John's word on
AC #3.

## What would change my mind

- The fd form of lockf missing or behaving differently on the CI runner (macos-26-arm64, 26.7.2;
  Investigator #8 UNCHECKABLE locally): then a Python fcntl wrapper (shape 2) is the fallback, not a
  patched reclaim.
- Stocker or dev-practices already holding a fixed card-lock: then port that, to close the fork rather
  than widen it.
