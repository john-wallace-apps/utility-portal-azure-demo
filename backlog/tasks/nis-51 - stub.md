---
id: NIS-51
title: >-
  Split a Deploy lane off Platform: board status, lanes.md row, CLAUDE.md, move
  the Azure chain
status: Done
assignee:
  - platform
created_date: '2026-12-06 02:45'
updated_date: '2026-12-06 03:05'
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

## Review dispositions — round 1 (396f600..d0b0daf) — written 2026-12-05 21:57 ET
Reviewer: `reviewer` agent type. One FIX NOW.
- F1 /nis-pickup Deploy passes the lane check but §2b has no path with no doc and no history (FIX NOW): reproduced (no deploy handoff doc; `claude-lane --history Deploy` -> no history). FIXED — §2b step 4 "No doc and no history: a new lane": claim, read the lanes.md row, take ready.sh top with /nis-implement (1498813).
- F2 six moved cards open with "Lane: Platform.": FIXED (cheap, files in the diff, round 2 needed anyway) — "Lane: Deploy (moved from Platform by NIS-51)" (1498813).
- F3 NIS-17's "ask Platform" about infra/dev-servicebus.bicep: DEFER — Services' card; told to Services with the rule-change notice, asking them to note it on NIS-17. If we do nothing: one redirect message when NIS-17 is built.
- F4 NIS-28 note told Deploy to edit lanes.md (Platform's rule file): FIXED — correcting note appended: Deploy tells Platform the workflow path; Platform adds it.
- F5 review follow-up cards from Deploy land in Platform (dev-practices.json, synced): DEFER — GAP: if we do nothing, a routed finding sits in Platform's column with assignee deploy; the author moves it.
- DROPPED: no Deploy port block (plan NOT DOING); implementation-handoff.md:56 "four lanes" (describes Saturday before the split); "demo script, final docs" in Platform typical cards (accurate); NIS-45 journal line (append to a shared file).
- CodeQL: 0 open alerts on refs/pull/24/merge. CI at d0b0daf: java-kotlin and services pending at review time; read again at the merged head.
- examined: card (worktree and main copies); code-review.md; card-review.md; reviewer.md; nis-implement §3; full diff ex-evidence; risk.md and pragmatist.md; nis-pickup §2b; lane-stack.sh head; bootstrap-worktree.sh; NIS-17, NIS-23, NIS-29 cards; grep for lane lists and "Lane:" lines; gh pr view/checks 24; git diff --stat/--numstat; ready.sh Deploy and Platform; tools/board unittest (6 OK); claude-lane --holder/--history Deploy; CodeQL API; /code-review high.
Merge of main at 16d0793 resolved a docs/journal.md conflict (both sides appends; kept both, NIS-13's entry first).

## Review dispositions — round 2 (d0b0daf..16d0793) — written 2026-12-05 22:02 ET
Reviewer: `reviewer` agent type. One FIX NOW, converging (it sat inside round 1's fix).
- F1 the new-lane path started a card before John's answer (contradicts lanes.md "Taking work" 2, nis-implement line 13, messages-to-john rule 5): CONFIRMED by reading. FIXED — step 4 now follows lanes.md "Taking work": recommend the ready.sh top to John in §6, take it only on his answer unless he named it (c023843 branch head, fix commit before the merge).
- F2 "skip steps 3 and 4" ambiguous: FIXED in the same edit ("Skip §3 and §4 and item 3 above").
- Inner nits DROPPED: empty ready.sh before merge (path reached only after merge; F1 fix covers it); updated_date not bumped on five branch copies (misleads no one); NIS-28 note on the branch (merge-tree clean; merged main again before round 3); journal order (append order); handoff/prd "four lanes" (Saturday milestones, settled in round 1).
- CodeQL: 0 open alerts on refs/pull/24/merge; CI read again at the merged head.
- examined: card; code-review.md; card-review.md; reviewer.md; nis-implement §3 and line 13; nis-pickup in full; lanes.md Deploy row and Taking work; ready.sh; six cards' frontmatter and NIS-28 notes; config.yml; implementation-handoff.md:56; prd.md:102; gh pr view 24; git log --graph, diff --stat, show 1498813, show --cc 16d0793, merge-base, merge-tree; tools/board unittest (6 OK); ready.sh Deploy/Platform on root and branch boards; claude-lane --history Deploy; grep for Lane:/lane counts/ask-John rule; CodeQL APIs; /code-review high.
Round 3 covers 16d0793..c023843.

## Review dispositions — round 3 (16d0793..c023843) — written 2026-12-05 22:05 ET
Reviewer: `reviewer` agent type. No FIX NOW; converged. Round-2 F1/F2 fixes verified.
- Gap: history but no doc (a holder crashed before /nis-wrapup) falls through §2b: GAP — existed for every lane before this card; if we do nothing, that pickup asks John.
- Gap: §6 template says "what you will take first" while new-lane item 4 says recommend and wait: GAP — item 4 is the specific instruction and governs; if we do nothing, an agent may word it "will take" but still waits.
- DROPPED: §5's "message the holder" with no holder (obvious); "Taking work" pointer wording (style); §N vs step N (asked for by round 2); skill description omits the new-lane path (still triggers).
- CodeQL: 0 open alerts on refs/pull/24/merge. CI green at c023843.
- examined: reviewer.md; code-review.md; card-review.md; the card; nis-pickup in full; lanes.md Taking work; nis-implement 1-20; full range diff incl. merged NIS-13/NIS-49 cards and HANDOFF-2026-12-05-ui-e2.md; gh pr view 24; git rev-parse, diff, log --graph, show --cc c023843, ls-remote, merge-tree; grep "new lane"; tools/board unittest (6 OK); ready.sh Deploy/Deploy 1/Platform; CodeQL APIs; /code-review high (6 nits).

## Closing note (2026-12-05 22:05 ET, 7a)
Shipped (PR #24, squash 0bbef4c): board status Deploy after Platform; lanes.md Deploy row (deploy: infra/, azure.yaml, the NIS-28 deploy workflow), Platform row trimmed, "until Monday" line replaced; CLAUDE.md five lanes (+ Playwright card is NIS-23 in UI); nis-pickup accepts Deploy and has a new-lane path (§2b item 4: claim, recommend the ready.sh top to John, take on his answer); ready.sh usage; architecture.md Gateway "Platform (nginx), Deploy (APIM)" and infra/ -> Deploy; implementation-handoff lane list; NIS-25, 26, 28, 34, 27, 30 moved to Deploy (order kept, Lane: lines updated); NIS-28 carries Platform's agreement for codeql.yml and the ruleset check name. Post-merge check (Risk): the six cards in the squash changed only status, assignee, updated_date, the Lane: line, and NIS-28's two notes.
Size: planned S -> actual 2 code / 2 comment / 0 test (ready.sh usage lines); prose ~20 lines; evidence: 5 counsel reports.
Review: 3 rounds. R1 FIX NOW (nis-pickup had no new-lane path) fixed; R2 FIX NOW (that path started a card before John's answer) fixed; R3 clean, two gaps. CI and CodeQL green.
Root refreshed to 0bbef4c; lane holders told.
<!-- SECTION:NOTES:END -->
