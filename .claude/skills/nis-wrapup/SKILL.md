---
name: nis-wrapup
description: "Wrap up THIS session's lane of this project for a fresh agent: check it is a good stopping place, finish or record what is open, write and commit the handoff doc, then stay to mentor the successor (who arrives via /nis-pickup) until it has claimed the lane. Use for '/nis-wrapup', 'wrap up', 'let's hand off', or when messages-to-john rule 5 says to hand off: a card's end, or idle above the start limit."
---

# Wrap up a lane for the next agent

You are the OUTGOING holder. John will start a fresh agent with `/nis-pickup <Lane>`; it will message
you for the handoff doc and restate it back to you. Your job: leave nothing that exists only in your
context, then mentor it until it holds the lane. **You keep the lane until the successor claims it**:
a gap would read VACANT while you can still answer. The shared pattern is
`docs/process/shared/lane-handoff.md`; the local half is `docs/process/lanes.md`; this is the
procedure. Ported by NIS-1 from Stocker's `stocker-wrapup`, without collision holds. Run every
command from the root checkout.

Why now and not later: a compacted agent does not know what it forgot. Hand off with full context.

## 0 · Who am I, and when

```bash
date                                              # stamp times from this, never from memory
claude-context                                    # the context figure for the doc; UNKNOWN or STALE is said as such
tools/lanes/claude-lane --holder <Lane> --json    # for each lane you believe you hold: "is_me": true?
```

Holding no lane: say so to John and stop.

## 1 · Is this a good stopping place?

It is NOT if any of these is mid-flight and cannot be finished or parked in a few minutes:
- a review round running, or findings with no disposition on the card;
- a PR merged but its Done board commit, root refresh or lane notice not done;
- a branch with work the card does not describe;
- an `azd up` or deploy running, or Azure resources left running that cost money;
- a background agent, Monitor or wake-up that dies with this session and matters.

If one is not finishable, tell John: a numbered list of what is open, your recommendation for each
(finish first / park on the card / hand over live), and wait for his word.

## 2 · Close out: make every open thing durable

Do each, or write "none" for it in the doc:
1. **Code:** merge it (`/nis-implement` steps 7-9) or PARK it: on the card, its branch, worktree,
   clean or dirty, open PR and its state, the NEXT step, and whether it needs John's word.
2. **Cards In Progress:** each one waiting on John says WHAT at the bottom of the card.
3. **Promises and decisions:** anything John decided, or you promised him or another lane, that is not
   on a card yet gets CARDED now (quoted heredoc, under card-lock), never only listed in the doc.
4. **Evidence:** files a card or disposition cites move out of the scratchpad into the repo (committed
   with the card's PR, e.g. `docs/evidence/<NIS-N>/`). A scratchpad dies with the session.
5. **Background work and Azure:** stop it, or name it in the doc as inherited (what, where, how to
   stop). Paid Azure resources left running are named with what they cost per hour.
6. **Memory:** a non-obvious lesson not in the repo, CLAUDE.md or a card goes in one memory file
   (update an existing one first). Most sessions add none.

## 3 · Write the handoff doc and commit it

`docs/handoffs/HANDOFF-<YYYY-MM-DD>-<lane lowercase>-<last 2 chars of your session name>.md`, from
[handoff-template.md](handoff-template.md). Every section filled or "none". **About 100 lines at most:**
a MAP to the cards, never a copy of them.

Commit it on `main` from the root checkout (the successor looks for it there), as a board-style commit:

```bash
git -C <root> add docs/handoffs/HANDOFF-….md
git -C <root> commit -m "<Lane> handoff: <name> -> next agent" -- docs/handoffs/HANDOFF-….md
for i in 1 2 3; do if git -C <root> push origin HEAD:main 2>&1 | tee /dev/stderr | grep -q rejected; then git -C <root> pull --rebase --autostash origin main; else break; fi; done
f="docs/handoffs/HANDOFF-….md"; git -C <root> fetch -q origin main && git -C <root> diff --quiet origin/main -- "$f" && [ -z "$(git -C <root> status --porcelain -- "$f")" ] && echo PUSHED || echo "NOT PUSHED: stop and say so"
```

## 4 · Tell John, then WAIT

First read back what your successor will find: `tools/lanes/claude-lane --holder <Lane>` names YOU,
LIVE, and your doc is on `origin/main` (`git log -1 --format=%h origin/main -- <doc>`).

One short message: the doc's path and sha, what is in flight, anything he owes a word on, and "start
the next agent with `/nis-pickup <Lane>`". Then start NO new work. You exist now to answer.

## 5 · Mentor the successor

It will ask for the doc, then send a RESTATEMENT in its own words:
- **Correct every difference** between its restatement and what you know; "agreed" is not an answer.
- Something it asks that exists only in your context: put it on the CARD (append, quoted heredoc,
  under card-lock, committed), then answer with the card id.
- Name which worktrees, branches and PRs are now its to own.
- Batch: one reply per message it sends.

## 6 · Let go, only after it has claimed

```bash
tools/lanes/claude-lane --holder <Lane>     # must name the SUCCESSOR's session, not yours
tools/lanes/claude-lane --release <Lane>    # with a successor in place it REFUSES ("held by …"): that refusal is the confirmation
```

Last message to John: "handed <Lane> to <name>; this session can be closed." Do not ping other lanes.

**No successor coming** (John says so): after step 4, `tools/lanes/claude-lane --release <Lane>` as
your last act, so the roster reads VACANT.

**The successor never arrives or goes silent:** you still hold the lane. Tell John; never release on
a guess.
