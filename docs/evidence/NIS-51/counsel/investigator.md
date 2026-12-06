# NIS-51 (split a Deploy lane off Platform) — Investigator, rules mode

2026-12-05, against commit 8c7b7e4 in wt/NIS-51; origin/main = dfeb489. The branch is 1 commit ahead and 2 behind: it forks at 8b2987f, before b97276a (NIS-51 In Progress) and dfeb489 (NIS-51 plan). So the worktree's copy of the NIS-51 card still reads `status: Platform` with no plan. The commit does not touch that file, so a merge keeps main's copy.

## Claims checked

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | John said "yes" to a Deploy lane | UNCHECKABLE | Relayed by the Coordinator and pasted by John; no first-hand record in the repo. John can confirm. |
| 2 | config.yml gains `Deploy` after `Platform` | CONFIRMED | diff: `["UI","Services","Data","Platform","Deploy","In Progress","Done","Later"]` |
| 3 | Six cards moved, status Deploy, assignee deploy, order kept | CONFIRMED | frontmatter read: NIS-25 4200, NIS-26 4500, NIS-28 4700, NIS-34 4800, NIS-27 4900, NIS-30 5000, all `Deploy`/`deploy`; ascending ordinal = the Coordinator's order. `READY_BOARD_DIR=<wt>/backlog/tasks tools/board/ready.sh Deploy` prints NIS-25 only. |
| 4 | NIS-24, 22, 31, 32, 46 stay Platform; NIS-23 is in UI | CONFIRMED | NIS-22/24/31/32/46 `Platform`/`platform`; NIS-23 `UI`/`ui`, ordinal 1000. |
| 5 | nis-pickup stops on an unlisted lane | CONFIRMED | SKILL.md line 8 "None, or anything else: say so and stop"; Deploy now listed. |
| 6 | ready.sh lists lanes only in usage text | CONFIRMED | lines 5 and 9 only; no validation; ran with `Deploy` successfully. |
| 7 | "tools/lanes accepts any lane name (no validation list)" | CONFIRMED | `grep` for lane names in tools/lanes/lanes.py, claude-lane: only a comment (line 31). |
| 8 | Lane names live in 6 places, none else | STALE (incomplete) | Also: `docs/architecture/architecture.md:178` "infra/ Bicep + azure.yaml (azd) (Platform lane)" and `:26` "Gateway — nginx locally, APIM in Azure — Platform" (unchanged by the commit); `dev-practices.json:88-91` review-card create args `-s Platform -a platform`; `.claude/CLAUDE.md:117` "one Playwright test ... (NIS card in the Platform lane)", but that card, NIS-23, is now in UI (pre-existing, not caused by NIS-51). README `lane-stack.sh up <lane> # ui \| services \| data \| platform` (no Deploy block, matching NOT DOING). |
| 9 | Size: ~15 prose/config lines + 6 frontmatter edits; re-plan trigger "a seventh file" | CONFIRMED with note | `git show --stat`: 13 files, +33/-28. Six non-card files were planned; the commit touches seven, the 7th being `docs/journal.md` (the Definition of Done requires it). The journal entry also holds an NIS-45 follow-up line, which is outside NIS-51's scope. |
| 10 | azure.yaml and the deploy workflow exist | Not yet | `ls`: no `azure.yaml`; `.github/workflows/` holds `ci.yml`, `codeql.yml` only. `infra/` exists (dev-servicebus.bicep, modules/), created by NIS-33 (7952cd8, Platform, Done). |
| 11 | Operator seat not triggered | CONFIRMED | counsel.md:30 Operator = Azure resources and deploys; the diff touches none. |

## What the material leaves out (facts)

- **The deploy card must edit Platform-owned paths.** NIS-28's note (line 37) says the deploy workflow card adds `actions` to `.github/workflows/codeql.yml` and its check to `.github/rulesets/main-merge-gate.json` (John re-applies the ruleset, a gated step). Under the new row, both stay with Platform ("`.github/` except the deploy workflow"). lanes.md: such a path is edited "only through a seam card or with that lane's agreement on the card".
- **Notes on open cards still say "ask Platform" about infra/.** NIS-17 (Services; Mock CIS dead-letter count), line 50: a new reader rule is "one entry in infra/dev-servicebus.bicep's queueRules (and the same in NIS-25): ask Platform." infra/ is now Deploy's.
- **Shared Bicep module across the split.** `infra/modules/servicebus.bicep` (from NIS-33) is reused by the local/dev namespace and by NIS-25 (Azure); both are under `infra/`, so Deploy owns them both, including the dev namespace `infra/dev-servicebus.bicep`.
- **Cross-lane dependencies after the move.** NIS-30 (Deploy) depends on NIS-22 (Platform). NIS-31 and NIS-32 (Platform) depend on NIS-30 (Deploy). NIS-26 depends on NIS-21; NIS-34 depends on NIS-6 (Data).
- **Review cards are created in Platform.** dev-practices.json `review.create` args put review cards in `-s Platform -a platform`; this file is synced by dp-sync and is not edited in place.
- **No roster entry or handoff doc for Deploy yet.** The roster (`~/.claude-data/utility-portal-azure-demo/lanes.json`) takes any name; `/nis-pickup Deploy` with no holder falls to the newest-handoff-doc path, and no Deploy handoff exists (the plan's NOT DOING says so).
- **Inherited rules the change touches:** CLAUDE.md "Rules change while you run" (live lane holders re-read changed `.claude/**` / `docs/process/**`); "Whoever lands a change under .claude/ refreshes the shared root" (`fetch` + `merge --ff-only`); "A bulk board edit across many cards goes through a PR" (the plan follows it: card moves in the PR, not board commits). Reason given in CLAUDE.md for the PR rule: card-lock and board-commit are one file at a time.
- **Concurrent edits:** the forest tool is not adopted here. Open cards whose files the PR rewrites: the six moved cards (any lane's board commit to them before merge conflicts). Of the open cards that name `lanes.md`, `backlog/config.yml` or `.claude/CLAUDE.md`, only NIS-14 (Account Service requests API, In Progress) does. Its line 290 says lanes.md is left out of NIS-14 and handled by NIS-45 (Done). Every other card that names them is Done.
