---
id: NIS-3
title: >-
  CI and governance: GitHub Actions build and test, CodeQL, Dependabot, PR
  template, ruleset
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T05:34:47Z'
updated_date: '2026-12-05 08:08'
labels:
  - sat
  - foundation
dependencies:
  - NIS-2
priority: medium
ordinal: 3000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-28.
Lane: Platform. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Every PR is built, tested and scanned, and main is protected.

- `.github/workflows/ci.yml`: Maven verify (Testcontainers on the runner) and portal lint, test and build, on PR and push to main.
- `.github/workflows/codeql.yml`: `java-kotlin` (Maven build) and `javascript-typescript`, on PR, push to main and weekly.
- `.github/dependabot.yml`: maven, npm, github-actions, docker, weekly.
- `.github/pull_request_template.md`: Summary, Changes, Testing Performed, Screenshots/Videos, Notes, and the card link.
- Workflow permissions least-privilege (`contents: read` by default).
- **Ruleset (gated: John applies it):** a JSON export plus steps: main requires a PR, the CI and CodeQL checks, no force push; John is the bypass actor so board commits can go straight to main.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A PR runs CI and CodeQL and shows both checks
- [ ] #2 Dependabot is configured for all four ecosystems
- [ ] #3 Workflows declare least-privilege permissions
- [ ] #4 docs/process/ruleset.md and its JSON exist; John has applied the ruleset (his word on the card)
- [ ] #5 A planted vulnerable line (e.g. SQL built by string concatenation) raises a CodeQL alert on a throwaway PR, then the PR is closed
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05 03:40 ET, nisource-interview-f4)

**Still wanted?** Yes. If we do nothing, every later card merges on local suites plus review alone, with no scan, and "main is protected" is not true for the demo. It blocks NIS-28 (deploy pipeline).

**Scope.** Every PR and every push to main runs one CI workflow and one CodeQL workflow. Dependabot watches four ecosystems. A PR template carries the house sections. A ruleset for main is written down as JSON plus steps, and John applies it (a gated step). Done means ACs #1-#5, with AC #5 shown on a throwaway PR.

**Goal.** Interview talking point "governance on every change". It also turns nis-implement step 8.2/8.3 (the merge gate) from "none configured" into real checks.

