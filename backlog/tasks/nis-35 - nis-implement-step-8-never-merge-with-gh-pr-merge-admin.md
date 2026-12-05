---
id: NIS-35
title: 'nis-implement step 8: never merge with gh pr merge --admin'
status: Later
assignee:
  - platform
created_date: '2026-12-05 16:43'
updated_date: '2026-12-05 17:20'
labels: []
dependencies: []
priority: low
ordinal: 16000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged (process text). Counsel: yes (a `.claude/**` change, one second reader). Size S.

From NIS-3 review round 2, finding F2 (John: "ok", 2026-12-05). Once the main rulesets are applied, `gh pr merge` on a PR with red required checks may refuse and suggest `--admin`. Every agent pushes as the admin account, and the merge gate's bypass is `always`, so `--admin`, or the REST merge endpoint, would merge over red CI or CodeQL. No written rule forbids it. Step 8's "red: stop and fix" is the only guard today.

- Add one line next to step 8's `gh pr merge` command in `.claude/skills/nis-implement/SKILL.md`: never pass `--admin` and never merge through the API over red checks.
- Point `docs/process/ruleset.md` ("What they do NOT stop") at it.
- Also fix the sentence there about a plain `gh pr merge` over red checks, using what the ruleset-apply verify step observed (NIS-3 R2-F1).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Step 8 of nis-implement forbids --admin and API merges over red checks
- [ ] #2 ruleset.md points at it and states gh's observed behaviour on a red PR
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from the NIS-3 ruleset apply: the live main-merge-gate (id 28823711) adds two GitHub defaults to the pull_request rule: require_extra_approval_for_unattributed_changes=true and required_reviewers=[]. Copy both into .github/rulesets/main-merge-gate.json so ruleset.md's verify step 4 compares exactly. Plain `gh pr merge` on a red PR has not been observed yet; observe it on the first red PR.
<!-- SECTION:NOTES:END -->
