# Journal

Append as you work: date and time started, card id with a one-line synopsis, issues found, useful
discoveries. Summary level. Newest at the bottom.

## 2026-12-05 (planning, Claude in claude.ai)

- Planned with John: PRD-lite, architecture, ADR-001 to ADR-007, contract drafts, process setup,
  board. UI design and whiteboard as Claude artifacts (links in `docs/implementation-handoff.md`).
- Decisions: lanes UI/Services/Data/Platform; Senior Counsel adopted; PR per card on a public repo
  (CodeQL and branch protection are free only on public repos); never-exempt class defined.

## 2026-12-05 (NIS-1, Platform)

- 00:40 NIS-1 (port Stocker's process tooling): lane roster (`tools/lanes/`), `card-lock`, new
  `ready.sh`, seven counsel agents and the reviewer, skills `nis-implement`, `nis-counsel`,
  `nis-pickup`, `nis-wrapup`. John reviewed the plan in place of the counsel (this card creates it).
- Holds removed from `lanes.py` and `compact-reorient`; nine holds-only tests dropped, two added
  (the roster default, two worktrees sharing card-lock), six for `ready.sh`.
- Found: Stocker's `install.sh` would overwrite `~/.local/bin/claude-lane`, which serves Stocker, so
  the tools run by path here. The checkout's folder is still `NiSource-interview`, so the roster
  name is pinned to `utility-portal-azure-demo` in the wrappers and `.claude/settings.json`.
- 01:50 NIS-1 review rounds 1-3 all found holes in the hand-written board-commit/push confirmation.
  John's round-4 design: one script, `tools/board/board-commit.sh`, under card-lock, stop on any
  failure, verify ancestor + file on origin. 11 throwaway-clone tests (lock busy, rebase stop,
  mistyped path, nothing to commit, rejected-then-retried push, push error, re-run, not on main).
