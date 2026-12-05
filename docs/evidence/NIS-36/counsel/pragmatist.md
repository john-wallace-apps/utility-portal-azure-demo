# NIS-36 counsel: Pragmatist (plan mode)

## My read

Build this plan, today. The Investigator found that the `main-merge-gate` ruleset is already active with `tools` as a required check (row 15), so this flake can block every lane's merge right now, not "once the rulesets are applied". That makes the card urgent. It fits Saturday, the foundation day. Of the options, lockf is the smallest that is actually right. It takes card-lock from about 67 lines to about 45, it deletes a mechanism rather than adding one, and it closes the whole class of stale-lock problems. Option 2 (a guard lock) adds code and moves the stale-lock problem down one level. Option 3 narrows the window but does not close it. Taking either to save effort would be false economy.

## Smallest version that is right (rough size)

- card-lock: about 15 lines added, about 30 removed, plus a rewritten header. One line in the `ci.yml` comment (line 61, which names shlock), and line 51 of the knowledge base.
- Tests: the honest size is bigger than the plan says. Unlisted work the Investigator found: cases 2 and 3 assert the lock file is gone after release, but under flock it persists (row 13), so those assertions change. Case 10's setup must change from a dead-pid file to a SIGKILLed holder (row 12). Expect about 40 test lines removed and about 60 added. That still keeps code under 100 lines and the whole diff well under the re-plan trigger of about 200 lines. **Where it will grow:** the deterministic two-holder case. Its CARD_LOCK_TEST_RACE hook and the `ln` shim mean nothing once the new code is in. Do not carry that harness in the permanent suite. Instead, record the before/after run (new test file against main's card-lock: FAIL; against the new code: pass) as evidence. The permanent case is "C never enters while A holds", checked by the overlap detector. That meets AC #1 without keeping a test aimed at a mechanism that no longer exists.
- Keep: the overlap detector (a few lines, and it makes cases 2, 10 and 13 catch two holders directly), the background-child case for `9>&-` (the prototype showed the hazard is real: a detached child would hold the board lock), and the deletion proofs. These are on a flagged path, so they cannot be cut.
- AC #2's 50 runs take about 18 minutes of wall-clock time (row 19). Run them in the background; they cost no attention.

## Trims and deferrals

1. **Old `.git/nis-card.lock` left behind.** Defer. If we do nothing: one inert file sits in the common dir.
2. **Stocker's upstream copy may have the same window.** This is a fork, inventory #5. Write one line in the PR Notes; build nothing. If we do nothing: dev-practices takes over card-lock later without knowing about this fix.
3. **Directory at the lock path: exit 75 changes to 2.** This is a change, not "kept" (row 10). Accept it, since a fast fail is better, but word the plan honestly. Spend no more time on it.

## Slope

Clean. The card removes a mechanism, a test hook and a deprecated dependency, and adds nothing that needs a new home. Retiring cases 9 and 11 is a safety split, so the synthesis flags it to John. The incidents behind them were Stocker's review r1 F1 (the double reclaim) and the pid-checked release. Neither can happen any more: there is no pid file, no rename and no `rm` of the lock left, and the kernel holds and frees the lock.

## Recommendation, ranked

1. Approve the lockf plan with three wording fixes: case 10's new setup, the directory case now exiting 2, and the extra changes to cases 2 and 3. Raise the test-line estimate to match.
2. **The one trap that could cost a day:** a file-form `lockf <path> cmd` without `-k` UNLINKS the lock file when it gets the lock (Investigator, measured). If case 13's check, or anyone working by hand, runs it while the lock is free, the next opener gets a new inode and a second, separate lock. Use only the fd form, or `-k`, everywhere, and say so in "For the implementer". Rollout follows the same logic: the skills run card-lock from `<root>`, so refreshing the root at merge is the switch-over. Any agent running a stale worktree copy would take the old shlock file, so mention that in the rule-change notice.
3. Calibration only, no loop: counsel.md says "Not on S cards", and `tools/board/**` is not on its convening list (row 18). Counsel on this card was optional. Next time, a tools card of size S goes straight to John's word.

## What would change my mind

If the CI runner (macOS 26.7.2) lacks lockf's fd form (row 8, not checkable locally), push a single fd-form probe step through CI before building the rest. If it fails, option 2 with a manual cleanup step becomes the fallback. I would also change my view if the test rework passes about 150 lines: then the re-plan trigger is near, and I would cut the background-child case back to just its deletion proof.
