# The Senior Counsel: standing perspectives that advise where plans and rules are made

**Compensates for:** cards that are slippery slopes (each step reasonable, the sum gold-plated), and
agents that follow the most specific sentence they read, so that adding rules adds more slopes; and,
the other way, piles of patches on a concern nobody owns. A few standing perspectives looking at the
whole do what more rules cannot.
**Sunset test:** for a quarter, the counsel's syntheses change no plan that the planning agent alone
would not have changed, measured by its own record (§5). Then it has been absorbed: retire it, or
keep only the Investigator.

Origin: Shoebox (`docs/process/counsel.md`, ADR-SB-032, TASK-603) and Stocker (`docs/process/counsel.md`,
TASK-1094, adapted from Shoebox; calibration closed 2026-11-14 on 19 cards, TASK-1158). These are
**guidelines** (dev-practices ADR-DP-001): each project adopts, adapts or overrides them and records why. Seat
checklists (the agent files), domain seats, triggers and the skill that convenes the counsel are each
project's own and stay local.

## 1. What it is

- **It advises; the project owner decides.** It is not a gate on ordinary cards.
- **What it optimizes:** harm avoided and waste avoided (the wrong thing, or too much of it), per
  token, on important work. A seat earns its place only by catching what no other seat catches, on
  cards the project actually builds. Large teams gold-plate; the counsel itself is a slope to watch.

## 2. Who sits

**The Investigator runs first, every time.** It is a step, not a seat: it checks every number and claim
the plan, design or rule rests on against the code, the board and git as they are today, says when each
was measured, and recommends nothing. Its report goes to every seat; a split on facts goes back to it
with the exact question. (John, 2026-11-09: "the Investigator's role is to make sure that the agents
have facts rather than memories or guesses." In Stocker, most early disagreements turned on stale or
assumed numbers.)

**The core seats sit on every counselled card.** Shared names (John, 2026-11-09); a project may keep a
local label for the same role.

| Seat | Stands for | Guards against |
|---|---|---|
| **User advocate** | the user and the project's goals (Stocker's label: Trader) | work that is not the next thing; features for hypothetical users; friction on the user's own actions |
| **Risk steward** | the paths where harm cannot be undone (the project defines its disaster) | irreversible harm, AND fear-driven ceremony (checks, confirms, state) on what can be undone |
| **Architect** | properly factored code; tests where the risk is | "do nothing" as an excuse for debt; duplicated knowledge |
| **Pragmatist** | shipping | over-engineering, scope creep, review loops that fix the last fix |

**Optional seats**, added by a trigger the project writes down, never by taste: **Operator** (processes,
deploys, restarts, streams, background jobs), **Business** (revenue or cost decisions), and each
project's domain seats. At most two per card; more means the card should be split.

**Not seats, on purpose:** QA (the post-build reviewer, `code-review.md`); UX (the User advocate).

## 3. How every counselor works

- **Weigh trade-offs; never a verdict without its cost.** Name what each option costs, including doing
  nothing.
- **Watch the slope, not only the step, both ways.** Look at the sum of what the card adds, and ask
  whether a senior developer racing to the goal would build it now; and whether it is one more patch on
  a concern with no home (`what-already-knows-this.md`), whose answer is to encapsulate, not a smaller
  patch. This applies to the owner's requests too.
- **"What happens if we do nothing?" decides WHICH work is done now, never HOW WELL.** Deferring a rare
  edge case is judgement; skipping proper structure (a copied rule, a missing test on a risky path) is
  debt, not deferral.
- **Argue from evidence**: the project's cards, code and measurements, with numbers and their dates. Say
  when you are guessing. Use the Investigator's corrections.
- **Stay in your seat.** A seat that restates another's point adds tokens, not judgement.
- **Prefer deleting a rule or mechanism to adding one.** A proposal that adds one names what it
  replaces, or says why nothing can go. Propose at most three changes, ranked.
- **Steelman the other seats, and say what would change your mind.**
- **Be brief.** At most a page: your read; the smallest version that is right, with a rough size; a
  slope verdict; your recommendation; what would change your mind.
