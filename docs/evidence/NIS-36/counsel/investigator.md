# NIS-36 counsel: Investigator (facts only)

Inputs: card at 7dcb7e1; code at b30eb01 (`git diff b30eb01 origin/main -- tools .github docs/knowledge-base.md`: empty, so the code is the same on today's main). Local machine: macOS 26.5.2, /bin/bash 3.2.57.

## Claims checked

| # | Claim (card or plan) | Verdict | Evidence |
|---|---|---|---|
| 1 | CI run 47545102627, `tools`, macOS, PR #6 (NIS-4), ~16:59Z, `FAIL stale race: only 5 of 6 survive` | CONFIRMED (attempt 1) | `gh api .../runs/47545102627/attempts/1/jobs`: tools failure on macos-latest; job log line 332 `16:59:24Z FAIL stale race: only 5 of 6 survive`. The run now reads `success` (attempt 2, the re-run). Runner: image macos-26-arm64 20261130.0538.1, macOS 26.7.2. |
| 2 | NIS-1 recorded one flake in 15 local runs, no FAIL line | CONFIRMED | NIS-1 card line 171: "flaked once in 15 runs after the merge (case not captured...)". |
| 3 | Lock path is empty between `mv` (line 50) and `ln` (line 56) | CONFIRMED | `git show b30eb01:tools/board/card-lock`: lines 50 and 56 as stated. |
| 4 | Reproduced 3/3; control 2/2 C-after-A | CONFIRMED (re-run here) | `repro.sh` against card-lock twice: `C-WHILE-A-HELD` x2; `control.sh`: `C-after-A`. |
| 5 | "macOS shlock never removes an existing lock, even one naming a dead pid ... shlock's own unlink is not a second race" | WRONG | `shlock -d` on a dead-pid file: tries 1-2 refuse with "lock time changed"; try 3 (~1 s later) prints "lock is invalid, removing / got lock", file now holds the new pid. An empty file is likewise taken after ~1 s. The refusal holds only while the file's mtime is in the current second. The man page says the same: "If invalid, shlock will remove the lock file, and create a new one." So today shlock itself is a second reclaim path (case 10 waiters spin past 1 s). |
| 6 | lockf is the successor shlock's man page names | CONFIRMED | `man shlock`: "The shlock command is deprecated, and lockf(1) should be used instead." |
| 7 | lockf fd form `lockf [-s] [-t seconds] fd`; never breaks a held lock; busy = 75 | CONFIRMED locally | `man lockf` (macOS 26.5, dated Nov 25 2023): synopsis, "-k is implied when a file descriptor is in use", "In no event will lockf break a lock that is held by another process", EX_TEMPFAIL. Measured: fd-form and file-form `-t 0` while held both return 75. |
| 8 | fd form present on the CI runner | UNCHECKABLE here | Not run on macos-26-arm64 (26.7.2); only a CI run of the new suite shows it. |
| 9 | A directory at the lock path: `exec 9>>` fails rc 1, script goes on | CONFIRMED | `bash -c 'exec 9>>d; echo $?'` prints "Is a directory", then `rc=1`; the shell does not exit (bash 3.2, non-POSIX mode). |
| 10 | Exit 2 "kept" for a lock path that is a directory | WRONG | Today a directory gives 75 at the deadline (case 12 line 97 asserts 75; run on main: "an unusable lock refuses at the deadline (75)"). The plan changes it to 2. |
| 11 | test-board-commit.sh "passes unchanged (it uses CARD_LOCK_FILE)" | WRONG (the reason) | Line 9 `unset CARD_LOCK_FILE`; it copies card-lock into a temp clone and uses the default common-dir path. It names no lock file (`grep nis-card`: none), so it does not depend on the file name. |
| 12 | Case 10 "stays": a SIGKILLed holder plus 6 waiters | STALE (description) | Today case 10 (lines 82-86) writes a dead pid into the lock file; nothing is SIGKILLed. That setup has no meaning under flock, so case 10's setup changes. |
| 13 | Cases the plan does not list | FACT | Cases 2 and 3 assert the lock file is GONE after release (lines 36, 41: `[ ! -e "$L" ]`). In fd form the file persists (-k implied; measured). |
| 14 | card-lock and its test have one commit (NIS-1) | CONFIRMED | `git log -- tools/board/card-lock tools/board/test-card-lock.sh`: only 997f2b1 (NIS-1, #1). |
| 15 | "once the rulesets are applied" the flake blocks every lane | STALE | `gh api .../rulesets`: main-history and main-merge-gate are `active`; required checks are services, portal, **tools**, and the two CodeQL analyses. The flake blocks merges today. |
| 16 | Knowledge base line 51 names `.git/nis-card.lock` | CONFIRMED | `grep -n nis-card.lock docs/knowledge-base.md`: 51. |
| 17 | John: "2. yes" (NIS-36 before NIS-33); AC #3 is John's word before card-lock changes | CONFIRMED as recorded | Card notes, 2026-12-05; handoff HANDOFF-2026-12-05-platform-f4.md lines 14 and 32. The nearest John quote on NIS-1 (line 145) is "If round 4 still finds a problem in this mechanism, stop and tell me" (board-commit round 4). |
| 18 | Counsel: yes (process tooling) | FACT | counsel.md "When it is convened" lists contracts, M+, seams, `.claude/**` / `docs/process/**`, and the design docs, then "Not on S cards". `tools/board/**` is not on the list; the card is size S. |
| 19 | Time for AC #2 | FACT | One suite run on main took 21.8 s, so 50 runs take about 18 minutes. |

## What the plan leaves out (facts)

- **Lock-file references the plan does not list:** `.github/workflows/ci.yml` line 61 (comment: the tools job is macOS "because ... use BSD shlock(1)"); card-lock's own header (lines 14-20, pid-file design). The rest are history and need no update: NIS-1 and NIS-3 cards, docs/journal.md, docs/evidence/NIS-3/counsel/*, the two Platform handoffs.
- **Other callers of card-lock:** board-commit.sh line 38 (`exec card-lock board-commit.sh --locked`, runs git fetch, pull and push under the lock); `dev-practices.json` `config.review.create` = `tools/board/card-lock backlog task create`; `.claude/skills/nis-implement/SKILL.md` line 45 (busy, exit 75).
- **Where the design lives:** card-lock is not a synced shared file. dev-practices.json notes: ported "from Stocker main 244d8f2ba ... not yet in dev-practices (inventory #5): a known fork until dev-practices takes it". Stocker's copy (TASK-889) was not found on this machine, so whether it has the same window is UNCHECKED.
- **lockf file form unlinks:** `lockf f cmd` without `-k` deletes `f` after the command (measured: the file is gone after a free `lockf -t 0 f true`; it is kept after a 75). A file-form call on the board lock path, for example in a test or by hand, would unlink it, and a later opener would get a new inode and a second, separate lock.
- **Lock lifetime:** with `9>&-` the lock lasts as long as the card-lock shell. If card-lock is killed, the command keeps running without the lock. Today the same is true: a killed card-lock's pid is dead, so the lock is reclaimable while its command runs.
- **Old lock file:** `.git/nis-card.lock` from shlock would stay in the common dir after the switch.
- **Inherited rules it obeys:** one lock for the whole board, shared by main and every worktree (NIS-1, case 13; reason: board edits rewrite whole files). Never weaken case 10 (card). Prove each guard by deletion (CLAUDE.md, flagged paths). Rule-change notice to live lanes on `.claude/**` / `docs/process/**`: tools/board is outside both.
- **Forest:** not adopted (dev-practices.json notes). Open cards touching tools/board: only NIS-36 (`grep -l 'card-lock\|tools/board' backlog/tasks/*.md`, non-Done: NIS-36 alone).
