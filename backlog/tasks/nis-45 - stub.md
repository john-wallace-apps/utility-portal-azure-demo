---
id: NIS-45
title: >-
  lanes.md: add services/service-security/ and services/test-support/ to the
  Services row
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 21:08'
updated_date: '2026-12-06 02:34'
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
<!-- SECTION:NOTES:END -->