- **Read-only, by instruction.** Seats hold a shell, which can write; this rule binds it. No edits,
  commits, pushes, card edits, PR or card comments, restarts, or calls to live services, and nothing
  that writes to a real checkout (a shared one included), a local database or the issue tracker.
  Reading them is the Investigator's job. Write only the report file the prompt names.
- **Deleting or weakening a safety rule names its incident, and why that incident can no longer
  happen.** The name alone is not enough: a rule whose incident can still happen is still doing its
  job. The synthesis flags it to the owner as a **safety split**.

## 4. When it is convened

Each project writes its own table; these are the shared rows.

- **Rule, principle or process changes:** the synthesis is the **single second reader**, in place of
  review rounds (`code-review.md`, "A change to rules or process"). A rewording that keeps the meaning
  needs one reader, not the counsel. A new or changed command an agent will run (a git, push, delete,
  migrate, restart or deploy step inside a skill or rule file) counts as code and still gets a review
  round (both projects already say so).
- **Designs** that are large or hard to undo, before code.
- **Flagged or hard-to-undo card plans**, by the project's flag (`code-review.md`, "When it runs").
- **None** on work that is urgent but not important, or neither; and none before a fix that unblocks
  the owner's live use today (counsel it after landing if it changed a rule or a risky path).
- **One counsel per card:** a card counselled at its design is not counselled again at its plan unless
  the design changed.
- **Calibration (a method, not a standing rule):** to learn where the counsel pays, a project may
  counsel a wider set of cards for a fixed window (two weeks or 20 cards served both projects), then
  apply an exit test written down before it starts. Both ran one: Shoebox kept counsel on triggered
  plans only; Stocker kept every seat (each had kept findings no other seat raised) and stopped
  counselling unflagged plans (none had needed it).

**Cost** (Stocker, measured 2026-11-01): the Investigator ~120-160k tokens, a seat ~80-90k, the
synthesis ~30k: about 500k for a core run. Price a counsel run against what it can catch.

## 5. The record

Each synthesis goes **on the card** it reviewed (for a rule change, the card that carries it), headed
`## Senior Counsel — <mode> (<date>)`, with an explicit **Dropped** list (every seat proposal not kept,
with its reason in a phrase), and ending with this block (Shoebox, John 2026-11-09; shared, John
2026-11-14):

```
changed:
- kind: risk | defect | scope-cut | scope-add | test | wording · else: user | nobody | tests | code review · seat: <who> · <what changed, one line>
became: <rule / lint / template / trigger / nothing>
counsel paid: <written at Done>
```

- **One line per change**, never wrapped, fixed fields first; `changed: none` when it changed nothing.
- **`else`** is where the problem would have surfaced without the counsel: `user` or `nobody` is where
  the return is; `code review` means it only moved a finding earlier.
- **`seat`** is the raiser's agent-file name (`investigator` for the Investigator), so each seat's
  return is counted by a grep, not judged afterwards. (Stocker's tally without this field took 33
  judgement calls over 19 cards.) A renamed seat is mapped when the count is read.
- **`counsel paid`**: at Done, the implementer replaces `<written at Done>` with whether a change
  mattered in the build, the review or after it, in a phrase. It is the one line that measures return.
- A project may add its own closing lines to the block, before or after `counsel paid:` (Shoebox:
  `user-facing:`; Stocker: `now-item:`); the greps are line-anchored, so order does not matter.

There is no separate log; greps over the board read it: headings (`^## Senior Counsel —`, one card can
carry several), `^counsel paid:` (one per review), and `^- kind: ` (every change, by seat).

**The owner sees a synthesis only when it splits on values, flags a safety split, or changes the
plan;** otherwise it stays on the card.

## Each project adds locally

- Its seat agent files (the checklists), local labels, domain seats and their triggers.
- Its convened table, its flag, and the skill that runs the counsel.
- Its closing record lines, its measured cost, and any periodic reads the counsel feeds.
