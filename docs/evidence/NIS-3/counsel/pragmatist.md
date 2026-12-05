# NIS-3 counsel: Pragmatist (plan at 1508e32), 2026-12-05

## Read

The plan is about the right size. It builds the card's ask and very little beyond it. Its NOT DOING list
is honest, and option 1(b), which would rewrite board-commit.sh, is correctly turned down. NIS-3 is a
Saturday foundation card, NIS-28 (the Azure deploy pipeline) needs it on Monday, and it fits Saturday
**if** two places do not grow. The plan carries one wrong premise: per the Investigator, secret scanning
and push protection are already ON (claim 1). So the gated "ask John to turn them on" item can go, and
John is asked one less question.

## Smallest version that is right (rough size)

| File | Lines |
|---|---|
| ci.yml (3 jobs) | ~80 |
| codeql.yml | ~45 |
| dependabot.yml | ~40 |
| PR template | ~20 |
| rulesets/main.json | ~40 |
| ruleset.md (docs, not code) | ~50 |

That is about 225 code lines, inside M (101-300). It matches the plan; nothing needs to come out.

## Where it will grow (size honesty)

1. **The `tools` job on Linux.** The Investigator (claim 13) says `lanes.py` calls `ps -o lstart=`, and
   no one has run it on procps. If it fails, the temptation is to "fix" lanes.py inside NIS-3, which is
   NIS-1's process tooling, not CI. Add a trigger: if a tools suite fails on Linux and the fix is more
   than a few lines, skip that suite in ci.yml with its reason and card the fix. Do not make NIS-3
   about porting tools.
   *If we do nothing:* that suite runs only on macOS, which is where it runs today.
2. **CI round trips.** Each push to fix CI is a 3-8 minute wait. AC #5 and the three guard proofs can
   all go on **one** throwaway PR as successive commits, which costs three CI cycles, not three PRs:
   - drop `security-events: write`, and the upload fails;
   - restore it and plant the SQL concatenation, and an alert is raised;
   - add a failing test, and CI goes red;
   - close the PR.

   The re-plan trigger (over ~600 lines, or review round 3) misses calendar time. Add: "CI still not
   green after ~2 hours of iteration: stop and re-plan."

## What to trim or tighten (ranked, at most three)

1. **Remove the secret-scanning ask** (it is already on). Nothing to build.
2. **Dependabot noise during the sprint.** Merging the config triggers a first run at once. At up to 2
   PRs per ecosystem, that can be about 8 PRs on Saturday, and "weekly" defaults to Monday, our Azure
   day. Each one competes for review and attention. In the plan, say three things:
   - Ignore `version-update:semver-major` (about 3 lines). A Spring Boot or React major bump four
     days before a demo is pure risk.
   - Set open-pull-requests-limit 1.
   - Dependabot version PRs stay unmerged until after the demo, unless a PR fixes a security alert.

   *If we do nothing:* PRs pile up, red or green. That does no harm unless someone merges one on
   Monday.
3. **Say plainly what the ruleset protects.** Per the Investigator, an admin bypass in mode `always`,
   with john-wallace-apps as the only actor, means the PR and checks rules bind no one but Dependabot.
   They also block force push and deletion. I agree with option (a): (b) costs a day and (c) loses the
   talking point for a ~40-line JSON. But ruleset.md and NIS-31 (demo talking points) must not claim
   "main is protected" more than it is: the merge gate is the process, backed by visible checks. That
   is one sentence, not a mechanism.

## Deferrals to confirm (each needs John's word, as repo settings)

- Dependabot security updates. *If we do nothing:* alerts still appear; no auto-PR.
- Limiting repo merge methods to squash in the repo settings. *If we do nothing:* the ruleset's
  squash-only rule already covers PRs.

Neither is never-exempt.

## Slope

**Clean.** It adds new files with no history and one copied skip list, whose reason is recorded. It
does not cross into another lane: `.github/` and `docs/process/` belong to Platform. Never-exempt
class 1 is untouched and is better served than the plan thought.

## Recommendation

Go, at M, with the three changes above and the two extra re-plan triggers (a tools suite that needs a
port; CI still red after ~2 hours). Take the Node version from README:24 (22), not 24, unless a source
for 24 turns up: one line, and no surprise build differences.

## What would change my mind

- If the first CI run shows a Testcontainers or Docker problem on the runner, I would still not build
  for it now. No test uses Testcontainers yet (claim 9), so it is the next card's problem.
- If John wants the ruleset to actually bind agents, (b) becomes worth its cost. That is his call, and
  it would be its own card after the demo.
