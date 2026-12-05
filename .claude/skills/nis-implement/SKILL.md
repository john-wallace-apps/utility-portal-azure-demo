---
name: nis-implement
description: "Build ONE card of this project end to end: worktree, claim, plan on the card (counsel when triggered), tests to the risk flag, drive it, a NIS-N pull request, independent review with dispositions on the card, squash merge, Done. Use for '/nis-implement NIS-N', 'implement NIS-N', 'build this card'. Indexes .claude/CLAUDE.md for the rules rather than restating them."
---

# Implement one card

Take **one** card from the top of your lane's queue to Done, against `.claude/CLAUDE.md` "Definition
of Done". Ported by NIS-1 from Stocker's `stocker-implement` (worktree, plan, counsel, tests to the
risk flag, review, dispositions, Done), with Stocker's fast-forward landing replaced by Shoebox's pull
request per card. Not ported: restarts, collision holds, private-commit, review-tree pinning.

**Argument:** a card id (`NIS-N`). None given: `tools/board/ready.sh <YourLane> 1`, recommend the top
card to John and take it on his answer, unless he has already named it
(`.claude/rules/messages-to-john.md` rule 5).

`<root>` below is the shared root checkout (where the session started); `<wt>` is `<root>/../wt/<NIS-N>`.

---

## 0 · Work in a worktree, never the shared root

Every card, however small. The root serves every session's skills and rules, and the board John drags.

```bash
git -C <root> fetch origin main && git -C <root> merge --ff-only origin/main
git -C <root> worktree add ../wt/<NIS-N> -b <NIS-N>-<slug> main
(cd <wt> && tools/dev/bootstrap-worktree.sh)   # the worktree's OWN copy: it prepares the checkout it lives in (.env, npm ci, Maven)
```

A `cd` does not persist between Bash calls outside the working directories: carry the location in
each command (`git -C <wt> …`, `(cd <wt> && …)`).

## 1 · Claim it: In Progress, and keep the card current

- **Board edits happen in the ROOT checkout, never in the worktree** (the worktree's `backlog/` is a
  snapshot; a card edited on the branch diverges from the one John drags). Every edit runs under the
  lock, with `--plain`, and card text through a quoted heredoc:
  ```bash
  cd <root> && tools/board/card-lock backlog task edit <NIS-N> -s "In Progress" --plain \
    && tools/board/board-commit.sh "<NIS-N>: board – In Progress" "backlog/tasks/<the card file>"
  ```
  **Every board commit goes through `tools/board/board-commit.sh "<message>" <file>`**: claim, plan,
  notes, counsel synthesis, dispositions, Done, handoff doc. Chain it after the edit with `&&`, so a
  failed edit (card-lock busy, exit 75) commits nothing. The script runs under card-lock and stops at
  the first failed step. It commits only that path, pushes, and on a rejection rebases
  (`--autostash`) and retries. It prints `PUSHED` only after verifying both: the commit is on origin
  (`git merge-base --is-ancestor HEAD origin/main`) and origin's copy of the file equals the
  checkout's (`git diff --quiet origin/main -- <file>`). It refuses a missing path, a file with no
  change (unless an unpushed commit already touches it: the re-run after a failed push), a checkout
  that is not on main, is mid-rebase, or has any file with unresolved conflicts (a commit could push
  the markers); a rebase that stops is aborted, and the message names the conflicted files and every
  commit still local. **No `PUSHED` line: the change is not PROVEN on origin. Read its `STOPPED:`
  reason, say so, and do not go on** as if it were. One refusal says origin already has the same
  copy: then either the edit never ran or an earlier push carried it; check the card on origin
  (`git show origin/main:<file>`) before going on.
  On "other lanes' edits with conflicts": never resolve, restore or drop another lane's file; tell
  John and that lane.
