# NIS-3 counsel: Investigator (plan at 1508e32), 2026-12-05

These facts were checked against origin/main at 5819331. Since eb23b82 only board commits have landed, so the code is the same as the worktree. GitHub reads were read-only `gh api` calls on john-wallace-apps/utility-portal-azure-demo.

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Secret scanning and push protection are off: "I will ASK John to turn them on" | **WRONG** | `gh api repos/$R --jq .security_and_analysis`: `secret_scanning: enabled`, `secret_scanning_push_protection: enabled`. These are off: `non_provider_patterns`, `validity_checks`, `dependabot_security_updates`. `GET /vulnerability-alerts` returns 204, so Dependabot alerts are ON. |
| 2 | Repo default workflow permissions are `read` | CONFIRMED | `actions/permissions/workflow`: `{"default_workflow_permissions":"read","can_approve_pull_request_reviews":false}`. Also `allowed_actions: all`, `sha_pinning_required: false`. |
| 3 | CodeQL default setup is "not-configured" | CONFIRMED | `code-scanning/default-setup`: `state: not-configured`, languages java-kotlin, javascript-typescript |
| 4 | No ruleset and no protection exist today | CONFIRMED | `rulesets`: `[]`. `branches/main/protection`: 404 "Branch not protected". |
| 5 | john-wallace-apps is admin, and is the only actor | CONFIRMED | `permissions.admin: true`. Collaborators: `john-wallace-apps` only. Owner type `User` (a personal repo, not an org). Public. |
| 6 | `.github/` is new and has no history | CONFIRMED | `ls .github`: no such directory |
| 7 | `services/mvnw`, `services/pom.xml`, JDK 21 | CONFIRMED | pom `java.version 21`; enforcer `[21,22)` (pom:77); wrapper Maven 3.9.16 |
| 8 | `tools/dev/mvn` uses JAVA_HOME as-is in CI | CONFIRMED | Header: "CI sets JAVA_HOME itself (setup-java); there ... it is used as is". It execs `services/mvnw -f services/pom.xml`. |
| 9 | "Maven verify (Testcontainers on the runner)" | **STALE as a description of today** | No module pom or test uses Testcontainers yet. The only mention is a comment in the parent pom (lines 7-8). There are 4 tests, `*ApplicationHealthTest` (@SpringBootTest, actuator only). Testcontainers arrives with later cards. |
| 10 | Portal "lint" is `tsc -b` inside `build`; there is no ESLint | CONFIRMED | `package.json` build `tsc -b && vite build`, test `vitest run`. No eslint config in the repo. |
| 11 | setup-node 24 | UNSOURCED | No `.nvmrc`, `.node-version` or `engines` field. README:24 says "Node 20.19+ or 22.12+". `@types/node ^24` is the only pointer to 24. |
| 12 | Tools suites: `tools/lanes/test_*.py`, `tools/board/test_ready.py`, `card-size.test.mjs`, `tools/dev/test-ports.sh` | CONFIRMED (they exist) | Seen with `ls`. test-ports.sh greps files only (no docker, no network). |
| 13 | The Python suites "run anywhere" (NIS-1 note) | UNCHECKABLE until a Linux run | `lanes.py:211,220` calls `ps -o lstart= / comm= -p`. The output format on Linux procps has not been tested here. Nobody has run these on Linux; the first CI run will show it. |
| 14 | Skip `test-card-lock.sh` and `test-board-commit.sh`: they are macOS only (shlock) | CONFIRMED, and there is one more reason | `card-lock:36` needs `shlock`. `test-board-commit.sh:51,79` also uses BSD `sed -i ''`. |
| 15 | Docker ecosystem at `/services` | CONFIRMED | `services/Dockerfile` (temurin 21 jdk/jre). The only other image file is root `docker-compose.yml`. |
| 16 | board-commit.sh treats a ruleset rejection as retryable, makes 3 tries, then STOPS | CONFIRMED | board-commit.sh:75 `for i in 1 2 3`. Any push failure leads to `pull --rebase` (:84). :92 `stop "push still rejected after 3 tries"`. |
| 17 | board-commit.sh "review history is four rounds" | CONFIRMED | The NIS-1 card has round 1-3 disposition sections, and round 4 is cited in the NIS-3 notes |
| 18 | "Board commits move main every few minutes" (the reason strict is OFF) | CONFIRMED | `git log origin/main --since 2026-12-05`: about 45 commits in about 3 hours, often less than 1 minute apart (03:05:53, 03:05:56) |
| 19 | Merge-gate holders "already describe the CI-exists path" | CONFIRMED | nis-implement SKILL.md §8 steps 1-3 (lines 186-207); reviewer.md:45-48. Step 2 assumes there is no path filter, and the plan has none. |
| 20 | `.github/workflows/**` permissions are a flagged path | CONFIRMED | card-review.md:30 (classes 1, 2) |
| 21 | `.github/` and `docs/process/` are Platform paths | CONFIRMED | lanes.md:13 |
| 22 | The forest tool is not adopted | CONFIRMED | dev-practices.json:111 "forest and review-card are not adopted yet" |
| 23 | Counsel seat "Compliance and security", trigger "anything exposed beyond the machine"; Operator not triggered | CONFIRMED (seat and trigger exist) | counsel.md:30-31. The Operator trigger list includes "anything that runs on a schedule", and the CodeQL weekly cron is a schedule. |
| 24 | It blocks NIS-28 | CONFIRMED | `backlog task NIS-28`: Dependencies NIS-25, NIS-3 |
| 25 | John's quoted words: the ruleset is gated; "No CI exists yet; ... until NIS-3" | CONFIRMED | CLAUDE.md gated list ("changing GitHub repository settings, rulesets or secrets"); docs/handoffs/2026-12-05-platform-foundation-2.md:17; HANDOFF-2026-12-05-platform-ae.md:26-27,34 |
| 26 | "John is the bypass actor" (card text) | NOT DECIDED | Only the card description says it. No word from John on the card or in the handoffs. The plan instead proposes the repository-admin *role* (option a). |
| 27 | GitHub facts: branch rulesets cannot exempt paths; on a personal repo the bypass list takes roles or apps, not a named user; the PR author cannot approve their own PR; CodeQL Java `build-mode: none` is supported and recommended; matrix check names are `analyze (<lang>)`; Dependabot has a `docker-compose` ecosystem; `pull_request` rule `allowed_merge_methods` | UNCHECKABLE here | No Microsoft or GitHub doc page was fetched in this run. These match GitHub behaviour as of mid-2026 to the investigator's knowledge, but each needs a docs.github.com citation. The plan already reads the check names from the first green run. |