**Approach** (all under `.github/`, Platform's path, plus one docs page):
- `.github/workflows/ci.yml`: on `pull_request` and `push: main`. No path filters, so docs-only PRs still report the required checks. Top level `permissions: contents: read`, concurrency per ref with cancel-in-progress. Three jobs on ubuntu-latest:
  - `services`: setup-java 21 (temurin, maven cache), `services/mvnw -B -f services/pom.xml verify`. Testcontainers uses the runner's Docker.
  - `portal`: setup-node 24 (npm cache), `npm ci`, `npm test`, `npm run build`. "Lint" is the `tsc -b` type check inside `build`; the portal has no ESLint yet (NOT DOING).
  - `tools`: python 3 `unittest` over `tools/lanes/test_*.py` and `tools/board/test_ready.py`, `node --test tools/board/card-size.test.mjs`, `tools/dev/test-ports.sh`. It skips `test-card-lock.sh` and `test-board-commit.sh`, which need BSD shlock and are macOS only (NIS-1 notes); the skip is written in the workflow with its reason.
- `.github/workflows/codeql.yml`: on PR, push main, and weekly cron. Matrix `java-kotlin` (build-mode `none`) and `javascript-typescript` (`none`). Job permissions `security-events: write`, `contents: read`, `actions: read`. Query suite `security-extended`.
- Every action pinned by commit SHA with its tag in a comment. Checkout uses `persist-credentials: false`.
- `.github/dependabot.yml`: maven `/services`, npm `/apps/portal`, github-actions `/`, docker `/services`. Weekly; one grouped PR per ecosystem; open-pull-requests-limit 2.
- `.github/pull_request_template.md`: Summary, Changes, Testing Performed, Screenshots/Videos, Notes, and a "Card:" line.
- `docs/process/ruleset.md` + `docs/process/rulesets/main.json`: what the ruleset does, why, how John applies it (`gh api` import or the UI), how to verify, how to roll back.

**Options considered.**
1. *Ruleset bypass for board commits (John chooses when he applies it, gated).* The card's alternative, a path-scoped exemption for `backlog/**` and `docs/handoffs/**`, is NOT possible: GitHub branch rulesets apply to the whole branch, and file-path rules can only restrict, never exempt. Real options:
   - (a) **Repository-admin role as bypass, mode `always`** (recommended). Board commits push as john-wallace-apps (admin) and keep working unchanged. Cost: an admin, including agents pushing as John, can still push code straight to main. The ruleset stops accidents and outsiders, not us; the process (nis-implement) stays the guard for agents.
   - (b) No bypass; board commits become PRs with auto-merge. Every board move then waits on CI, and board-commit.sh is rewritten (its review history is four rounds). Too costly for four days.
   - (c) No ruleset, process only. Loses the governance talking point.
2. *CodeQL Java build mode:* `none` (recommended: no second Maven build per PR, no JDK coupling, GitHub's recommended mode for Java) vs `manual` Maven build (the card's wording, fuller dataflow). Fallback agreed now: if AC #5's planted SQL concatenation raises no alert under `none`, switch to manual in this card.
3. *CodeQL default setup* (a repo setting, gated) vs an advanced workflow file. The file is reviewable, versioned and pinned, and needs no setting change. Default setup is "not-configured" today, so the two do not clash.

**Ruleset contents (proposal):** target `~DEFAULT_BRANCH`; rules: deletion, non_fast_forward, pull_request (0 approvals, since a solo owner cannot approve their own PR; allowed merge method squash), required_status_checks (`services`, `portal`, `tools`, `analyze (java-kotlin)`, `analyze (javascript-typescript)`; strict OFF, because board commits move main every few minutes and strict would force a rebase per PR). Bypass per option 1. Exact check names are read from the first green run before John applies it.

**Reversibility.** Workflows and Dependabot revert with a PR. The ruleset is a repo setting: a wrong one blocks board commits. ruleset.md carries the verify step (a board commit right after applying: PUSHED, not STOPPED) and the rollback (`gh api -X DELETE .../rulesets/<id>`, or set enforcement to disabled). No persisted data or contracts.

**What already knows this.**
- Sources: the existing commands. `tools/dev/mvn` (JDK 21 picker; it uses JAVA_HOME as is in CI), `services/mvnw`, the portal `package.json` scripts, the tools test files.
- CI calls these. It does not restate them, except the shlock skip list, which comes from the NIS-1 notes.
- Holders of "what the merge gate is": nis-implement step 8 and reviewer.md (CodeQL line). Both already describe the CI-exists path, so neither changes. The "before NIS-3" wording stays true as history.
- Inherited rules: board commits push directly to main (lanes.md, board-commit.sh); repo default workflow permissions are already `read` (checked: `default_workflow_permissions: read`).

**Forest signals and grade:** the forest tool is not adopted here yet (dev-practices.json notes). By hand: `.github/` is new, no file has history. Grade CLEAN.

**Debt.** Adds one copy of the shlock skip list (in ci.yml; the reason is on NIS-1). Removes "local suites only" as the gate. Pins need Dependabot to stay fresh; that is configured.

**NOT DOING.**
- ESLint for the portal. If we do nothing: style issues are not caught in CI; the type check still is. UI lane may add it.
- docker-compose image updates (Dependabot `docker-compose` ecosystem). If we do nothing: local stack images age; nothing ships from compose.
- Running the shlock suites on Linux. If we do nothing: card-lock and board-commit are tested on macOS only, where they run.
- Deploy to Azure: NIS-28.
- Secret scanning and push protection: repo settings, free on public repos. If we do nothing: a pushed secret is caught only by review. I will ASK John to turn them on with the ruleset (gated). A secret is never-exempt class 1, so this is put to him, not parked.

**The way out.** The ruleset refuses direct pushes to main for non-bypass actors; the way out is a PR. For a stuck board commit: ruleset.md's rollback, or set enforcement to evaluate.

**Other handlers:** none, no input handling.

**Conflicts with principles.** None. "Azure hands-on is goal one": CI is GitHub; the Azure deploy is NIS-28.

**For the implementer.** No secrets in workflows (none needed; Testcontainers needs none). Least privilege per job. SHA pins. Never `pull_request_target`. No `${{ github.event.* }}` interpolated into `run:`. Stay in `.github/` and `docs/process/`.

**Size band:** M (101-300 code lines; YAML counts). **Re-plan trigger:** over about 600 code lines, or review round 3 not converging.

**Risk flag:** flagged (`.github/workflows/**` permissions, card-review.md section 1). Guards proven by deletion:
- (1) remove `security-events: write` and watch CodeQL fail to upload;
- (2) AC #5 planted alert;
- (3) a deliberately failing test on the throwaway PR shows CI red.
Counsel: yes (situational seat: Compliance and security, trigger "secrets/anything exposed beyond the machine"; Operator not triggered).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-1 review F6 (routed): tools/board/card-lock needs BSD shlock(1), which ships with macOS but not ubuntu-latest. A CI job that runs tools/board/test-*.sh must skip test-card-lock.sh on Linux (or install shlock); the Python suites (tools/lanes/test_*.py, tools/board/test_ready.py) run anywhere.

2026-12-05 from NIS-1 round 4: tools/board/board-commit.sh inherits card-lock's shlock(1) dependency (macOS only). Board commits never run in CI, so CI needs neither; skip tools/board/test-board-commit.sh on Linux along with test-card-lock.sh.

2026-12-05 from NIS-1 round 4 (inner finding 3, routed): board commits push straight to main (tools/board/board-commit.sh). The ruleset on main must leave that possible (e.g. a bypass for the repo owner or a path rule for backlog/** and docs/handoffs/**). Otherwise every board commit gets "[remote rejected]", which board-commit.sh treats as a rejection, retries three times and STOPS. The ruleset is a gated step (John's word).
<!-- SECTION:NOTES:END -->
