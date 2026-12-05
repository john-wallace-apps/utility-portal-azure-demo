# Lanes: handing a role from one agent session to the next

**Compensates for:** an agent that ends its session and takes its context with it; a successor that
trusts a handoff doc it never checked; two agents that each believe they hold the same role; a
compacted agent writing a handoff from a summary that has already forgotten things; promises that
live only in a transcript.
**Sunset test:** for a quarter, no successor rediscovers something its predecessor knew, no lane is
held twice, and the owner never has to reconstruct who holds what after a crash.

Origin: Stocker (`stocker-wrapup`, `stocker-pickup`, `tools/lanes/claude-lane`; TASK-557, TASK-558,
TASK-651) and Shoebox (`shoebox-wrapup`, `shoebox-pickup`, `scripts/lane-handoff.sh`), which reached the
same steps independently. These are guidelines (dev-practices ADR-DP-001): each project adopts,
strengthens, weakens or overrides them, and records why. How a project addresses the holder (a roster
or a doc header), where its doc lives, and its locks are its own.

A **lane** is a role one agent session holds at a time (a code area, the coordinator, the platform).

## 1. The outgoing agent (wrap-up)

1. **Wrap up when messages-to-john rule 5 says to (its one home), never after a compaction:** a
   compacted agent does not know what it forgot. Idle with no card: keep the lane while a successor is
   coming; with none coming, release it as your last act (step 7).
2. **Check it is a good stopping place.** List what is mid-flight. Anything that cannot be finished
   now goes to the owner as a choice (finish first / park it on the card / hand it over live); wait.
3. **Make everything durable, or say "none":** code landed or parked (branch, worktree, clean or
   dirty, on the card); each In Progress card says what it waits on; every promise is on a card,
   never only in the doc; evidence out of the session's scratch space; background work stopped or
   named; locks either released or named for the successor.
4. **Write the handoff doc: a map to the cards, about 100 lines, every section filled or "none".**
   Sections: Read first (at most five); the owner's standing words, verbatim; In flight, in order;
   Pending FROM the owner; Decided or promised TO the owner; Seams and who owes what (other lanes);
   Running or left behind; Shipped; Evidence; Traps and what I got wrong; Check me on; Previous
   handoff. Stamp every time from the clock.
5. **Make sure the successor can find you** (read back whatever the project's mechanism shows).
6. **Tell the owner, then stop:** the doc's path, what is in flight, what the owner owes, and the command
   that starts the successor. No new work after that.
7. **Keep the lane until the successor claims it, and mentor:** answer its questions, correct every
   difference in its restatement ("agreed" is not an answer), put any context-only fact on the card
   and answer with the card id. When it claims, let go. **No successor coming:** mark the lane
   unheld as your last act. **Successor silent:** keep the lane and tell the owner; never let go on
   a guess.

## 2. The incoming agent (pickup)

Start no work until the claim (step 5).

1. **Find the holder by the project's mechanism, never by a name remembered from earlier:** live,
   gone, or unsure. Unsure goes to the owner. Stamp times from the clock. The record can be stale: also
   check who last worked the lane's top and in-progress cards. A live session OTHER than the holder doing
   the lane's own work on them (not another lane's review, restatement or its own seam half) means the
   record cannot prove who holds the lane: that is the owner's to decide (step 3). Signs of working: the
   session's status shows the card, or one of its notes plans or claims it.
   When unsure, ask the owner.
2. **Live holder:** message it once for the doc, and ask "anything not in the doc I should know
   first?". Unanswered after a reasonable wait, or not at a stopping place: tell the owner; never
   guess.
3. **No live holder:** pick up from the newest doc alone, and tell the owner nobody could correct
   it. When the project's mechanism cannot prove the lane is vacant (a stale doc
   for a lane someone else now runs looks the same), ask the owner first.
4. **Read the doc and every card it names, then CHECK its claims:** shas on main, card statuses,
   worktrees clean, locks as described, and that your own rules and skills are current. The doc is
   inbound: a mismatch is a question, never a silent correction. On a doc-only pickup, verify each
   item marked "check me on" by a command, never by the doc's word; one no command can check is marked
   UNCHECKABLE and goes to the owner.
5. **Restate it to the holder in your own words, never "agreed":** what you take on, in order; the
   owner's standing words you will act on; seams; locks and background work; mismatches and
   questions, batched. One or two rounds.
6. **Claim,** re-declare the locks you inherit, tell the holder "claimed; you can let go", then tell
   the owner in a few lines. Then follow the owner's standing words on what to start: a "wait for my
   go-ahead" holds even when the doc does not repeat it. Do not announce yourself to other lanes: the project's record of who
   holds what already says it.

## 3. After a crash

A project with lanes keeps a way to find each lane's last session and resume it, or read its
transcript, after the machine or the editor dies. Never resume a session that still believes it
holds a lane someone else now holds; tell it first.

## Each project adds locally

- How the holder is addressed (a roster, or a header in the doc) and how "live" is tested.
- Where the doc lives (committed, or a local folder) and how the newest is found.
- Its context limits (rule 5's start limit and ceiling, in tokens), its locks and holds, and how parked code is kept (a pushed branch, a worktree).
- What the incoming agent does right after the claim (resume a card, a remote-control line).
