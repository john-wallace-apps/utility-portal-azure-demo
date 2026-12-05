---
id: NIS-3
title: >-
  CI and governance: GitHub Actions build and test, CodeQL, Dependabot, PR
  template, ruleset
status: Done
assignee:
  - platform
created_date: '2026-12-05T05:34:47Z'
updated_date: '2026-12-05 17:20'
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
- [x] #1 A PR runs CI and CodeQL and shows both checks
- [x] #2 Dependabot is configured for all four ecosystems
- [x] #3 Workflows declare least-privilege permissions
- [x] #4 docs/process/ruleset.md and its JSON exist; John has applied the ruleset (his word on the card)
- [x] #5 A planted vulnerable line (e.g. SQL built by string concatenation) raises a CodeQL alert on a throwaway PR, then the PR is closed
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

## Plan revision after counsel (2026-12-05 04:25 ET), supersedes the lines above where they differ
1. **Rulesets: two, not one** (Risk + Security). `main-history`: deletion + non_fast_forward, NO bypass (board-commit.sh only fast-forwards, so it still works). `main-merge-gate`: pull_request (0 approvals, squash only — the ruleset is the one holder of squash-only) + required checks pinned to GitHub Actions (`integration_id: 15368`), strict off, bypass = admin role `always` (option a). Files at `.github/rulesets/main-history.json` and `.github/rulesets/main-merge-gate.json` (config, not docs; Architect). ruleset.md says honestly what it does NOT stop: an admin push of code to main; the gate for agents is the process (nis-implement step 8), and "never `--admin`".
2. **`tools` job on `macos-latest`** (Architect): every suite runs, card-lock and board-commit included; no skip list, no copied NIS-1 note (shlock, BSD `sed -i ''`, `ps -o lstart=` are all macOS-native). services + portal stay on ubuntu (Docker for Testcontainers).
3. **Push to main ignores board paths** (Operator): `push: branches [main], paths-ignore: [backlog/**, docs/handoffs/**]` in both workflows; PR trigger unfiltered so required checks always report. `cancel-in-progress` only for pull_request.
4. **CI calls `tools/dev/mvn -B verify`** (one home for the JDK-21 build); **Node from a repo-root `.nvmrc` = 22** (README: 20.19+ or 22.12+; Node 24 had no source).
5. **Dependabot quiet until after the demo** (UA, Pragmatist, Operator): ignore `version-update:semver-major` in all four ecosystems (this also stops temurin 21→25, which the pom enforcer would reject), open-pull-requests-limit 1, schedule weekly on Wednesday. Owner: Platform lane merges green minor/patch after review, closes the rest; none merged Mon-Tue (Azure and demo days) unless it fixes an alert.
6. **Secret scanning and push protection: verified ON 2026-12-05** (Investigator #1). The ask to John is dropped.
7. **AC #5 + guard proofs on ONE throwaway PR, successive commits** (Pragmatist): drop `security-events: write` → upload fails; restore + plant SQL concatenation → alert; add a failing test → CI red. **Fake code only**: refs/pull/N/head stays public after close (Risk, Security). Evidence (PR number, alert link) in docs/evidence/NIS-3/ for NIS-31. No test-report artifacts uploaded (public repo).
8. **Apply order (ruleset.md):** merge NIS-3 with no ruleset → read exact check names from the green run → John applies both rulesets (gated) → verify: a board commit prints PUSHED, a force push to main is refused, a test PR shows the checks as required → tell live lane holders. Rollback: enforcement `disabled` or delete (`evaluate` is Enterprise-only, dropped).
9. **New re-plan trigger:** CI not green after ~2 h of iteration → stop and re-plan.
10. NOT DOING added: CI does not build `services/Dockerfile` (if we do nothing: a minor base-image bump could merge untested; NIS-28 builds the image; majors are ignored). Weekly CodeQL has no reader (if we do nothing: a new alert on main waits for the next PR's review; the PR scan is the gate). Contract `contents: read` deletion test dropped: the repo default is already read, so deleting it fails nothing (recorded, not proven).
Size: still M (~+20 lines).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-1 review F6 (routed): tools/board/card-lock needs BSD shlock(1), which ships with macOS but not ubuntu-latest. A CI job that runs tools/board/test-*.sh must skip test-card-lock.sh on Linux (or install shlock); the Python suites (tools/lanes/test_*.py, tools/board/test_ready.py) run anywhere.

2026-12-05 from NIS-1 round 4: tools/board/board-commit.sh inherits card-lock's shlock(1) dependency (macOS only). Board commits never run in CI, so CI needs neither; skip tools/board/test-board-commit.sh on Linux along with test-card-lock.sh.

2026-12-05 from NIS-1 round 4 (inner finding 3, routed): board commits push straight to main (tools/board/board-commit.sh). The ruleset on main must leave that possible (e.g. a bypass for the repo owner or a path rule for backlog/** and docs/handoffs/**). Otherwise every board commit gets "[remote rejected]", which board-commit.sh treats as a rejection, retries three times and STOPS. The ruleset is a gated step (John's word).

## Senior Counsel — plan (2026-12-05)
**Seats:** Investigator; core four; Compliance and security (workflow permissions, secrets, public exposure); Operator (weekly CodeQL and Dependabot schedules, runner use). Reports at commit-to-be in docs/evidence/NIS-3/counsel/ on the PR. Worktree checked clean before and after (only the report files).
**Facts:** secret scanning + push protection already ON (plan's ask was wrong). Testcontainers not used by any module yet (CI still provides Docker). Node 24 unsourced (README: 20.19+/22.12+). Six direct-to-main non-board commits already landed; every agent pushes as the one admin account. Python suites never run on Linux (`ps -o lstart=`; BSD `sed -i ''`).
**Agreement:** proceed at M; workflow hygiene right (read-only default, SHA pins, no pull_request_target, no secrets); bypass option (a) over (b) board-commit-via-PR; with admin bypass the PR/check rules bind no agent, so docs and NIS-31 must not overclaim "main is protected"; Dependabot majors ignored until after the demo.
**Splits:**
- VALUE (John): bypass shape. (a) admin role on the merge gate (all seats, recommended now) vs (d) a deploy key used only by board-commit.sh as the sole bypass, so agents cannot push code to main (Architect: follow-up card; costs a gated key setup + ~5 lines in board-commit.sh).
- VALUE (John): Dependabot security updates — Security: turn on; Risk: ceremony, don't ask. Recommendation: leave off until after the demo (ownerless PRs mid-sprint; alerts are already on).
- No SAFETY SPLIT: the split ruleset makes force-push/deletion of main bind everyone, which strengthens class 1-adjacent history safety.
**Slope:** flat; new files only, and the macOS runner DELETES the skip list.
**Recommendation:** the plan revision (10 items) above. RE-FRAME (Architect, deploy-key bypass) offered to John as a card, not done here.
**Dropped:** Docker image build in CI (NIS-28 owns the image); outside-collaborator CI approval (no outside collaborators; public fork PRs already need approval by default for first-timers); non_provider_patterns secret scanning (optional, offered in ruleset.md only); test-report artifacts (public download).
**Mechanism:** none new; the Investigator caught the stale claim, as designed.
changed: one ruleset → two; tools job Linux → macOS (skip list deleted); push paths-ignore; Node 22 from .nvmrc; Dependabot majors ignored; secret-scanning ask dropped.
became: plan revision 2026-12-05 04:25.
counsel paid: yes — the force-push hole under admin bypass and the board-commit CI storm would each have cost a review round or a broken main.

2026-12-05 03:19 ET (nisource-interview-f4). Correction: the plan's "03:40 ET" and the revision's "04:25 ET" stamps were wrong. The clock read 03:10-03:16 then.
- Built in wt/NIS-3. PR #3 is open at 8d3c7c4.
- Throwaway probe PR #4 (draft, do not merge) is in wt/NIS-3-probe on branch NIS-3-probe-throwaway. Commit 1 drops security-events: write.
- Reviewer round 1 is running on PR #3.
- Next: watch CI and CodeQL on both PRs. Then probe commits 2 (planted SQL concat, fake code) and 3 (failing test).
- Waiting on John only for the ruleset application, after merge.

## Review dispositions — round 1 (eb23b82..8d3c7c4)
Reviewer: `reviewer` agent type, confirmed loaded.
- F1 Guard (1) cannot be proven on a PR. FIXED: proven on push runs instead. Run 47498512261, without the permission, failed with "Resource not accessible by integration". Run 47498895153, restored, succeeded. The codeql.yml comment now says this. Evidence: docs/evidence/NIS-3/probe.md, commit 30b733e.
- F2 No evidence yet for AC #5 or guard (3). FIXED: AC #5 is code-scanning alert #1 (java/sql-injection, high) under build-mode none, so no fallback was needed. Guard (3) is CI run 47499074547: the services job failed on the deliberate test. Probe PR #4 is closed unmerged and its branch deleted.
- F3 ruleset.md named an `--admin` ban that does not exist, and understated the bypass. FIXED (upgraded from DEFER: a false claim in this card's own new doc). It now says that under `always`, a plain merge over red checks is not refused, and that step 8's "red means stop" is the agent's gate. Commit 30b733e.
- F4 ruleset.md overstated the flagged path. FIXED (same reason, wording only): only workflow permissions are flagged. Commit 30b733e.
- F5 Dependabot will not be quiet until Wednesday. FIXED: the header now says one check runs at merge (up to four grouped minor/patch PRs), then weekly. Commit 30b733e.
- F6 Concurrency on main can replace a pending run. GAP. If we do nothing: an occasional main commit gets no post-merge run, but its PR run already gated it.
- F7 No CodeQL `actions` language. ROUTED Platform: a note on NIS-28 (deploy pipeline), the next card to add workflows, to add the `actions` matrix leg along with its ruleset check name.
- F8 docker-compose images are not watched. DROPPED: already in NOT DOING.
- CodeQL: PR #3 has no open alerts (refs/pull/3/merge). Both categories were analysed at merge commit 9fee777.
- Note on AC #4 (the ruleset needs John's word, which comes after merge): put to John.
- examined: the reviewer's list, verbatim. "Files read in full: ci.yml, codeql.yml, dependabot.yml, main-history.json, main-merge-gate.json, pull_request_template.md, .nvmrc, docs/process/ruleset.md, journal + KB hunks, tools/dev/mvn, head of test-board-commit.sh, card-review.md, shared/code-review.md, reviewer.md, nis-implement §3 and §8, the card. Not read line by line: counsel reports. Commands: git diff --stat, local suites, YAML/JSON parse, gh pr view/checks 3 and 4, gh run view --log 47498340578, gh api GETs (alerts and analyses PR 3/4, merge parents, action tag shas, job log 145607010123, PR 4 files), greps. Inner /code-review high: 6 findings."

## Review dispositions — round 2 (8d3c7c4..30b733e)
- R2-F1 ruleset.md says a plain `gh pr merge --squash` over red checks is not refused. The gh CLI may refuse a BLOCKED PR and suggest `--admin`. GAP (PLAUSIBLE, untestable until the rulesets are applied). If we do nothing: one sentence about gh's exact behaviour may be wrong. Action at the ruleset-apply step: on a red test PR, see whether plain `gh pr merge` refuses, then correct the sentence (a docs fix after apply).
- R2-F2 No written "never `gh pr merge --admin`" rule anywhere. DEFER, ROUTED Platform: a one-line rule in nis-implement step 8 is a `.claude/**` change with counsel, outside this card's paths. Put to John (card it or not). Step 8's "red: stop and fix" covers it meanwhile.
- Inner 3, 4 and 5 (Dependabot header order, journal style, probe.md guard label): DROPPED, for the reviewer's reasons.
- CodeQL: 0 open alerts on refs/pull/3/merge; both categories analysed at merge commit ec0583e.
- Checks: green at 30b733e. CI run 47499251454 (services, portal, tools) and CodeQL run 47499251483 (java-kotlin, javascript-typescript).
- Converged: no FIX NOW. Merging at 30b733e.
- examined: the reviewer's list, verbatim. "dependabot.yml, codeql.yml, ruleset.md, probe.md in full; journal 40-57, KB hunk, ci.yml parse; card, reviewer.md, code-review.md, card-review.md, nis-implement step 8 greps; runs 47498357282, 47498512261, 47498895153, 47499074547, 47499251454, 47499251483; code-scanning alerts/1, PR 3 alerts and analyses, commits a6aeca4, pulls/4/commits; local suites (75, 6, 20/20); strings gh; greps for --admin; inner /code-review high: 5 findings."

2026-12-05 03:40 ET: PR #3 squash-merged as f994094 (--match-head-commit 30b733e). Worktree and branches removed. Root fast-forwarded to f994094. The four live lane holders were told about the rule change (docs/process/ruleset.md, CI live).
- Size: planned M -> actual 186 code / 21 comment / 0 test / 10 prose.
- Review: 2 rounds. Round 1 had 2 FIX NOW, both fixed, plus 3 wording fixes; round 2 converged with no FIX NOW.
- ACs 1, 2, 3 and 5 are checked. AC #4 is open: the files exist, but John has not applied the rulesets.
- WAITING ON JOHN: (1) bypass shape (admin role vs deploy key); (2) Dependabot security updates on/off; (3) Done now with AC #4 recorded as awaiting John, or stay In Progress until he applies the rulesets. Also R2-F2: whether to card a "never --admin" line in nis-implement step 8.

2026-12-05 John's words, verbatim, on the four questions. 1 (bypass: admin role now vs deploy key): "1. agreed". 2 (Dependabot security updates): "2. off". 3 (Done now, AC #4 awaiting John): "3. ok". 4 (card a "never --admin" line): "4. ok", carded as NIS-35 (Later).

## Closing note
Shipped in PR #3 (f994094):
- ci.yml: services and portal on ubuntu, tools on macOS.
- codeql.yml: java-kotlin and javascript-typescript, build-mode none, security-extended; PR, push to main and weekly.
- dependabot.yml: four ecosystems, majors ignored.
- PR template.
- Two rulesets as JSON: main-history with no bypass, and main-merge-gate with the admin role as bypass (John's choice).
- docs/process/ruleset.md, .nvmrc 22.
- Evidence in docs/evidence/NIS-3/: probe.md and the counsel reports.

Size: planned M -> actual 186 code / 21 comment / 0 test / 10 prose.
Review: 2 rounds, converged.
CodeQL: 0 open alerts on PR #3.

**AC #4 is open, awaiting John:** he applies both rulesets per docs/process/ruleset.md "Apply", then the "Verify" steps run. That includes testing plain `gh pr merge` on a red PR, which feeds NIS-35. Dependabot security updates stay OFF until after the demo (John).

2026-12-05 John's words, verbatim: "1. yes" (apply the rulesets now), "2. yes" (NIS-36 ahead of NIS-33), "3. yes" (wrap up after the rulesets; a fresh agent takes the next Platform card).
- Rulesets applied by nisource-interview-f4 on that word: main-history id 28823710 and main-merge-gate id 28823711, both active.
- `rules/branches/main` lists deletion, non_fast_forward, pull_request and required_status_checks.
- main-history's live copy matches its file.
- main-merge-gate's live copy has two fields the file lacks, both GitHub defaults: require_extra_approval_for_unattributed_changes=true and required_reviewers=[]. Being checked on a real PR.
- This note's board commit is the PUSHED check.

2026-12-05 ruleset verify, per docs/process/ruleset.md:
- (1) A board commit printed PUSHED, with the remote note "Bypassed rule violations: Changes must be made through a pull request; 5 of 5 required status checks are expected".
- (2) rules/branches/main lists deletion, non_fast_forward, pull_request and required_status_checks.
- (3) `gh pr checks 5 --required` lists all five checks. Dependabot PR #5's mergeStateStatus is CLEAN with reviewDecision null, so the defaulted require_extra_approval_for_unattributed_changes=true does not demand an approval.
- (4) The live copy matches main-history.json. main-merge-gate differs only by those two GitHub-default fields; add them to the JSON in NIS-35 so the comparison is exact.
- Not yet observed: plain `gh pr merge` on a red PR (R2-F1). It needs a red PR, so it goes to NIS-35.
- AC #4 is now checked.
<!-- SECTION:NOTES:END -->
