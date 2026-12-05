---
name: nis-counsel
description: "Convene this project's Senior Counsel on a card plan, a contract or a rule change: the Investigator first, then the core four seats (User advocate, Risk steward, Architect, Pragmatist) plus up to two situational seats by trigger (Operator, Compliance and security), then one synthesis on the card. Use for '/nis-counsel <card>', 'ask the counsel', when nis-implement step 2 calls for it, and as the second reader of a change to .claude/** or docs/process/**. Advises; John decides."
---

# Convene the Senior Counsel

The practice is `docs/process/shared/senior-counsel.md`; this project's local page (who sits, the
triggers, when it is convened) is `docs/process/counsel.md`. Read both first; this skill is the
procedure, not a copy. Ported by NIS-1 from Stocker's `stocker-counsel`.

## 1 · Mode, inputs and seats

- **Mode:** `plan` (a card's Implementation Plan), `contract` (a contract under `docs/contracts/` or
  `contracts/`, for a seam card), or `rules` (a change to `.claude/**` or `docs/process/**`).
- **Inputs:** the card path; the plan, contract or diff at a named COMMIT (`git show <sha>:<path>`),
  so every seat reads the same bytes; John's words that bear on it, copied from the card.
- **Seats:** the core four always. Add a situational seat when its trigger in `counsel.md` applies, at
  most two. Write the chosen seats and their triggers at the top of the synthesis.
- **Confirm the agent types are loaded** (`counsel-investigator`, `counsel-<seat>`) in this session's
  agent list. A session started before NIS-1 landed does not have them: spawn `general-purpose` with
  "follow .claude/agents/counsel-<seat>.md as your instructions", and say so in the synthesis.

**Before spawning anything, and after the last seat reports:** `git status --porcelain` and
`git rev-parse HEAD` in the card's worktree. Anything changed besides the report files is a seat that
broke read-only: find and undo it before committing, and say so in the synthesis.

## 2 · The Investigator, first

Spawn `counsel-investigator` with the mode, the inputs and its report file
(`docs/evidence/<NIS-N>/counsel/investigator.md` in the card's worktree). Wait for it. Its report
goes to every seat.

## 3 · The seats, independently, in ONE message

Spawn every chosen seat in a single message, so none sees another's view. Each prompt carries ONLY:
the mode; the inputs; the Investigator's report path; its own report file
(`docs/evidence/<NIS-N>/counsel/<seat>.md`). **Do not brief them** with your own view of the card.

## 4 · The synthesis: one pass, no loop

At most a page, appended to the card's notes under `tools/board/card-lock`, headed
`## Senior Counsel — <mode> (<date>)` (shared §5):
- **Seats:** who sat and why (the triggers).
- **Facts:** the Investigator's corrections that changed anything.
- **Agreement:** what every seat saw.
- **Splits:** each side in one line, labelled **FACT** (name who checks it) or **VALUE** (John decides).
  A softened rule on the never-exempt class (`docs/process/card-review.md` §1) is a **SAFETY SPLIT**.
- **Slope:** does the sum gold-plate, or pile patches on a concern with no home?
- **Recommendation** and **the smallest change**, ranked. When the Investigator's inventory shows an
  ignored source or a second holder, also state the RE-FRAME (the Architect's shape) beside the
  smallest patch, and which you recommend.
- **Dropped:** every seat proposal not kept, with its reason in a phrase. A Risk or Security finding
  in the never-exempt class is never dropped silently: dropping it is a SAFETY SPLIT for John.
- **Mechanism:** if this gap recurs, the cheapest fix (rule, template line, trigger, or nothing).
- The closing `changed:` / `became:` / `counsel paid:` block of shared §5.

The seat reports are committed with the card's PR (they live in its worktree); the card note is a
board commit on `main` through `tools/board/board-commit.sh`. **Bring it to John only** when it splits
on values, flags a safety split, or changes the plan; questions at the end, numbered, each with a
recommendation (`.claude/rules/messages-to-john.md`).

## 5 · What it is not

- Not a gate: it advises, and a card it does not cover does not wait for it.
- Not a review loop: one pass. John's decision closes it.
- Not a reason to add rules: its first preference is deleting or rewriting one.
