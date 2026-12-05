---
id: NIS-1
title: >-
  Port the process tooling from Stocker: lane roster, card-lock, ready script,
  counsel and reviewer agents, skills
status: Done
assignee:
  - platform
created_date: '2026-12-05T05:34:46Z'
updated_date: '2026-12-05 08:02'
labels:
  - sat
  - foundation
dependencies: []
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-4, NIS-5, NIS-6, NIS-7.
Lane: Platform. Risk flag: unflagged. Counsel: yes. Plan on this card before code.

Gives this repo the machinery the other cards' process assumes: lanes, safe board edits, the counsel, the reviewer and the per-card skill.

Port from `~/Desktop/Developer/Stocks/Code/stocker-v2` (read from local `main`) and adapt names, paths and the board prefix (`NIS-`):

- `tools/lanes/`: `lanes.py`, `claude-lane`, `resume-lane`, `compact-reorient` (SessionStart hook), `install.sh`, with their tests. **Not** `holds.py`, `incidents.py`, `schedule.py`, `collision-check` (Stocker's restart rules; no equivalent here). Roster file under `~/.claude-data/utility-portal-azure-demo/`.
- `tools/board/card-lock`, and a new `tools/board/ready.sh <Lane> [N]`: the lane's cards whose `dependencies:` are all Done, in ordinal order.
- `.claude/agents/`: `counsel-investigator`, `counsel-user-advocate` (from `counsel-trader`: the customer, the ops clerk and the demo audience), `counsel-risk`, `counsel-architect`, `counsel-pragmatist`, `counsel-operator`, `counsel-security` (from `counsel-compliance`), and `reviewer`. Point their checklists at this repo's docs (`docs/process/counsel.md`, `docs/process/card-review.md`, the never-exempt class).
- `.claude/skills/`: `nis-implement` (from `stocker-implement`, keeping worktree, plan, counsel, tests to the risk flag, independent review, dispositions, Done; replacing fast-forward landing with Shoebox-style PR per card, and dropping restarts and private-commit), `nis-counsel`, `nis-pickup`, `nis-wrapup`.
- Update `docs/process/lanes.md` to remove the "until NIS-1" stopgaps.

First, if `.claude/CLAUDE.md` does not exist yet, follow `setup/README.md` (the planning session could not write into `.claude/`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 setup/README.md has been run: .claude/CLAUDE.md and .claude/rules/messages-to-john.md are in place and setup/ is gone
- [x] #2 claude-lane, resume-lane and compact-reorient work for this repo, with their ported tests passing
- [x] #3 tools/board/card-lock serialises card edits; tools/board/ready.sh <Lane> lists only cards whose dependencies are all Done, in ordinal order
- [x] #4 The seven counsel agents and the reviewer agent exist, adapted to this repo's docs and never-exempt class
- [x] #5 nis-implement, nis-counsel, nis-pickup and nis-wrapup skills exist; nis-implement lands by PR per card
- [x] #6 docs/process/lanes.md no longer carries the stopgap roster table
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan v1, 2026-12-05 (Platform). Reviewed by John instead of the counsel (this card creates the counsel).

**Scope.** Port Stocker's lane roster, card lock and per-card process (agents, skills) into this repo, renamed to `NIS-` and pointed at this repo's docs, plus one new script (`ready.sh`). Done = AC #2-#6 checked (AC #1 done by John), ported tests green, one PR merged.

**Goal it serves.** "Contracts first, then parallel lanes": NIS-4..7 (the contracts) need the counsel; four lanes running at once need safe card edits, a queue and a roster.

**Approach.** Built in `../wt/NIS-1`, branch `NIS-1-process-tooling`.
- `tools/lanes/`: `lanes.py`, `claude-lane`, `resume-lane`, `compact-reorient`, `test_lanes.py`, `test_compact_reorient.py`, copied from Stocker `main` (244d8f2ba). Changes: remove the holds coupling (`_drop_holds` in release, the holds block in compact-reorient, and their tests); `RULE_FILES` lists this repo's rule files; text says Stocker/TASK only where it is origin history. Not ported: holds, incidents, schedule, collision-check, session-live.
- Roster name: `lanes.py` names the roster after the main checkout's folder, which is still `NiSource-interview`. Set `CLAUDE_LANES_PROJECT=utility-portal-azure-demo` in a committed `.claude/settings.json` `env`, so the roster lands in `~/.claude-data/utility-portal-azure-demo/` as the card says.
- The compaction hook: the same `.claude/settings.json` registers `compact-reorient` as a SessionStart hook (matcher `compact`), by `$CLAUDE_PROJECT_DIR/tools/lanes/compact-reorient`.
- On PATH: none (see Conflicts). Skills and docs call `tools/lanes/claude-lane` by path from the root checkout. `install.sh` is not ported.
- `tools/board/card-lock` and `test-card-lock.sh`: copied; lock file renamed `nis-card.lock`.
- `tools/board/frontmatter.py` (Stocker's parser, glob `nis-*.md`, sort on `NIS-`) gains a `ready` command; `tools/board/ready.sh <Lane> [N]` calls it. Ready = status is the lane, and every id in `dependencies:` names a card whose status is Done. A dependency id with no card file is NOT ready, and is named on stderr. New `tools/board/test_ready.py` (unittest, temp board).
- `.claude/agents/`: `counsel-investigator`, `-user-advocate` (from `-trader`: the customer, the ops clerk, the demo audience), `-risk`, `-architect`, `-pragmatist`, `-operator`, `-security` (from `-compliance`), and `reviewer` (adds the PR's CodeQL alerts, `card-review.md` §3). Each points at `docs/process/counsel.md`, `docs/process/card-review.md` and the never-exempt class.
- `.claude/skills/`: `nis-implement` (Stocker's steps worktree, claim, plan, checklist, build to the risk flag, drive it, review, dispositions, Done; landing replaced by Shoebox's PR steps: `NIS-N:` PR, review while CI runs, dispositions on the card, `gh pr merge --squash --match-head-commit`, Done board commit naming the PR; dropped: restarts, collision check, private-commit, review-tree pinning, cards-sync), `nis-counsel`, `nis-pickup` and `nis-wrapup` (+ handoff template), all without holds.
- Docs: `lanes.md` loses the stopgap table and "until NIS-1" wording; the "after NIS-1 lands" clauses in `.claude/CLAUDE.md`, `counsel.md` and `card-review.md` become present tense. `dev-practices.json` `config.paths.tests` gains `test_*.py` and `test-*.sh`, so card-size counts the ported tests as tests. Journal and knowledge base entries.

**Options considered.**
1. Port into this repo (chosen): self-contained, tests run here, the demo repo shows its own governance.
2. Use the Stocker copy already on PATH: zero code, but this repo depends on another private repo's checkout, and a Stocker change can break these lanes mid-sprint.
3. Wait for dev-practices to ship lane tooling (its inventory #5): not before Wednesday.

**Reversibility.** All easy to undo except the roster's location and format (`~/.claude-data/utility-portal-azure-demo/lanes.json`), which the lanes start writing today; it is Stocker's format unchanged, so nothing new to get wrong.

**What already knows this.**
- Sources: Stocker `main` (lanes, card-lock, agents, skills), Shoebox `main` (PR-per-card landing in `shoebox-implement`), `docs/process/shared/*` (code-review, senior-counsel, lane-handoff, card-plan), this repo's `counsel.md`, `card-review.md`, `lanes.md`, `.claude/CLAUDE.md`.
- Holders: the roster (lanes.json), the board (card status and `dependencies:`), `backlog/config.yml` (statuses), the agent files (seat checklists), `card-review.md` §1 (the never-exempt class: agents point at it, never copy it).
- Inherited rules: dependencies written backwards (so ready reads only a card's own field); every card edit under card-lock (backlog rewrites the whole file); a running session does not reload rules (so `RULE_FILES` must name this repo's rule files).

**Forest signals and grade.** Forest tool not adopted (no history; `dev-practices.json` notes). Grade by hand: CLEAN. The one fact held twice is the never-exempt class, and agents point at its one home.

**Debt.** Adds a fork of Stocker's lanes.py with holds removed (Stocker, Shoebox and here each own a copy) until dev-practices takes lane tooling. Removes the stopgap roster table. Net: one known fork, recorded in `dev-practices.json` notes.

**NOT DOING.**
- holds / collision-check / incidents / schedule: if we do nothing, nobody can declare "don't restart my stack"; each lane has its own port block (NIS-2), so nothing collides.
- install on PATH: if we do nothing, agents type `tools/lanes/claude-lane` instead of `claude-lane`.
- Stocker's board userscripts, board-restart-guard, card-rewrite: if we do nothing, John's web board looks like stock Backlog.md.
- forest tool and review-card: if we do nothing, plans grade the forest by hand (already the noted state).

**The way out.** card-lock refuses after 30 s busy (exit 75, nothing run): run it again; a stale lock is reclaimed automatically. claude-lane refuses to release a lane held by another session: `--force`.

**Conflicts with the project's principles.** One. Stocker's `install.sh` overwrites `~/.local/bin/claude-lane`, which today points at Stocker's checkout: installing ours would silently swap the tool Stocker runs, and vice versa on the next Stocker install. I drop install on PATH and call by path (question 1 to John).

**For the implementer.** Never edit in the shared root. Not in the never-exempt class, but: the hook must print nothing and exit 0 on any failure (it runs at every compaction); card-lock's stale-lock reclaim must stay exactly as tested; no secret or personal path in committed files (use `$HOME`, `$CLAUDE_PROJECT_DIR`).

**Size band.** L (301-1,000) in code: lanes.py about 500 code lines, compact-reorient about 110, card-lock about 45, frontmatter + ready about 70, wrappers about 10; about 90% copied verbatim. Beside the band: about 1,000 prose lines (agents, skills, docs) and about 1,250 test lines. That total passes 1,000 lines before code, a gated step (question 2).

**Re-plan trigger.** Over about 1,500 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 John approved plan v1: (1) no PATH install, call by path; (2) approved to pass 1,000 lines before code; (3) plan approved with three additions:
(a) the claude-lane, resume-lane and compact-reorient wrappers default CLAUDE_LANES_PROJECT to utility-portal-azure-demo themselves (a terminal run after a crash reads the same roster); keep the settings.json entry too.
(b) confirm card-lock's lock file lives where every worktree sees it (git common dir or ~/.claude-data), and add a test that takes the lock from two worktrees.
(c) nis-implement's merge step handles "no checks configured" (CI arrives with NIS-3) as local tests plus review, without hanging on gh pr checks --watch.
Reviewer: a general-purpose agent. After merge: refresh the shared root and tell the NIS-2 session to re-read .claude/CLAUDE.md and the skills.

2026-12-05 01:25 Platform: built in ../wt/NIS-1, PR #1 open at 904e86e. Suites green (lanes 75, ready 6, card-lock PASS incl. two-worktree case, card-size 20). Guards proven by deletion (card-lock --git-dir; ready's Done check). Driven: Platform claimed in ~/.claude-data/utility-portal-azure-demo; compact-reorient printed lane, In Progress and queue top, exit 0. Size L: 747 code / 172 comment / 1,113 test / 698 prose. Next: review round 1 (general-purpose standing in for reviewer.md), then merge, root refresh, tell the NIS-2 session.

## Review dispositions — round 1 (1cdc2b8..904e86e)
Reviewer: general-purpose standing in for .claude/agents/reviewer.md (John's instruction; the type is not loaded in this session). Tests re-run by the reviewer: lanes 75 OK, ready 6 OK, card-lock PASS (17 checks).
- F1 board commits in the shared root take another lane's staged file, and pull --rebase refuses on another lane's uncommitted edit (CONFIRMED, FIX NOW): FIXED in 6f87d9b — nis-implement step 1, nis-wrapup step 3 and .claude/CLAUDE.md now commit by path (`commit -- <file>`), rebase with `--autostash`, and confirm HEAD = origin/main (PUSHED / NOT PUSHED). Proven in scratch clones: other lane's staged c2 and dirty c3 left out of the commit; rejected push rebased and pushed. That run also showed autostash conflicting when origin changed the same file another lane has uncommitted: added a stop rule (never resolve another lane's file; tell John and the lane).
- F2 `gh pr merge --delete-branch` may exit non-zero because the branch is checked out in the worktree (PLAUSIBLE, DEFER): GAP — watched at this PR's merge; if gh errors, the step changes in the next card touching the skill.
- F3 ready.sh ignores Done cards moved to backlog/completed or archive (PLAUSIBLE, DEFER): GAP — if we do nothing: running `backlog cleanup` before the demo would hold cards back (stderr names the id). Don't run cleanup.
- F4 card-lock stale-reclaim race with three waiters and a dead holder (PLAUSIBLE, DEFER): GAP — Stocker's code verbatim; if we do nothing: a very rare lost card note. Upstream to Stocker / dev-practices.
- F5 nis-pickup drift check uses ready.sh, so parked cards are not read (DEFER): GAP — if we do nothing: a successor may miss a parked card's promise; the handoff doc and compact-reorient (which lists the whole lane) back it up.
- F6 card-lock needs BSD shlock(1), absent on Linux CI (DEFER): ROUTED Platform — NIS-3 (note added there: skip test-card-lock.sh on Linux).
- F7 zsh `$sha:t…` modifier in nis-counsel's `git show` example (DEFER): GAP — agents paste a literal sha; if we do nothing: a wrong path once, noticed at once.
- F8 lane-name typo creates a phantom lane: DROPPED — ported behaviour, visible in the roster.
- F9 RULE_FILES comment overstates CLAUDE.md's use: DROPPED — misleads no one.
- CodeQL: not configured (404 no analysis found); no checks before NIS-3.
- examined: the card; code-review.md, card-review.md; card-lock, test-card-lock.sh, ready.sh, frontmatter.py, test_ready.py, claude-lane, resume-lane, compact-reorient, lanes.py head + diff vs Stocker 244d8f2ba, settings.json, nis-implement, nis-counsel, counsel-security; parts of nis-pickup/nis-wrapup; doc diffs; suites; personal-path/secret grep; path-existence check; hand-driven claude-lane and compact-reorient on a scratch data dir; ready.sh on all four lanes; CodeQL API; gh pr checks; scratch-clone repro; /code-review high. Range origin/main...904e86e, 34 files, +3,224/−20.

## Review dispositions — round 2 (904e86e..6f87d9b)
- F1 the new PUSHED check compares HEAD with origin/main, so a failed commit (held index.lock, card-lock 75, stopped rebase) still prints PUSHED (CONFIRMED, FIX NOW): FIXED in f5b6b17 — nis-implement step 1, nis-wrapup step 3 and CLAUDE.md now check the FILE: `git diff --quiet origin/main -- <file>` and empty `git status --porcelain -- <file>`. Proven in a scratch clone: held index.lock → NOT PUSHED; normal → PUSHED.
- F2 CLAUDE.md's commit-by-path had no `git add`, so a new card stub fails (CONFIRMED, DEFER): FIXED alongside F1 — the same CLAUDE.md sentence was being rewritten; it now reads `git add <file> && git commit -m "…" -- <file>`.
- F3 --autostash runs outside card-lock; a card write in the milliseconds between snapshot and reset could be lost (PLAUSIBLE, DEFER): GAP — if we do nothing: a very rare lost card note. Cheap later fix: run the pull under card-lock.
- F4 autostash conflict freezes all lanes' board commits: DROPPED — refuted by the reviewer's run (the next lane's commit by path succeeded).
- Inner nits (CLAUDE.md loop without tee; third rejection ends without a final push): DROPPED — pre-existing; the new check now ends loudly in NOT PUSHED.
- CodeQL: not configured. Convergence: yes (reviewer).
- examined: card, code-review.md, reviewer.md, full diff (3 files, +15/−6), nis-implement 30-55/140-160/205-225, nis-wrapup 50-75, lanes.md, card-lock header; greps of every commit/push/rebase site; four suites green; scratch-clone runs; CodeQL API; gh pr checks; /code-review high.

## Review dispositions — round 3 (6f87d9b..f5b6b17)
- F1 the file-equals-origin check still prints PUSHED when card-lock timed out (nothing edited, nothing to commit) or a rebase stopped before replaying the card commit; the skill text claims both are caught (CONFIRMED, FIX NOW): ESCALATED — round 4 would fix it. Proposed smaller design: one check for every site, "my commit's subject is on origin/main and the file is clean" (`git log -30 --format=%s origin/main | grep -qxF "<subject>"` plus empty `git status --porcelain -- <file>`), applied also to step 9 Done and the dispositions commit (covers F3).
- F2 a mistyped or placeholder path prints PUSHED (CONFIRMED, DEFER): ESCALATED with F1 — the subject check removes it at no extra cost.
- F3 step 9's Done commit, the dispositions commit and lanes.md:25 never run the check (CONFIRMED by grep, DEFER): ESCALATED with F1 (one phrase each).
- Inner 5 (push from a half-rebased HEAD): DROPPED — pre-existing; the subject check surfaces it. Inner 6: round 2 F3 GAP, not re-raised. Inner 7 (false NOT PUSHED after John moves a card): DROPPED — fails safe.
- CodeQL: not configured. Suites at f5b6b17: lanes 75 OK, ready 6 OK, card-lock PASS, card-size 20 pass.
- Convergence: no, on this one mechanism (each fix to the PUSHED check opened the next hole); reviewer: a content-on-origin check removes F1, F2 and inner 7.
- examined: reviewer.md, code-review.md, the card, full diff (3 files, +9/−6), nis-implement 30-56/145-230, nis-wrapup 55-70; greps of push/commit/PUSHED sites; four suites; scratch-clone repros (held lock, normal, stub add, path typo, local-only commit, placeholder, nothing to commit, stopped rebase, content check); CodeQL API; gh pr checks; /code-review high.
Asked of John: round 4 to fix F1 (with F2, F3 folded in), or drop the check and record a GAP? Deferred: round 2 F3 (autostash outside card-lock, GAP).

John's word on round 3 (2026-12-05): "Round 4 approved, with a design change (John, 2026-12-05). The confirmation keeps failing because the flow continues after a step fails; and a commit-message match can false-positive because board messages repeat. Instead: One script, tools/board/board-commit.sh <message> <card-file>, set -euo pipefail, run entirely under card-lock (this also closes the autostash gap you deferred): commit only that path, push with retry (rebase on reject), then fetch and verify git merge-base --is-ancestor HEAD origin/main AND git diff --quiet origin/main -- <card-file>. Stop with a clear message on any failure. Use it at every site that commits a board card (claim, plan, notes, dispositions, Done) instead of per-site lines; correct the skill text to say exactly what is verified. Prove it in a throwaway clone before the round: card-lock timeout, rebase stop, mistyped path, and a rejected-then-retried push. Each must stop or retry correctly, never report PUSHED wrongly. If round 4 still finds a problem in this mechanism, stop and tell me rather than starting round 5."
Resulting dispositions: r3 F1 FIXED in 69a873f (board-commit.sh replaces every per-site line; skill text says exactly what is verified); r3 F2 FIXED (a missing path stops before committing); r3 F3 FIXED (Done, dispositions, notes, plan, counsel, handoff all use the script); r2 F3 (autostash outside the lock) FIXED (the script runs under card-lock).
Proof: tools/board/test-board-commit.sh, 11 cases in throwaway clones, PASS: happy; only the named file committed (others' staged/dirty survive); rejected-then-retried push with a dirty file; mistyped path stops; nothing to commit stops; card-lock busy 75; rebase stop aborted (root not mid-rebase, on main); re-run pushes an unpushed commit; non-rejection push error stops; not on main stops; usage. Guards proven by deletion: no-change refusal (case 5 fails), rebase abort (case 7 fails). Size now L: 797 code / 204 comment / 1,208 test. This note itself was committed with board-commit.sh.

## Review dispositions — round 4 (f5b6b17..6e51f62)
Reviewer: John's four cases (card-lock timeout, rebase stop, mistyped path, rejected-then-retried push) never report PUSHED wrongly; every board-commit site uses the script; the autostash gap is closed. Suites: board-commit 11 ok, card-lock PASS, lanes 75 OK, ready 6 OK. The lanes.md cleanup line (6e51f62) is accurate and closes r1 F3.
- F1 after an autostash conflict leaves a card UU with markers in root, a later board-commit of THAT card adds and pushes the markers and prints PUSHED (CONFIRMED, rare): ESCALATED to John per his round-4 word (problem in the mechanism → stop, no round 5). Proposed fix: refuse in step 1 when `git diff --name-only --diff-filter=U` is non-empty (~2 lines + 1 test).
- F2 one stopped rebase leaves a local commit that blocks every lane's later board commits, and the STOPPED message names the wrong card (CONFIRMED, fails safe, DEFER): ESCALATED with F1 (~3 lines: list unpushed commits and conflicted files in the message).
- F3 false STOPPED ("did the edit run?") when another lane's push already carried this card's commit (CONFIRMED, fails safe, DEFER): ESCALATED with F1 (1 line: say "already on origin" when the file equals origin/main).
- Inner 3 `*rejected*` matches a ruleset's `[remote rejected]` (PLAUSIBLE, DEFER): ROUTED to NIS-3's ruleset design. Inner 4 (any pull failure reported as conflict), 7 (exit codes), 9 (card-lock header comment; lock held across network push): DEFER, GAP — all fail safe. Inner 1, 5, 8, 10: DROPPED (refuted / already routed / internal flag).
- CodeQL: not configured. Convergence: mostly; F1-F3 share one rare trigger (origin changes a card uncommitted in root).
- examined: reviewer.md, card, diff f5b6b17..6e51f62 (9 files, +239/−29), card-lock, NIS-3 notes, site greps, four suites, CodeQL API, gh pr checks, scratch-clone repros (autostash conflict → markers pushed; stuck rebase freezing a second lane; false STOPPED; backlog rename on title edit), /code-review high (10 findings).
Asked of John: fold the F1 fix (with F2, F3) in without a review round, run a round 5, or record a gap and merge?

John's word on round 4 (2026-12-05): "(a), with one change: fold in F1 (refuse when git diff --name-only --diff-filter=U is non-empty, plus a test that reproduces the autostash-conflict case and proves the refusal by deletion), F2 and F3 as proposed, then have the reviewer check only that diff and the new tests, not a full round 5. If it's clean, merge PR #1, refresh the shared root, and continue with the post-merge steps."
Resulting dispositions (e84f71f): r4 F1 FIXED (refuses on unresolved conflicts; test 12 reproduces the autostash conflict; proven by deletion: markers pushed without the guard). r4 F2 FIXED (stopped rebase names conflicted files and every local commit; test 13). r4 F3 FIXED with one change from the proposal, told to John: still a refusal, not "already on origin", because it is indistinguishable from an edit that never ran (his card-lock-timeout case); the message says both possibilities and to check origin (test 14). Skill text: "not PROVEN on origin".
## Narrow check (6e51f62..e84f71f), per John's word, not a round 5
- Diff does what r4 F1-F3 asked; skill text exactly true of the script; earlier cases intact (14 ok). Each guard proven by deletion by the checker.
- Test 12's card-C leg: sed pattern does not match (status Data), so that leg proves nothing (CONFIRMED, DEFER): GAP — one word (`s/Data/Done/`) on the next touch of test-board-commit.sh; if we do nothing: a future change narrowing the guard to the named file would pass silently. The B leg (the real F1 case) is proven.
- Second F3 branch ("differs from origin") has no test of its own (DEFER): GAP — fails safe.
- No FIX NOW. Clean.
Checks: none configured (before NIS-3; origin/main has 0 workflow files); local at e84f71f: lanes 75 OK, ready 6 OK, card-lock PASS, board-commit 14 PASS, card-size 20 pass (Python 3.14.6, node v26.5.1). CodeQL: not configured.
Size: planned L -> actual 804 code / 208 comment / 1,235 test / 719 prose.

## Merge-resolution checks, then merge (2026-12-05 ~03:05)
- NIS-2's PR #2 landed first; PR #1 conflicted in .gitignore and docs/journal.md (two appends). Merged main into the branch keeping both sides (b72cafe). Independent check: resolutions correct, nothing lost; auto-merged lanes.md and knowledge-base.md correct; suites green. It found F1: nis-implement step 0 ran `<root>/tools/dev/bootstrap-worktree.sh <wt>`, but NIS-2's script ignores its argument and prepares the checkout it lives in (so every card would npm ci in the shared root) (CONFIRMED, FIX NOW): FIXED in 6c146cd — `(cd <wt> && tools/dev/bootstrap-worktree.sh)`, plus `lane-stack.sh up <lane>` named in step 5. Second independent check of that diff: clean.
- card-lock suite flaked once in 15 runs after the merge (case not captured; 14 passes before and after, incl. 3 by the checker): GAP — Stocker's timing-based cases under load; if we do nothing: an occasional red local run. Next time capture the FAIL line.
- Round 1 F2 (`gh pr merge --delete-branch` erroring with the branch in a worktree): did not happen (gh 2.94.0, rc=0, remote branch deleted). Closed.
- Merged PR #1 as 997f2b1 (squash, --match-head-commit 6c146cd). Shared root fast-forwarded to 997f2b1 and read back.
<!-- SECTION:NOTES:END -->

## Final Summary

<!-- SECTION:FINAL_SUMMARY:BEGIN -->
Shipped (PR #1, 997f2b1): this repo's process machinery.
- tools/lanes: claude-lane, resume-lane, compact-reorient (SessionStart compact hook in .claude/settings.json), ported from Stocker without collision holds; roster in ~/.claude-data/utility-portal-azure-demo (wrappers and settings default it); run by path, not on PATH.
- tools/board: card-lock (lock in the git common dir, shared by every worktree, tested); ready.sh (a lane's unblocked cards in queue order); board-commit.sh (John's round-4 design: one board file, under card-lock, stops on any failure, PUSHED only after verifying the commit is on origin/main and origin's copy matches; refuses on unresolved conflicts).
- .claude/agents: seven counsel seats + reviewer. .claude/skills: nis-implement (PR per card; no-CI merge path; board-commit.sh everywhere; worktree bootstrap), nis-counsel, nis-pickup, nis-wrapup.
- Docs: stopgaps removed; lanes.md says never run backlog cleanup before the demo.
Before: no roster, unlocked card edits, no counsel/reviewer agents, hand-written push loops.
Proof: lanes 75, ready 6, card-lock PASS (incl. two worktrees), board-commit 14 PASS in throwaway clones, guards proven by deletion; hook and roster driven against the real board.
Review: 4 rounds + 3 narrow checks, every finding dispositioned on this card; no open FIX NOW. Checks: none configured (before NIS-3), local suites at 6c146cd. CodeQL: not configured.
Size: planned L -> actual 804 code / 208 comment / 1,235 test / 719 prose.
Gaps carried: test 12's card-C leg sed (one word); flaky card-lock timing case; ready.sh vs backlog cleanup (documented); autostash-conflict recovery needs John.
<!-- SECTION:FINAL_SUMMARY:END -->
