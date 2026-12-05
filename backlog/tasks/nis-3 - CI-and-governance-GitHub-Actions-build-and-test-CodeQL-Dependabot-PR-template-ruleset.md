---
id: NIS-3
title: >-
  CI and governance: GitHub Actions build and test, CodeQL, Dependabot, PR
  template, ruleset
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T05:34:47Z'
updated_date: '2026-12-05 08:07'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-1 review F6 (routed): tools/board/card-lock needs BSD shlock(1), which ships with macOS but not ubuntu-latest. A CI job that runs tools/board/test-*.sh must skip test-card-lock.sh on Linux (or install shlock); the Python suites (tools/lanes/test_*.py, tools/board/test_ready.py) run anywhere.

2026-12-05 from NIS-1 round 4: tools/board/board-commit.sh inherits card-lock's shlock(1) dependency (macOS only). Board commits never run in CI, so CI needs neither; skip tools/board/test-board-commit.sh on Linux along with test-card-lock.sh.

2026-12-05 from NIS-1 round 4 (inner finding 3, routed): board commits push straight to main (tools/board/board-commit.sh). The ruleset on main must leave that possible (e.g. a bypass for the repo owner or a path rule for backlog/** and docs/handoffs/**). Otherwise every board commit gets "[remote rejected]", which board-commit.sh treats as a rejection, retries three times and STOPS. The ruleset is a gated step (John's word).
<!-- SECTION:NOTES:END -->
