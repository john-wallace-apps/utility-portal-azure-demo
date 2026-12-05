# The card plan: what every plan carries before the first line of code

**Compensates for:** agents that start coding from the card's title and discover scope, size and
trade-offs in review, one round at a time; plans that verify what they SAY and never list what they
leave out; work that blossoms because nobody wrote down the smallest version or a point to stop.
**Sunset test:** for a quarter, no card crosses its re-plan trigger without a re-plan, review finds
no code beyond the plan that the plan should have named, and John never has to ask "why is this so
big?".

Origin: Stocker (`docs/process/technical-design.md` §5, TASK-931/1010/1124) and Shoebox
(`/shoebox-plan` §5, TASK-601/679/715), which share the size band, NOT DOING and re-plan trigger
almost word for word. Projects keep their lenses, design principles, worked examples and where the
plan is stored locally, and point here.

## Rules

1. **Every card gets a plan before code**, on the card itself (the project says where and how it is
   committed). It is where the project owner's judgement is cheapest: the owner reviews the plan, not the
   diff.
2. **First ask whether the card is still wanted.** "What happens if we do nothing?" decides WHICH
   work is done now, never how well; a card that fails it is proposed for Later or closing, to the
   project owner, instead of planned. That question never parks the project's never-exempt class
   (rule 5).
3. **A design decision the plan did not cover is a stop-and-re-plan moment**, not a judgement call
   made mid-build.
4. **The reviewer reviews against the plan** (`code-review.md` rule 3): code beyond it is a finding; a
   gap under NOT DOING is not.
5. **NOT DOING cannot exempt the project's never-exempt class** (the test: `senior-judgement.md` §3;
   each project names its class in its own docs). Listing such a gap under NOT DOING does not make it
   acceptable: it is put to the owner (fix it in this card, or card it at high).

## The fields

Every plan carries these, except the three marked **(M and up)**, which a small (S) card may omit
(John, 2026-11-10: "agreed"; Shoebox TASK-751 found small and low-risk cards gained little from
counsel review). One line each is fine for a small card; a field that does not apply says so in a line
("none: <why>") rather than disappearing.

- **Scope**: the smallest version that meets the need, in a paragraph, and what "done" means. *For:*
  the yardstick that review and the re-plan trigger measure against.
- **The goal it serves** **(M and up)**: which project goal or release this advances. *For:*
  the first question when two concerns pull apart.
- **Approach**: what changes, and where each piece lives. *For:* the reviewer and the next agent can
  see the shape without reading the diff. Each project adds locally its rule for where code lives.
- **Options considered** **(M and up)**: two or three, with the
  trade-off that decided it. *For:* the strongest alternative is on the record when the choice is
  questioned.
- **Reversibility**: what here is hard to undo (persisted formats, contracts
  between processes or lanes, stored user data) and the care it got. *For:* care goes where a revert
  does not undo the mistake.
- **What already knows this**: the inventory of `what-already-knows-this.md` §1. Always present: a card that holds or decides no
  fact says so in one line ("holds or decides no fact: <why>"), because the written why is reviewable
  and silence is not. *For:*
  the premise check; this file does not restate it.
- **Forest signals and grade**: run the forest tool and grade by `what-already-knows-this.md` §2-3.
  *For:* scattering is measured, not judged. Each project adds locally its guards on the answers and
  where a carded MAJOR is placed.
- **Debt** (every card, small ones too: John, 2026-11-09, "I don't like tech debt to fester"): what this adds or removes (duplicated knowledge, a patch pile, a
  second holder). *For:* debt priced by "the next ten changes", not today's state.
- **NOT DOING**: each known gap, with one line: *if we do nothing: <what happens, to whom>*. *For:*
  the gap is a decision on the record, so review does not re-raise it as a finding (rule 4, rule 5).
- **The way out**: if the plan refuses the user something (blocks an action,
  disables a control, holds them on a page), name how they get out and test that path, not only the
  refusal. *For:* a refusal with no exit strands the user, and only the plan sees it whole.
- **Other handlers on the same event** (only when the card changes input handling): if the plan changes how a click, drag,
  key or touch is handled, name every other handler on that event the change makes reachable and how
  they compose. *For:* review otherwise finds them one round at a time.
- **Conflicts with the project's principles** **(M and up)**: any assumption in the card that
  conflicts with a project principle (its named list: Stocker's Senior judgement and lenses, Shoebox's
  Senior judgement items and Hard rules), and what changes. A conflict goes to the project owner with the
  plan. *For:* the card's own premise gets the same scrutiny as its code.
- **For the implementer**: the invariants and risks THIS card touches, picked
  from the project's implementer checklist plus anything specific. *For:* what must not be lost while
  building, in one place the reviewer also reads.
- **Size band**: S up to 100 lines, M 101-300, L 301-1,000; over 1,000 goes to the project owner
  before any code. Give the band; point estimates run low. *For:* a stop signal that does not depend
  on the author noticing. What counts is below.
- **Re-plan trigger**: about 2x the band in code lines, or review not converging (round 3). *For:*
  the point to stop and rethink, set before anyone is invested. **A re-plan** stops the build, starts again from the "what already knows this" inventory, never
  from the last plan's frame ("encapsulate first" is a valid outcome, not a failure), and the project
  owner agrees the revised plan before code continues.

## What the size band counts

1. **Source CODE lines only**: added or removed lines that are not comments, not blank, not in a test
   file, and not board, generated, built or lockfile content, over the card's range against main.
2. **Count with `tools/card-size`** (the project's adopted copy), never by hand. Its config
   (`dev-practices.json` `config.paths`) is the one copy of what is a test, a comment and an
   exclusion.
3. **Comments and tests are reported beside the band, never banded.** They explain intent, and
   nothing should reward cutting them to fit. Whether they are adequate is judged in review against
   the risk flag (`code-review.md` "When it runs"), not by count.
4. **Evidence is its own row**: analysis under the project's evidence directory is reported beside the
   band, never as code. A card whose deliverable IS the analysis (a research card) sizes its band by
   the evidence row instead.
5. **At Done, record planned against actual**: `Size: planned <band> -> actual <code> code /
   <comment> comment / <test> test` (plus any row the project reports).

## Each project adds locally

- Its domain lenses and design principles, beside the shared `senior-judgement.md`, which a plan cites by name.
- Where the plan is written and committed, and any card-format mechanics (lock, board, file).
- When its counsel reviews the plan, and when a separate design review is required before build.
- Its never-exempt class (`senior-judgement.md` §3; rule 5 here), its rule for where code lives, its forest-answer guards and
  refactor placement, and its implementer checklist.
- Domain-specific plan fields, and a short worked example of a plan in its own vocabulary.