- `tools/lanes/claude-lane <Lane>` if this session does not already hold the lane (`tools/lanes/claude-lane` alone prints the roster).
- **Keep the card's notes current.** A compaction can happen at any turn. At each decision,
  cross-lane promise or change of state, and before going idle, append a dated note
  (`--append-notes`, under card-lock) and commit it with `board-commit.sh`: done, next, who waits on what, what you promised
  other lanes. After a compaction the `compact-reorient` hook names your card and queue top; the
  card wins over your summary, except for anything in the summary newer than its last note (above
  all John's words): write that to the card first.
- **In Progress is not a parking space.** Waiting on John: say what on the card before you stop.

## 2 · Plan before you build

Read `docs/process/shared/card-plan.md` (the fields), `docs/process/shared/senior-judgement.md` (the
lenses, the stop test) and `.claude/CLAUDE.md` "Senior judgement" (this project's lenses and the
never-exempt class). Ask first whether the card is still wanted ("what happens if we do nothing?").

Write the plan on the card (`--plan`, under card-lock, then `board-commit.sh`) before the first line of code; an S card may
omit goal, options and conflicts. The size band counts code only (`tools/board/card-size.mjs`).
Over 1,000 lines before code is a gated step: John's word first.

**Convene the counsel when `docs/process/counsel.md` says so** (every contract or seam card, every M
or larger card, every change to `.claude/**` or `docs/process/**`): `/nis-counsel <NIS-N>`. Show
John the plan when the counsel splits on values, flags a safety split, or he asked to see it.

A design decision the plan did not cover is a stop-and-re-plan, not a judgement call mid-build.

## 3 · Implementer's checklist

What must not be lost while building; the reviewer reads it too. Platform owns this list.
- **The never-exempt class** (`docs/process/card-review.md` §1): no secret anywhere in the repo or
  its history; the account always from the token; ops endpoints and screens `ops-admin` only; a
  payment posts once and every row has an outcome; ids, never names, addresses or emails, in logs
  and events.
- **Contracts first:** never build across a seam that is not ratified (`docs/contracts/`); a
  change to a ratified contract is its own card and a gated step.
- **Generated, not hand-written:** portal types and mocks come from
  `contracts/account-api.openapi.yaml`.
- **Same image locally and in Azure:** every endpoint, credential and switch from environment
  configuration; no localhost, fixed port, file path or connection string baked in.
- **Never log request bodies** on the service-request or payment paths.
- **Stay in your lane's paths** (`docs/process/lanes.md`); another lane's path through a seam card
  or that lane's agreement on the card.
- **Fake brand, sample data:** "Demo Utility Co." only.

## 4 · Build, tested to the risk flag

The flag and the flagged paths: `.claude/CLAUDE.md` "Testing" and `docs/process/card-review.md` §1.
**Flagged:** tests before or alongside the code, edge cases (boundaries, partial failure, duplicates,
retries), and **prove each guard by deleting it and watching a test fail** (record the command and
the failure on the card). **Unflagged:** tests at completion, happy path and known failures; a
display-only change may be verified by driving the real app. Never weaken or delete a test to pass.

Append to `docs/journal.md` as you work, and to `docs/knowledge-base.md` when you learn something
worth keeping; both ride in the card's PR.

## 5 · Drive it: observe the behaviour, not the assertion

A green suite is not evidence the change ran (`docs/process/shared/evidence.md`). Exercise the entry
point the real system takes: the lane's own stack on its port block (`(cd <wt> && tools/dev/lane-stack.sh up <lane>)`), the endpoint with a real token,
the portal in the debug Chrome (`docs/process/lanes.md` "Concurrency hazards"). After an Azure deploy,
ask which component answered: revision, logs, `/actuator/health` through the gateway with a real
token, consumer-group lag. Write what you observed, with the command and its output. UI cards: a
screenshot or Playwright video for the PR.

## 6 · Open the PR

```bash
git -C <wt> push -u origin <NIS-N>-<slug>
gh pr create --repo <owner>/<repo> --head <NIS-N>-<slug> --base main \
  --title "<NIS-N>: <type>(<scope>) – <summary>" --body-file <scratchpad>/pr-body.md
```

Body sections: **Summary**, **Changes**, **Testing Performed** (commands and counts), **Screenshots/Videos**,
**Notes** (link the card; a one-line review summary is added at merge). End with the attribution line
from the session's system reminder. Commits on the branch use the same `<NIS-N>: ` prefix.

## 7 · Review: one independent reader, while the checks run

The protocol is `docs/process/shared/code-review.md`; this project's half is
`docs/process/card-review.md`. Every PR is reviewed, docs-only ones that change a contract or a rule
included.

**Before spawning:** confirm `reviewer` is in this session's agent types. A session started before
NIS-1 landed does not have it, and a missing type silently becomes general-purpose: then spawn
`general-purpose` with the same prompt (its reading line makes it follow the agent file) and note it on
the card. Record the PR head you hand it: `gh pr view <N> --json headRefOid --jq .headRefOid`.

```
Agent(subagent_type: "reviewer", description: "review <NIS-N>",
      prompt: "Review <NIS-N>, ROUND <n>, PR #<N> at head <sha>.
               The card: <root>/backlog/tasks/<card file>.
               The range: origin/main...<sha> (round n>1: <previous round's head>..<sha>).
               The worktree: <wt>.
               Read .claude/agents/reviewer.md and follow it; open with your tool list and sha.
               Do not modify any tree, the board, GitHub or Azure.")
```

That is the whole prompt. **Do not brief it** (no summary of your approach, no hint of where to look):
the card's plan and the range are the inputs.

**After it reports:** check `git -C <wt> status --porcelain` is as you left it. Reproduce before you
fix, reject on evidence never argument, and append the dispositions to the card (under card-lock, then `board-commit.sh`):

```markdown
## Review dispositions — round 1 (<merge-base sha>..<reviewed sha>)
- F1 <finding>: FIXED — <what changed, commit>
- F2 <finding>: REJECTED — <command and output>
- F3 <finding>: CARDED NIS-NN (a DEFER)
- F4 <finding>: GAP — if we do nothing: <one line> (a DEFER, no card)
- F5 <finding>: ROUTED <lane> — NIS-NN (independent defect outside the range)
- F6 <finding>: DROPPED — <the reviewer's reason>
- CodeQL: <each alert and its disposition, or "not configured">
- examined: <the reviewer's list, verbatim>
```

Only FIX NOW is fixed in the card. One section per round, a clean round included; one more round after
the last FIXED, reviewing the delta plus every file the fixes touched; a FIXED means re-running step 5.
**A round past round 3 is a gated step:** ask John, with the deferred findings listed in one line, and
append his words verbatim. A never-exempt finding without a small confirmed fix goes to John; nothing
merges until he chooses.

## 8 · Merge: checks, then squash

**Merge when** no FIX NOW is open, the checks are green (or there are none, below), CodeQL has no open
high or critical alert from this change, and the card's Definition of Done holds.

**Read the checks without hanging.** Never start with `gh pr checks --watch`: with no workflow it has
nothing to wait for, and with a workflow that has not registered yet it can read green early.

1. **Does CI exist?** `git -C <root> ls-tree --name-only origin/main .github/workflows/` lists
   no file that triggers on `pull_request` → **no checks configured** (true until NIS-3 lands). Then
   the gate is **the local tests plus the review**: re-run the card's suites in `<wt>` at the head you
   will merge, and write on the card `Checks: none configured (before NIS-3); local: <commands and
   counts> at <sha>`. Skip to the merge.
2. **CI exists:** poll a bounded loop on the PR head's `pull_request` runs, newest per workflow:
   ```bash
   sha=$(gh pr view <N> --json headRefOid --jq .headRefOid)
   gh run list --commit "$sha" --event pull_request --json workflowName,status,conclusion,createdAt --jq '
     group_by(.workflowName) | map(max_by(.createdAt))
     | if length == 0 then "none-yet"
       elif any(.[]; .status == "completed" and (.conclusion | IN("success","skipped") | not)) then "red"
       elif all(.[]; .status == "completed") then "green" else "pending" end'
   ```
   `red`: stop and fix (`cancelled` is red). `green`: go on. `pending` or `none-yet`: check again
   every minute or two, at most about 20 minutes; past that, report it to John as stuck rather than
   waiting on. Re-read `sha` each pass: a push moves the watch. `none-yet` past 5 minutes while
   workflows exist means the workflow does not run on this PR (a path filter): note that on the card
   and treat it as step 1.
3. **CodeQL:** `gh api "repos/{owner}/{repo}/code-scanning/alerts?ref=refs/pull/<N>/merge&state=open"`;
   a 404 or "no analysis found" before NIS-3 is "CodeQL: not configured", written on the card.

**Record the size before merging** (the branch still names the card's commits):
`(cd <wt> && node tools/board/card-size.mjs --range origin/main...HEAD)`, and put
`Size: planned <band> -> actual <code> code / <comment> comment / <test> test / <prose> prose` in
the card's closing note.

```bash
gh pr merge <N> --squash --delete-branch --match-head-commit <the reviewed sha>
```

`--match-head-commit` refuses if anything landed on the branch after the last review. If it refuses,
the new commits need a review round first.

## 9 · Done, and clean up

In the ROOT checkout: under card-lock, check the acceptance criteria (`--check-ac`), write the closing
note (what shipped, not what was planned; the size line; the review summary), set `-s Done`, and
commit it with `tools/board/board-commit.sh "<NIS-N>: board – Done (PR #<N>)" "backlog/tasks/<the card file>"`
(the PR number in the subject), and go on only on its `PUSHED` line. Then `git -C <root> worktree remove ../wt/<NIS-N>` and
`git -C <root> branch -D <NIS-N>-<slug>`.

**If the PR changed `.claude/**` or `docs/process/**`:** refresh the root checkout the safe way
(`git -C <root> fetch origin main && git -C <root> merge --ff-only origin/main`, then read
`git -C <root> rev-parse HEAD` back and compare it with the merge commit), and tell every live lane
holder (`tools/lanes/claude-lane` lists them) which files changed, so each re-reads them before its
next plan or build step (`.claude/CLAUDE.md` "Rules change while you run").

Then end the turn per `.claude/rules/messages-to-john.md` rule 5 ("Wrap up?" or the follow-on line).

---

### Definition of Done (`.claude/CLAUDE.md`, checked here)

- [ ] Built in `../wt/<NIS-N>` on `<NIS-N>-<slug>`; the root checkout untouched except board commits
- [ ] Plan on the card before code; counsel convened if `counsel.md` says so; band kept or re-plan agreed
- [ ] Tests to the risk flag, green locally (and in CI once it exists); guards proven by deletion (flagged)
- [ ] Driven: behaviour observed, command and output on the card; UI: screenshot or video in the PR
- [ ] Reviewer type confirmed (or the general-purpose fallback noted); dispositions per round on the
      card, clean rounds included; no open FIX NOW; CodeQL read (or "not configured")
- [ ] Checks green, or "none configured" with the local suites' counts at the merged sha on the card
- [ ] Docs, journal and knowledge base updated where the card changed them
- [ ] Squash-merged with `--match-head-commit`; Done board commit names the PR; size line recorded
- [ ] Rule change: root refreshed and live lane holders told
