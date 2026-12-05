# NIS-3 counsel: Operator (plan at 1508e32), 2026-12-05

Seat: site reliability and cost. Trigger: the weekly CodeQL cron, the weekly Dependabot schedule, and CI runner cost and reliability. I used the Investigator's corrections: secret scanning and push protection are already ON, and there are no Testcontainers tests yet.

## Read

**Cost: $0.** The repo is public (Investigator #5), so GitHub-hosted standard runners, Actions cache and CodeQL cost nothing. No Azure resource is involved. The cost that matters is **runner concurrency and noise**, not money.

**The main operational gap: `push: main` fires on every board commit.** The plan has no path filter. That was chosen so PRs always report their required checks, which is right for `pull_request`. It also applies to `push: main`. Main got about 45 commits in about 3 hours today, mostly `backlog/**`, often under 1 minute apart (Investigator #18; `git log` shows 65 backlog file-touches since 00:00). Each of those pushes starts 5 jobs (services, portal, tools, and 2 CodeQL). With per-ref `cancel-in-progress`, almost every run on main is cancelled by the next board commit. So:
- main's status is a constant stream of cancelled runs. That is a "red" that means nothing, and it trains everyone to ignore red on main.
- the CodeQL baseline on main rarely completes. PR alert diffs are compared against it.
- the Free plan allows 20 concurrent jobs (my knowledge, not checked). Four lanes with one PR each is already 20 jobs, and board-commit runs queue on top of them. PR checks then wait on runs that only test a card file.
- a real failure on main emails John (the pushing actor) once per run. Agents never see that email.

The fix is about 6 YAML lines in both workflows: `push: branches: [main]` with `paths-ignore: ['backlog/**', 'docs/handoffs/**', 'docs/journal.md']`, and **no** filter on `pull_request`, so required checks always report. Also: `cancel-in-progress: ${{ github.event_name == 'pull_request' }}`, so a code push to main is never cancelled. A push filter cannot block anything, because rulesets gate PRs, not pushes.

**Dependabot will act on day one, mid-sprint.** When `dependabot.yml` lands, it starts a run straight away (my understanding; confirm on the first merge). That gives up to 4 grouped PRs (one per ecosystem), each running CI, with no card and no lane owner. Two of them can break the build:
- the docker ecosystem at `/services` will offer `eclipse-temurin:25-*` over `21-*`. That breaks the enforcer `[21,22)` (pom:77).
- Spring Boot, Vite and React majors in an npm or maven group.

Smallest fix: `ignore: update-types: ["version-update:semver-major"]` on maven, npm and docker. Name an owner in the plan: Platform triages Dependabot PRs, merging green minor or patch PRs and closing the rest. Then they do not sit open and get read as "fine". Set `day:` to Wednesday, so the first scheduled run after the first one falls after Tuesday's demo.

**Scheduled CodeQL: who is told.** A failed scheduled run emails the account that last edited the cron line (john-wallace-apps). New alerts from the weekly scan only appear on the Security tab, which nobody reads. The first Monday cron fires once before the demo. For four days I accept this: the PR-time scan is the real gate. Gap: "if we do nothing: a weekly-only alert on main sits unread until someone opens the Security tab."

**`tools` as a required check before it has ever run on Linux.** `lanes.py:211,220` parses `ps -o lstart=` (Investigator #13). Its Linux procps output has never been tested. Do not put `tools` in the ruleset until it has gone green on a runner. If it goes red, fix the parse in this card. Never skip it quietly. A required check that never reports (a renamed job, a matrix name that differs) blocks every PR. The plan already reads the names from a green run, which is good.

**Rollout and rollback order** (add it to ruleset.md):
1. merge NIS-3 with no ruleset;
2. read the exact check names from a green PR run;
3. John applies the ruleset;
4. verify: (a) a board commit prints `PUSHED`; (b) a trivial PR shows the 5 required checks and `mergeStateStatus: BLOCKED` until they pass; (c) tell the live lane holders.

The plan's way out says "set enforcement to evaluate". As far as I know, `evaluate` is offered only on Enterprise plans, so on a personal repo it is probably unavailable (a guess; cite docs.github.com). The rollback is `enforcement: disabled` or DELETE. board-commit.sh's 3-try `STOPPED` is the alarm if a board commit is refused. That is a loud signal, which is good.

**Bypass `always` and the merge path (a guess, verify at step 4).** With bypass, `gh pr merge` should still refuse failing required checks unless `--admin` is passed. nis-implement:215 does not pass it. If that holds, the ruleset does bind agents at merge, not only outsiders. That is worth one line in ruleset.md: "never `--admin`".

## Smallest right version
The plan as written, plus the push path filter and PR-only cancel (about 6 lines per workflow), Dependabot semver-major ignores and an owner (about 6 lines), and the rollout order and verification in ruleset.md (about 10 lines of prose). Still band M.

## Slope
Flat. It adds one filter list, which duplicates "what a board commit touches" (lanes.md and board-commit.sh). It deletes nothing, and nothing can go: the alternative is cancelled runs on main forever.

## Recommendation (ranked)
1. `paths-ignore` on `push: main` only, and cancel-in-progress for PRs only, in both workflows.
2. Dependabot: ignore semver-major for maven, npm and docker; Platform owns triage; Wednesday schedule.
3. ruleset.md: the 4-step rollout order. Require `tools` only after a green Linux run. Rollback via `disabled` or DELETE, not `evaluate`. "Never `--admin`."

## What would change my mind
- On 1: if board commits moved to a PR flow (option b), the filter would be moot.
- On 2: if John wants the Dependabot majors as a live demo point, then keep them, but only after the demo.
- On rollback: if docs.github.com shows `evaluate` on personal repos, keep the plan's wording.
