---
id: NIS-45
title: >-
  lanes.md: add services/service-security/ and services/test-support/ to the
  Services row
status: Done
assignee:
  - platform
created_date: '2026-12-05 21:08'
updated_date: '2026-12-06 02:39'
labels:
  - sat
dependencies: []
priority: medium
ordinal: 26000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform (docs/process/** is Platform's). Rule-file change: counsel per docs/process/counsel.md (rules mode); size S.
Promised to Services by NIS-21's holder (2026-12-05). NIS-16 (merged, PR #13) added two Maven modules: services/service-security/ (shared JWT validation: audience AND role, problem+json 401/403) and services/test-support/ (Testcontainers DB bootstrap, test JWKS server, OpenAPI response oracle). Until this lands Services treats them as theirs under the services/pom.xml shared-file rule.
Done: both paths in the Services row of docs/process/lanes.md; live lane holders told (CLAUDE.md "Rules change while you run"); root refreshed.
If we do nothing: two shared modules have no listed owner; another lane could edit them without Services' agreement.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (S, rules change), 2026-12-05 21:29 ET, nisource-interview-7a (Platform).
Still wanted? Yes: if we do nothing, two shared Services modules have no listed owner and another lane could edit them without Services' agreement.
Scope: in docs/process/lanes.md, add `services/service-security/` and `services/test-support/` to the Services row's owned paths. Also add `services/db-schema-tests/` (found while planning: built by Data in NIS-6 PR #8, schema tests, also listed in no row) to the Data row, beside "Flyway migrations under every service". Done: the paths are in the rows; the PR is merged; the root checkout is refreshed; live lane holders are told.
Approach: a one-line edit to each of two table rows in lanes.md. No other file holds lane path ownership (grep of docs/process and .claude for these module names: none).
Reversibility: trivially reversible (a docs line).
What already knows this: lanes.md "The lanes" table is the one home of path ownership; services/pom.xml lists the modules (the evidence, not an ownership claim). Holds no second copy.
Forest signals and grade: none. One file, one home.
Debt: removes a gap (three unowned modules); adds none.
NOT DOING: no audit of other unowned paths beyond services/. If we do nothing: a path outside services/ added since the table was written stays unowned until someone trips on it.
The way out / other handlers: n/a (docs).
For the implementer: stay in Platform's paths (docs/process/ is ours); the db-schema-tests line names Data's module, so Data is told with the other holders.
Size band: S (0 code lines; ~2 prose lines). Re-plan trigger: any change beyond lanes.md, or review round 3.
Counsel: rules mode (counsel.md: every docs/process/** change), core four on the diff at a commit; no situational seat (no Azure, no auth).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 21:30 ET (7a): change committed on NIS-45-lanes-services-modules at cc7ad31 (lanes.md Services row + db-schema-tests in Data row; journal). Counsel (rules mode) running: Investigator first, then the core four. Next: synthesis, PR, review.

## Senior Counsel — rules (2026-12-05 21:32 ET)
- Seats: Investigator; core four (User advocate, Risk, Architect, Pragmatist). No situational seat (no Azure, auth or data change). Agent types loaded. Reviewed cc7ad31; reports in docs/evidence/NIS-45/counsel/.
- Facts: Investigator confirmed all 15 claims. Added: payment-processor (Data) depends on service-security and test-support; services/mvnw, .mvn/, .dockerignore also unowned; counsel.md line 38 ("every docs/process/** change") vs line 45 ("Not on S cards") conflict.
- Agreement: right home (the one table), right owners, no seam, no ADR, no never-exempt exposure; ownership of the JWT module tightens risk. Keep db-schema-tests in the Data row; tell Data.
- Splits: the wrapper files. Architect: add to the Services shared clause in this card (in scope; plan's NOT DOING only excluded paths outside services/). Pragmatist: defer, record in NOT DOING. VALUE, small: took the Architect's one line (3f6a754), since it costs no more than recording the gap.
- Slope: flat; no rule added.
- Dropped: "used by payment-processor" notes in the row (Architect: repeats pom.xml; CI builds all modules together). Default-owner-of-services/ re-frame (Architect, MINOR): card only if a fourth unowned path turns up.
- Mechanism: counsel.md's S-card conflict. Pragmatist: note, not rule, until it recurs. Recorded here; NIS-46 is the second S rules card and will show whether it recurs.
- Review: one round; no FIX NOW in round 1 means merge (Pragmatist).
changed: + wrapper/.dockerignore line. became: four path additions in two rows. counsel paid: one in-scope gap closed; ceremony was heavy for a 2-line change.

2026-12-05 21:34 ET (7a): Services (NIS-14) asked for services/messaging/ (its new shared Kafka module) in the Services row; added in a local commit, pushed after review round 1 so round 2 covers it. Agreed with Services: they leave lanes.md out of NIS-14.

## Review dispositions — round 1 (ede383d..fb47c4c)
Reviewer: `reviewer` agent type. Verdict: no FIX NOW.
- F1 architecture.md §8 also tags services/ modules with lanes (a second holder; the plan's "no other file" premise was wrong: grep was for "Owns (paths)" only): FIXED — §8 now names lanes.md as the one home and its tags a guide (28820dc). Small, removes the second holder, and round 2 was needed anyway for 8000f2d.
- F2 mvnw/.mvn/.dockerignore under "shared:" have no stated edit rule (the parenthetical covers module/COPY lines): GAP — if we do nothing: a wrapper bump may go in without Services being asked; CI builds the whole reactor and catches breakage.
- F3 Data's payment-processor depends on service-security, now Services-only: DROPPED — counsel Risk priced it (fails closed, idempotent rerun); CI reactor build tests payment-processor on any service-security change.
- F4 counsel evidence lists a non-existent setup/ and misses unowned root files: GAP — correction: no setup/ exists; unowned root files are .env.example, .gitignore, .nvmrc, dev-practices.json (plus docs/ outside docs/process/, backlog/). If we do nothing: a later ownership audit starts from a slightly wrong list.
- CodeQL: 0 open alerts on refs/pull/22/merge (java-kotlin, javascript-typescript analyses results=0). CI all green at fb47c4c.
- examined: range origin/main...fb47c4c, 7 files +244/-2; lanes.md and journal diff; the 5 counsel reports; the card; reviewer.md, code-review.md, card-review.md; nis-implement §3; lanes.md 14-18; counsel.md 38,41; services/pom.xml modules; services/.dockerignore; architecture.md §8; gh pr view 22; git diff --stat/--numstat; ls -a services; grep for lanes.md parsers (none); git ls-tree fb47c4c; CodeQL alerts/analyses (GET); /code-review high. Not run: test suites (none apply).
Round 2 covers fb47c4c..2e0c6b5: 8000f2d (services/messaging/ for Services, NIS-14) and 28820dc (F1 fix).

## Review dispositions — round 2 (fb47c4c..2e0c6b5)
Reviewer: `reviewer` agent type. Verdict: no FIX NOW. Merge of main clean (remerge-diff empty).
- F1 journal entry and PR body omit round-2 changes (services/messaging/, architecture.md §8): PR body FIXED (edited, no new commit); journal GAP — the missing line rides with Platform's next card's journal entry. If we do nothing: the journal under-describes NIS-45 by two items; the PR and card are complete.
- /code-review nit "edited architecture.md beyond the re-plan trigger, unrecorded": DROPPED — recorded in round-1 dispositions (F1 FIXED, 28820dc); the branch's card copy predated that board commit.
- /code-review nit "remove §8 lane tags instead": DROPPED — settled in round 1; the pointer at §8's top says lanes.md wins.
- CodeQL: 0 open alerts on refs/pull/22/merge. CI green at 2e0c6b5 (services, portal, tools, stack, analyze x2, CodeQL).
- examined: reviewer.md, code-review.md, card-review.md §1-5, the card (branch and origin copies), 8000f2d and 28820dc in full, architecture.md §8, journal NIS-45 entry, services/pom.xml modules, git ls-tree origin/main services/; git diff --stat, git log, git show --remerge-diff 2e0c6b5, grep for other lane-ownership holders (none), gh pr view/checks 22, CodeQL GETs, /code-review high. Not run: test suites (none apply).

## Closing note (2026-12-05 21:39 ET, 7a)
Shipped (PR #22, squash d48f94f): lanes.md Services row gains services/service-security/, services/test-support/, services/messaging/ (NIS-14, ahead of it landing); Services shared clause gains services/mvnw, services/.mvn/, services/.dockerignore; Data row gains services/db-schema-tests/. architecture.md §8 points at lanes.md as the one home of path ownership. Every entry under services/ is now owned.
Size: planned S -> actual 0 code / 0 comment / 0 test (prose: lanes.md 2 rows, architecture.md 2 lines, journal 3 lines; evidence: 5 counsel reports).
Review: 2 rounds, no FIX NOW; round 1 F1 fixed (architecture §8), F2/F4 gaps, F3 dropped; round 2 journal gap. CI and CodeQL green.
Lane holders told; root refreshed (see below).
<!-- SECTION:NOTES:END -->
