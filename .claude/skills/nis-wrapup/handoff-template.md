# <Lane> lane handoff: <name> (session <8-char id>) → next agent (<YYYY-MM-DD>, <Day> <HH:MM> ET)

<!-- Template for /nis-wrapup. Every section filled or "none". About 100 lines at most.
     A MAP to the cards, never a copy: name the card, say the next step, stop. Times from `date`. -->

main at `<sha>` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `<path, or none>`.
Context at hand-off: <N>k (`claude-context`); why: <card end | ceiling | idle | John>. Next card:
<NIS-N (what it is), or none> (John's word: "<verbatim>", or the lane's top from `tools/board/ready.sh`).

## Read first
<!-- At most 5 items: what would hurt the successor in its first hour. -->

## John's standing words
<!-- Verbatim, dated, and only those that still apply to this lane's open work. "none" is common. -->

## In flight, in order
<!-- Per card: status | branch | worktree (clean/dirty) | PR # and state | NEXT step | needs John's word? -->

## Pending FROM John
<!-- A word to merge, a gated step (Azure spend, repo settings, contract change), something to see on screen. -->

## Decided or promised TO John
<!-- Each with its card id. Not carded = not done: card it before writing it here. -->

## Running or left behind
- Background (agents, Monitors, a lane stack, wake-ups): <what, where, how to stop>
- Azure resources running and their cost per hour: <or none>
- Worktrees and branches (`git worktree list`): <path — branch — whose>

## Shipped this session
<!-- card | PR # | one line. -->

## Seams and who owes what
<!-- Seam card, which lane acts last, what this lane still owes. -->

## Evidence
<!-- Durable paths only (committed files). Never a scratchpad. -->

## Traps and what I got wrong
<!-- Non-obvious only; a trap already in CLAUDE.md or the knowledge base is a pointer, not a paragraph. -->

## Check me on
<!-- Claims the successor should verify rather than trust, each with the command that checks it
     (`git merge-base --is-ancestor <sha> origin/main`, `backlog task <id> --plain`, `gh pr view <N>`).
     A claim no command can check says so: on a doc-only pickup it goes to John as UNCHECKABLE. -->

## Roster at hand-off
<!-- `tools/lanes/claude-lane` output pasted, with its time. -->
