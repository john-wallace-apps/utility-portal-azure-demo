# Platform lane handoff: nisource-interview-ae (session fee560d1) → next agent (2026-12-05, Sat 03:05 ET)

main at `269d4d1` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/2026-12-05-platform-foundation-2.md`
(NIS-2's temporary second Platform session; its standing words below still hold).
Context at hand-off: 32% (`claude-context`; it gives a percentage, not tokens); why: card end (John:
"1. yes" to "Wrap up now? The fresh agent takes NIS-3"). Next card: NIS-3 (CI and governance: GitHub
Actions build and test, CodeQL, Dependabot, PR template, ruleset), John's word: "1. yes".

## Read first
1. `backlog/tasks/nis-3 - …md`: the card, and its two notes from NIS-1: CI must skip
   `tools/board/test-card-lock.sh` and `tools/board/test-board-commit.sh` on Linux (they need BSD
   `shlock(1)`, macOS only; board commits never run in CI). The Python suites run anywhere.
2. `.claude/skills/nis-implement/SKILL.md`: the per-card procedure NIS-1 just landed. Step 1 says
   exactly what `tools/board/board-commit.sh` verifies; step 8 is the merge gate. NIS-3 is what turns
   step 8's "no checks configured" path into the real one: make sure a `pull_request` workflow exists
   and that CodeQL produces an analysis for PRs, so step 8.2/8.3 apply from the next card on.
3. `backlog/tasks/nis-1 - …md`: four review rounds and three narrow checks of the board-commit
   mechanism; read the round 4 dispositions and John's two "John's word" notes before touching
   `board-commit.sh`, `card-lock` or the skills.
4. `docs/process/lanes.md` (roster by path, board-commit, "never run backlog cleanup before the demo").

## John's standing words
- 2026-12-05, NIS-1 plan: "no PATH install; call by path" (lane tools are `tools/lanes/claude-lane`, never `~/.local/bin`, which serves Stocker).
- 2026-12-05, NIS-1 round 3: "If round 4 still finds a problem in this mechanism, stop and tell me rather than starting round 5." (Review rounds past 3 are a gated step anyway.)
- From the NIS-2 handoff: "No CI exists yet; local suites plus review is the rule until NIS-3." "During market hours run one full stack at most, prefer Testcontainers tests, and stop extra lane stacks." Docker Desktop stays at 8 GB.
- Gated (`.claude/CLAUDE.md`): changing GitHub repository settings, rulesets or secrets needs John's word — NIS-3's ruleset step is one.

## In flight, in order
None. NIS-1 Done (PR #1 merged as `997f2b1`, Done commit `269d4d1`). No worktree, no branch, no open PR, no In Progress card in Platform.
Queue (`tools/board/ready.sh Platform` at 03:04): NIS-3, NIS-33 (dev Service Bus namespace, Basic), NIS-25 (Bicep and azd).

## Pending FROM John
None open. For NIS-3: his word on the ruleset (repo setting: gated).

## Decided or promised TO John
- Rule-change notice after NIS-1's merge: sent to all four live NiSource sessions (they have since claimed Coordinator, UI, Services, Data). Done.
- NIS-1 gaps, all on the NIS-1 card: test 12's card-C leg (`s/In Progress/Done/` should be `s/Data/Done/`, one word, on the next touch of `test-board-commit.sh`); card-lock suite flaked once in 15 runs (capture the FAIL line next time); autostash-conflict recovery needs John (the script refuses until then).
- Inner-review route to NIS-3 (round 4, inner 3): `board-commit.sh` treats `[remote rejected]` from a ruleset as a retryable rejection. NIS-3's ruleset on `main` must leave board commits (direct pushes to main) possible, or board-commit.sh will retry three times and stop. On the NIS-3 card (note of 03:06).

## Running or left behind
- Background: none (all reviewer agents finished).
- Azure resources running: none.
- Worktrees and branches: only the root checkout (`git worktree list`).

## Shipped this session
NIS-1 | PR #1 (`997f2b1`) | lane roster, card-lock, ready.sh, board-commit.sh, 7 counsel agents + reviewer, nis-implement/-counsel/-pickup/-wrapup, settings.json hook and roster name.

## Seams and who owes what
None owned by Platform today. NIS-3 touches `.github/` (Platform's path) only.

## Evidence
All on the NIS-1 card and in the repo (`tools/board/test-board-commit.sh` is the proof of the board-commit cases). Nothing in a scratchpad is cited.

## Traps and what I got wrong
- The handoff-doc name differs between `docs/handoffs/README.md` (`YYYY-MM-DD-<lane>-<session>.md`, as the NIS-2 doc is named) and `nis-wrapup`/`nis-pickup` (`HANDOFF-<date>-<lane>-<2 chars>.md`, which pickup's no-holder fallback globs). This doc follows the skills. Align the README (or the glob) on your next process touch.
- I spent three review rounds hand-writing push confirmations; each opened the next hole. The lesson John drew: stop the flow at the first failed step, one script. Use `board-commit.sh`; never hand-roll a push loop.
- `ready.sh` shows NIS-33 as ready although it was added after NIS-1's plan; that is correct (`dependencies: []`).
- A session started before `997f2b1` lacks the `reviewer` and `counsel-*` agent types; spawn general-purpose with "follow .claude/agents/<name>.md".

## Check me on
- NIS-1 merged: `gh pr view 1 --json state,mergeCommit` → MERGED 997f2b1.
- Root at or after 269d4d1: `git -C <root> merge-base --is-ancestor 269d4d1 HEAD`.
- NIS-1 Done, ACs checked: `backlog task NIS-1 --plain | head -30`.
- No CI yet: `git ls-tree --name-only origin/main .github/workflows/` (empty).

## Roster at hand-off
`tools/lanes/claude-lane` at 03:04: Coordinator nisource-interview-9b, Data nisource-interview-d4,
Platform nisource-interview-ae (me, LIVE), Services nisource-interview-58, UI nisource-interview-2d — all LIVE.
