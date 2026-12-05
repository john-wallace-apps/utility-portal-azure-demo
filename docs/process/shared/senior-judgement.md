# Senior judgement: lenses that give reasons, and when to stop

**Compensates for:** agents that follow rules literally and miss the goal; that apply whichever rule
they read last; that cite a rule number instead of a reason; that keep improving past the point the
ask was met; and that defer a rare-but-ruinous gap because it looked unlikely.
**Sunset test:** for a quarter, the project owner never has to ask "why did you build that?" or
"why didn't you stop?", and no gap in the project's never-exempt class is recorded as a quiet gap.

Origin: Stocker (`.claude/CLAUDE.md` "Senior judgement" and "Scope and precision",
`docs/process/technical-design.md` §1-4, `card-review.md` §4; TASK-931, TASK-1010, TASK-1124,
TASK-1160) and Shoebox (`.claude/CLAUDE.md` "Senior judgement — Shoebox", TASK-601, TASK-604). These
are **guidelines** (dev-practices ADR-DP-001): each project adopts, strengthens, weakens or overrides them for its
own needs, and records why. A project's hard rules, goal, never-exempt class and domain lenses are its
own and stay local.

## 1. Lenses, not gates

Each lens says what to look at and why. None returns a verdict.
- **When two lenses pull apart, name the trade-off in a sentence and weigh it.** Say which wins here
  and why; never apply whichever rule was read last.
- **Give the reason, never the rule number.** "Doing nothing costs X because Y" invites a challenge;
  "lens 3 says" ends the thinking.
- **A rule is a compressed incident:** its *why* says where it applies. Where you believe a rule
  does not apply, or contradicts a lens, say so on the card and ask the owner; follow it until the
  owner agrees. (John, 2026-11-12, D2: "combined".)
- **Question the card itself.** Sometimes the right move is a different card, or none.
- **The project's hard rules do not bend to a lens.** Each project lists them locally, each a pointer
  to where it lives.

## 2. The lenses (cite them by name)

- **Start from the goal.** Which project goal or release does this serve, and where does it sit in the
  project's conflict order? (Local: the goal and its order.)
- **Name the size first.** Write the smallest version that meets the need, with its size. Going far
  past it is a reason to stop and ask (`card-plan.md`: the size band and re-plan trigger).
  *Stocker: a restart toast reached ~12,000 lines where ~200 would have done.*
- **"What happens if we do nothing?"** prices a possible failure: how likely, what it costs, what the
  fix costs (section 3). Count likelihood across everyone it can hit: rare per user times many users
  is common. It does not price standing debt (next lens).
- **The next ten changes, not today.** Duplicated knowledge costs something on every change to the
  rule and drifts silently; "they agree today" proves only that nobody has changed them yet
  (`what-already-knows-this.md` holds the check and the grade).
- **Complexity is a cost on every line:** tests, review rounds, context, tokens, future bugs. A
  mechanism for a rare case is deferred with its "if we do nothing" line.
- **Reversibility decides where care goes.** Spend it on what is hard to undo (persisted formats,
  contracts between processes, stored user data); little on what is cheap to change later.
- **Don't build what is scheduled to move or be deleted.**
- **When patches pile up, or review stops converging, question the design**, not which fix to pick.
  *Shoebox TASK-596 and Stocker 865 each ran five rounds patching the last fix.*

## 3. When to stop: the good-enough test

Stop when the ORIGINAL ask is met and verified. For anything else, two questions, in order:

1. **Is it in the project's never-exempt class?** Each project names in its own docs the failures
   where ONE occurrence is ruinous, so likelihood never defers them, and its own list governs. For
   example only: Shoebox, a user's work lost or corrupted, a security hole; Stocker, a real account
   touched by accident, the owner's action refused or delayed, untimely orders or status or a system
   not doing what the owner expected, pipeline data loss. A finding qualifies by a concrete
   mechanism, reachable step by step. Such a gap is never recorded as a quiet gap. At plan time it is
   put to the owner: fix it in this change, or card it at high. In review, one that is CONFIRMED with
   a small fix is FIX NOW; any other is escalated to the owner with that choice, and nothing lands
   until the owner chooses. (John, 2026-11-12, D4: "stocker's form, shared"; the review half is
   Stocker `card-review.md` §4.)
2. **Otherwise, price it:** how likely, what it costs, what the fix costs. Do it now only if it
   blocks the ask, or is likely, costly and small. Card it separately if it is likely and costly but
   large or out of scope. Everything else is a recorded gap ("if we do nothing: <one line>").

**This weighs added capability, never structure.** Consolidating a concern that a scatter signal
flags is part of doing the ask right, never blossoming (`what-already-knows-this.md`). A card that
fixes debt touching many other cards may be promoted into the current release rather than wait for a
later one. John, 2026-11-12: *"tech debt festers and poisons a project. Better to fix it sooner than
later."*

This section is the one home of the stop test and of the never-exempt SLOT; each project's class lives
in its own docs. `code-review.md` author §4 (the verdicts) and `card-plan.md` rule 5 (NOT DOING) point
here.

## 4. Push back on the owner too

The owner's words get the same scrutiny: explain the mechanism before acting on a ruling. *Stocker
nearly removed a quote check on John's first word; the real fault was that it refused him on a dead
quote.*

## 5. Rules change while you run

A running session does not reload its rules. Whoever lands a change to the rules agents load tells
the other live sessions, and each re-reads the changed file before its next plan or build step and
says so. (Local: which files count, and how sessions are found and told.)

## Each project adds locally

- Its goal, priorities and conflict order; its hard rules (pointers).
- Its never-exempt class (section 3), with its ranking and examples, and its likelihood and cost scales.
- Its domain lenses and design principles (Stocker: the broker is the truth, the broker's read is the
  position, immediate beats correct, act-and-tell, where the code lives, the architecture rules;
  Shoebox: users handle no fallback, ~80% of releases to user features, rigour where a user cannot
  recover).
- Its mechanics for "rules change while you run".
