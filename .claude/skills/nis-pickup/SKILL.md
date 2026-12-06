---
name: nis-pickup
description: "Take over a lane of this project (UI, Services, Data, Platform, Deploy) from the agent that holds it: find the holder in the lane roster, ask it for its handoff doc, verify the doc, restate it back to the holder, then claim the lane. Falls back to the newest handoff doc when the holder is not running. Use for '/nis-pickup <Lane>', 'pick up the <Lane> lane', 'take over <Lane>'."
---

# Pick up a lane

**Argument:** a lane: `UI`, `Services`, `Data`, `Platform` or `Deploy` (any case). None, or anything else: say
so and stop; a misspelt lane reads as VACANT and would send you down the no-holder path for nothing.

You are the INCOMING holder. The outgoing agent ran `/nis-wrapup` and keeps the lane until you claim
it. The shared pattern and its reasons are `docs/process/shared/lane-handoff.md`; the local half is
`docs/process/lanes.md`; this is the procedure. Ported by NIS-1 from Stocker's `stocker-pickup`,
without collision holds. **Start no work until step 5.** Run every command from the root checkout.

## 1 · Who holds it

```bash
date
tools/lanes/claude-lane --holder <Lane> --json
tools/lanes/claude-lane                         # the whole roster, live or not, with badge cards
```

**Check the roster has not drifted from the work:** for the lane's In Progress cards and its queue
top (`tools/board/ready.sh <Lane> 3`), `backlog task <id> --plain` shows the notes. A LIVE session
OTHER than the holder doing this lane's own work means the roster cannot prove who holds the lane:
tell John what you found and wait for his word. Another lane building its half of a seam, reviewing
or restating is not drift.

`address` is the name to message; `state` is one of:
- **live**: step 2.
- **not-running / vacant**: step 2b. Never `resume-lane` it: two agents would then believe they hold
  the lane.
- **unsure**: tell John what `doubt` says and wait.
- `is_me: true`: you already hold it; say so and stop.

## 2 · Ask the holder for the doc

`SendMessage` to `address`, once:

> I'm <your session name> (session <id>), picking up <Lane> on John's word (/nis-pickup). Please send
> the path and sha of your handoff doc, and anything not in the doc I should know first. I'll read it
> and the cards it names, then send you my restatement before I claim the lane.

Wait for the answer; one still unanswered after a reasonable wait goes to John, never to a guess. If
the holder is not at a stopping place, tell John and let him decide.

## 2b · No live holder: pick up from the record

1. The newest doc for the lane: `ls docs/handoffs/HANDOFF-*-<lane lowercase>-*.md`, ordered by
   `git log -1 --format=%ci -- <file>` (several can share a date).
2. `tools/lanes/claude-lane --history <Lane>` gives the past holder's transcript path: READ-ONLY, for a
   specific question (grep it), never a full read.
3. Tell John in your step-6 message that this was a doc-only pickup with nobody to correct it, and
   list each item step 3 marked UNCHECKABLE.
4. **No doc and no history: a new lane** (Deploy, split off Platform by NIS-51). Skip §3 and §4 and
   item 3 above: claim it (§5), read the lane's row in `docs/process/lanes.md`, then follow its
   "Taking work": in your §6 message, say it was a new-lane pickup and recommend the top of
   `tools/board/ready.sh <Lane> 1` to John; take it only on his answer, unless he already named it.

## 3 · Read, then CHECK before you trust

Read the doc and every card it names. Then check its concrete claims: a sha is on main
(`git merge-base --is-ancestor <sha> origin/main`), a card has the status claimed, a PR is in the
state claimed (`gh pr view <N> --json state,headRefOid`), a worktree exists and is clean
(`git worktree list`, `git -C <wt> status --short`), "nothing In Progress" is true.

Check your own rules are current: list the rule changes the doc predates and re-read each:

```bash
cd "$(git rev-parse --show-toplevel)"
b=$(git log -1 --format=%h -- <the doc>); [ -n "$b" ] || echo "NO BASE: <the doc> is not in git here; fix the path, never read 0 lines as current"
[ -n "$b" ] && git log --oneline "$b"..origin/main -- $(tools/lanes/compact-reorient --rule-files)
```

A doc you did not write is inbound: verify it; a mismatch is a question for step 4, not a correction
you make silently.

## 4 · Restate it to the holder (skip with no live holder)

One message, in YOUR words, never "agreed":
- what you are taking on, in order, with each card's next step (and each open PR's state);
- John's standing words that you will act on;
- seams and what this lane owes other lanes;
- background work you inherit (a running stack, a deploy, a reviewer round);
- the mismatches from step 3, and your questions, batched.

One or two rounds; every message costs both sessions a full-context turn, so batch.

## 5 · Claim the lane

```bash
tools/lanes/claude-lane <Lane>            # in YOUR session; replaces the holder's entry
tools/lanes/claude-lane --holder <Lane>   # now names you
```

Then message the holder: "claimed <Lane>; you can let go" (its `/nis-wrapup` step 6).

## 6 · Tell John

Short: you hold <Lane>, from which doc (or doc-only, with its UNCHECKABLE items), what you will take
first (`<NIS-N> (<what it is>)`), and anything that needs his word, as numbered questions with your
recommendation (`.claude/rules/messages-to-john.md`).

Do not announce yourself to other lanes: the roster already says who holds what.