## What the plan leaves out

- **Other direct pushes to main, not only board commits.** These landed on main without a PR: handoff docs (`docs/handoffs/**`, through board-commit.sh, nis-wrapup SKILL.md:64) and 5 non-PR code or doc commits (d2eb02a, 642e91f, 948d69e fix/chore(dev); 5f13e30 chore(process); c9cb674, c15c7ed docs(planning)). Only PRs #1 and #2 went through a PR.
- **Who the ruleset constrains.** The only collaborator is john-wallace-apps (admin), and every agent pushes as that account. With bypass mode `always` for the admin role, the PR, status-check and no-force-push rules bind no actor in this repo today, except Dependabot PRs and the merge button's required checks.
- **Merge methods.** The repo allows merge commit, rebase and squash (`allow_*: true`). auto-merge is false and `delete_branch_on_merge` is false. The plan's ruleset limits merges to squash. The repo settings are not mentioned.
- **Dependabot security updates** are disabled (a repo setting, gated), while alerts are enabled. The plan configures only version updates.
- **Sources of the CI commands.** Java: `tools/dev/mvn` and `services/mvnw` (plan: the mvnw call). Node version: README:24 (not used; the plan picks 24). Tools suites: the files themselves. The shlock skip list: NIS-1 notes on this card (used).
- **Places that already hold the merge gate.** nis-implement §8 and its checklist (lines 246-247), reviewer.md:45-48, and card-review.md §3 (CodeQL false positives dismissed with the reason, copied to the card). CLAUDE.md "Merge when ... CI and CodeQL are green".
- **Inherited rules.** Board commits go straight to main (CLAUDE.md, lanes.md; reason: board edits are single-file and must not wait on review). Never-exempt class 1 (secrets). Gated repo settings (CLAUDE.md; reason: John's word on anything that changes repo settings).
- **Open cards touching the same files.** Searching the board for `.github`, ruleset, CodeQL and dependabot finds NIS-1 and NIS-2 (Done), NIS-3, and NIS-31 (demo talking points, open). NIS-28 will add a workflow under `.github/workflows/`. No other open card names `docs/process/ruleset.md`.
