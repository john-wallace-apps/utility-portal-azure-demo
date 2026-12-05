---
id: NIS-1
title: >-
  Port the process tooling from Stocker: lane roster, card-lock, ready script,
  counsel and reviewer agents, skills
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:46Z'
labels:
  - sat
  - foundation
dependencies: []
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-4, NIS-5, NIS-6, NIS-7.
Lane: Platform. Risk flag: unflagged. Counsel: yes. Plan on this card before code.

Gives this repo the machinery the other cards' process assumes: lanes, safe board edits, the counsel, the reviewer and the per-card skill.

Port from `~/Desktop/Developer/Stocks/Code/stocker-v2` (read from local `main`) and adapt names, paths and the board prefix (`NIS-`):

- `tools/lanes/`: `lanes.py`, `claude-lane`, `resume-lane`, `compact-reorient` (SessionStart hook), `install.sh`, with their tests. **Not** `holds.py`, `incidents.py`, `schedule.py`, `collision-check` (Stocker's restart rules; no equivalent here). Roster file under `~/.claude-data/utility-portal-azure-demo/`.
- `tools/board/card-lock`, and a new `tools/board/ready.sh <Lane> [N]`: the lane's cards whose `dependencies:` are all Done, in ordinal order.
- `.claude/agents/`: `counsel-investigator`, `counsel-user-advocate` (from `counsel-trader`: the customer, the ops clerk and the demo audience), `counsel-risk`, `counsel-architect`, `counsel-pragmatist`, `counsel-operator`, `counsel-security` (from `counsel-compliance`), and `reviewer`. Point their checklists at this repo's docs (`docs/process/counsel.md`, `docs/process/card-review.md`, the never-exempt class).
- `.claude/skills/`: `nis-implement` (from `stocker-implement`, keeping worktree, plan, counsel, tests to the risk flag, independent review, dispositions, Done; replacing fast-forward landing with Shoebox-style PR per card, and dropping restarts and private-commit), `nis-counsel`, `nis-pickup`, `nis-wrapup`.
- Update `docs/process/lanes.md` to remove the "until NIS-1" stopgaps.

First, if `.claude/CLAUDE.md` does not exist yet, follow `setup/README.md` (the planning session could not write into `.claude/`).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 setup/README.md has been run: .claude/CLAUDE.md and .claude/rules/messages-to-john.md are in place and setup/ is gone
- [ ] #2 claude-lane, resume-lane and compact-reorient work for this repo, with their ported tests passing
- [ ] #3 tools/board/card-lock serialises card edits; tools/board/ready.sh <Lane> lists only cards whose dependencies are all Done, in ordinal order
- [ ] #4 The seven counsel agents and the reviewer agent exist, adapted to this repo's docs and never-exempt class
- [ ] #5 nis-implement, nis-counsel, nis-pickup and nis-wrapup skills exist; nis-implement lands by PR per card
- [ ] #6 docs/process/lanes.md no longer carries the stopgap roster table
<!-- AC:END -->
