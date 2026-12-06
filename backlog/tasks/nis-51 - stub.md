---
id: NIS-51
title: >-
  Split a Deploy lane off Platform: board status, lanes.md row, CLAUDE.md, move
  the Azure chain
status: In Progress
assignee:
  - platform
created_date: '2026-12-06 02:45'
updated_date: '2026-12-06 02:51'
labels:
  - sat
dependencies: []
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform (docs/process/**, .claude/**, backlog/config.yml). Rule change: counsel in rules mode; size S. Taken before NIS-48.
John, 2026-12-05 (relayed by the Coordinator, pasted by John into Platform's session): "yes" to splitting a Deploy lane off Platform for the Azure chain.
Ask (Coordinator's list): 1. backlog/config.yml: status Deploy after Platform. 2. lanes.md: a Deploy row, assignee deploy, owning infra/, azure.yaml and the deploy workflow NIS-28 adds under .github/workflows/; Platform keeps CI, compose, local/, tools/, .claude/, docs/process/; drop the "Deployment sits inside Platform until Monday" line. 3. .claude/CLAUDE.md: four lanes -> five, with Deploy (assignee deploy). 4. Move NIS-25, NIS-26, NIS-28, NIS-34, NIS-27, NIS-30 to status Deploy, assignee deploy, keeping their order. NIS-24, NIS-22, NIS-31, NIS-32, NIS-46 stay in Platform; NIS-23 has moved to UI.
Done: merged through one PR; live lane holders told; root refreshed; John told Deploy is ready to pick up.
If we do nothing: the Azure chain (Monday's demo path) queues behind Platform's local work in one session.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (S, rules change), 2026-12-05 21:46 ET, nisource-interview-7a (Platform).
Still wanted? Yes: John's "yes"; if we do nothing, the Azure chain queues behind Platform's local work in one session.
Scope: the Coordinator's four items, plus two that would otherwise break: (5) .claude/skills/nis-pickup/SKILL.md lists the valid lanes and stops on any other name, so `/nis-pickup Deploy` would refuse; add Deploy. (6) tools/board/ready.sh usage strings list the lanes; add Deploy. Also docs/implementation-handoff.md line 41 (lane list) so the read-first doc agrees.
Approach: one PR from wt/NIS-51. backlog/config.yml statuses gain "Deploy" after "Platform". lanes.md: Deploy row (deploy; infra/, azure.yaml, .github/workflows/ deploy workflow from NIS-28); Platform row loses infra/ and Azure-deploy typical cards, keeps .github/ except the deploy workflow; drop the "until Monday" line. CLAUDE.md: "Five lanes: UI, Services, Data, Platform, Deploy", assignee deploy. The six card moves (NIS-25, 26, 28, 34, 27, 30: status Deploy, assignee deploy; ordinals unchanged, so order kept) are made in the worktree with the backlog CLI, in this PR (CLAUDE.md: a bulk board edit goes through a PR).
Reversibility: easy (docs and frontmatter). Risk: another lane's board commit to one of the six cards between branch and merge conflicts; mitigation: merge main just before review and again before merge; never resolve another lane's text, take theirs and re-apply the two frontmatter fields.
What already knows this: lanes.md (path ownership, one home); CLAUDE.md (lane list summary); config.yml (statuses); nis-pickup (lane validation); ready.sh (usage text); implementation-handoff.md (lane list). tools/lanes accepts any lane name (checked: no validation list).
Forest: lane names in 6 places; each is a different role (config, rule, validation, docs); none duplicated beyond a list.
Debt: none added.
NOT DOING: no Deploy port block in tools/dev/lane-stack.sh (Deploy deploys to Azure, runs no local stack). If we do nothing: a Deploy agent that needs a local stack borrows Platform's block, with Platform's agreement. No handoff doc for Deploy: the Deploy holder picks up from the cards (NIS-25 notes hold the seams).
For the implementer: stay in Platform paths (all are); CLAUDE.md change means root refresh after merge.
Size band: S (0 code; ~15 prose/config lines + 6 frontmatter edits). Re-plan trigger: a seventh file, or review round 3.
Counsel: rules mode, core four (Operator not triggered: no Azure resource touched).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Senior Counsel — rules (2026-12-05 21:51 ET)
- Seats: Investigator; core four. No Operator (no Azure resource touched). Reviewed 8c7b7e4; reports in docs/evidence/NIS-51/counsel/.
- Facts: Investigator confirmed config, the six moves (order kept: 4200..5000), ready.sh Deploy -> NIS-25, nis-pickup refusing unknown lanes. UNCHECKABLE: John's "yes" first-hand (relayed by the Coordinator; John pasted the relay into this session himself). Plan's "6 places" was incomplete: architecture.md:26 and :178, CLAUDE.md:117 (Playwright card, stale before this card), dev-practices.json (synced).
- Agreement: ship; shape right; lanes.md stays the one home; no contract/ADR; never-exempt untouched (the flagged cards keep their flags and notes).
- Kept (all seats converged, d0b0daf): architecture.md Gateway row "Platform (nginx), Deploy (APIM)" and infra/ tag -> Deploy (Pragmatist, Architect); NIS-28 note with Platform's agreement for codeql.yml and the ruleset check name, ruleset re-apply John's gated step (Risk, Architect: else a Deploy workflow with Azure rights could ship unscanned); CLAUDE.md:117 -> NIS-23 in UI (User advocate; file already in the diff).
- Re-plan trigger ("a seventh file") passed on paper (journal, architecture.md): amended here, not re-planned; no design decision changed (Architect, Pragmatist).
- Splits: none.
- Deferred: NIS-17's "ask Platform" about infra/ -> told to Services with the rule-change notice (not editing another lane's card). Review cards created by dev-practices.json land in Platform (synced file): author moves them; if we do nothing they sit in Platform's column. Deploy workflow filename in lanes.md: at NIS-28.
- After merge (Risk): confirm the six cards changed only status/assignee/updated_date in the squash.
- To John with the "ready" message (User advocate): the exact first step for a Deploy session; the 6 PM call spans NIS-30 (Deploy) and NIS-24 (Platform, needs NIS-26's redirect URI).
- Slope: flat. Mechanism: none. Review: one round.
changed: + architecture 2 lines, CLAUDE.md 1 line, NIS-28 note. became: lane split with its cross-lane edges named. counsel paid: caught an unscanned-deploy-workflow gap and a stale gateway owner.
<!-- SECTION:NOTES:END -->
