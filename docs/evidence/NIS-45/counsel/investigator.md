# NIS-45 counsel: Investigator (rules mode)

Material: card NIS-45 (description and plan), commit cc7ad31 in wt/NIS-45, against origin/main 5ad4693.
Checked 2026-12-05, from the root checkout unless noted.

## Claims

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | NIS-16 (merged, PR #13) added `services/service-security/` and `services/test-support/` | CONFIRMED | `git log --diff-filter=A -- services/<m>/pom.xml`: both `4833afc NIS-16: ... (#13)`; NIS-16 card `status: Done`, assignee `services` |
| 2 | service-security = shared JWT validation, audience AND role, problem+json 401/403 | CONFIRMED | 4833afc message: "issuer, audience AND role from one claim path, problem+json 401/403"; files `AudienceAndRole.java`, `ProblemResponses.java`, `ServiceTokens.java`, `ServiceJwt.java` |
| 3 | test-support = Testcontainers DB bootstrap, test JWKS server, OpenAPI response oracle | CONFIRMED | files `ServiceDatabase.java`, `TestIdp.java`, `ContractOracle.java`; `org.testcontainers` in its pom (line 20) |
| 4 | `services/db-schema-tests/` built by Data in NIS-6, PR #8, schema tests | CONFIRMED | added by `83c7362 NIS-6: feat(db) ... schema tests (#8)`; NIS-6 `status: Done`, assignee `data`; tests `ConstraintsTest`, `GrantsTest`, `SampleFilesTest`, `SeedTest` |
| 5 | The three modules are listed in no lanes.md row today | CONFIRMED | lanes.md on origin/main, "The lanes" table: none of the three names appear |
| 6 | Promised to Services by NIS-21's holder | CONFIRMED | NIS-21 card line 152: "Promised Services: add services/service-security/ and services/test-support/ to the Services row ... its own small card" |
| 7 | Until it lands, Services treats them as theirs under the services/pom.xml shared-file rule | CONFIRMED as recorded intent (NIS-21 line 152); the rule in lanes.md covers only `services/pom.xml` and `services/Dockerfile` lines, not module directories |
| 8 | lanes.md "The lanes" is the one home of path ownership; no other file holds a copy | CONFIRMED | `grep -rl "Owns (paths)" docs .claude README.md`: only lanes.md. Other mentions point to it (`.claude/agents/counsel-architect.md:22`, `.claude/skills/nis-implement/SKILL.md:98`); `tools/lanes/lanes.py` does not parse the table (no match for `Owns`/`lanes.md`/`services/`) |
| 9 | Diff is one line in each of two table rows (plus journal) | CONFIRMED | `git show cc7ad31 --stat`: lanes.md 2+/2-, journal.md 3+. Rows changed: Services (+2 paths), Data (+1 path) |
| 10 | services/pom.xml lists the modules | CONFIRMED | `services/pom.xml` lines 24, 25, 30 |
| 11 | docs/process/** is Platform's | CONFIRMED | Platform row: `docs/process/` |
| 12 | Counsel required: rules mode | CONFIRMED with a tension in the text | counsel.md line 38: "every change to `.claude/**` or `docs/process/**` (one second reader at least)"; line 45: "Not on S cards". The card is S; the plan applies line 38 |
| 13 | John's "yes" to NIS-45 then NIS-46 | CONFIRMED | `docs/handoffs/HANDOFF-2026-12-05-platform-6a.md` lines 6-8, 22 |
| 14 | No conflict with main since the branch point | CONFIRMED | `git diff 7e1c388 origin/main --stat`: only two backlog card files; lanes.md and journal.md unchanged on main |
| 15 | Plan/journal time 21:29 ET | CONFIRMED | commit date `Sat Dec 5 21:29:26 2026 -0500`; card `updated_date 2026-12-06 02:29` (UTC, same instant) |

## What the material leaves out (facts)

- **Who uses the modules.** service-security and test-support are dependencies of `account-service` and `mock-cis` (Services) AND `payment-processor` (Data): `services/payment-processor/pom.xml` lines 23 and 65. A change to either module, once Services-owned, reaches a Data module's build and tests.
- **db-schema-tests and the Data row.** The Data row already owns "Flyway migrations under every service" and "seed data"; db-schema-tests tests those (grants, constraints, seed, sample files), so the new line sits beside what it tests.
- **Other unowned paths inside `services/`.** `git ls-files services` outside every module: `services/.dockerignore`, `services/.mvn/wrapper/maven-wrapper.properties`, `services/mvnw` are in no row (pom.xml and Dockerfile are listed as shared). The plan's NOT DOING excludes paths outside `services/` only.
- **Unowned paths outside `services/`** (out of the plan's scope by its NOT DOING): `docs/` other than `docs/process/` (e.g. `docs/contracts/`, `docs/adrs/`, `docs/architecture/`), `setup/`, `dev-practices.json`, `backlog/` are in no row; `README.md`, `docs/journal.md`, `docs/knowledge-base.md` are named shared files.
- **Other places that mention the modules** (not ownership claims): `docs/knowledge-base.md` lines 281, 290.
- **Inherited rules the change obeys:** lanes.md "A path owned by another lane is edited only through a seam card or with that lane's agreement on the card" (reason: two lanes editing one path collide); CLAUDE.md "Rules change while you run" (running sessions do not reload; holders must be told and re-read); CLAUDE.md "Whoever lands a change under `.claude/`" refreshes the root (this change is under `docs/process/`, not `.claude/`; the card's Done still names a root refresh); journal is append-only (the diff appends).
- **Forest tool:** not adopted in this project. Open cards on the board naming lanes.md: NIS-14 (In Progress, Services) cites it for seed ownership only (lines 209, 226) and does not edit it; NIS-45 itself. No other open card touches lanes.md. NIS-46 (status Platform) is the next card on `docs/process/card-review.md`, a different file.
