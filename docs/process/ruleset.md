# Rulesets on `main` (NIS-3)

Two repository rulesets protect `main`. Their definitions live in `.github/rulesets/` (the one home):
this page says what they do, what they do NOT do, and how John applies, verifies and rolls them back.
Applying or changing them is a gated step (`.claude/CLAUDE.md`): John's word, then John applies.

## What they do

| Ruleset | Rules | Bypass |
|---|---|---|
| `main-history` (`.github/rulesets/main-history.json`) | no deletion of `main`; no force push (non-fast-forward) | **nobody** |
| `main-merge-gate` (`.github/rulesets/main-merge-gate.json`) | a pull request is required (0 approvals: a solo owner cannot approve their own PR; squash merge only); the five checks below must pass, posted by GitHub Actions (`integration_id` 15368) so no other app or token can satisfy them; "up to date with main" is NOT required (board commits move main every few minutes) | repository **admin** role, always |

Required checks (the job names in `.github/workflows/`; renaming a job blocks every merge until the
JSON matches): `services`, `portal`, `tools`, `analyze (java-kotlin)`, `analyze (javascript-typescript)`.

Board commits (`tools/board/board-commit.sh`) push straight to `main` as fast-forwards: `main-history`
never blocks them, and they bypass `main-merge-gate` through the admin role.

## What they do NOT stop (say this, never "main is protected")

- **An admin pushing code straight to main, or merging over red checks.** Every agent pushes as the
  one admin account, and the bypass mode is `always`, so neither a direct push nor a plain
  `gh pr merge --squash` over failing checks is refused. The merge gate binds Dependabot and outsiders,
  not us. For agents the gate is the process: `/nis-implement` step 8 (review; checks read and `red`
  means stop and fix; CodeQL read).
- **A PR that edits a workflow can change its own checks** (a PR runs its own `ci.yml`): deleting a
  test step or renaming a job makes the required check hollow or missing. Only workflow
  *permissions* are a flagged path (`docs/process/card-review.md` §1); any other workflow edit gets
  ordinary review, which reads it.
- **Rewriting public history does not un-leak a secret.** Rotate first. Rewriting `main` means John
  disables `main-history` for the duration (gated), then re-enables it.

A stronger shape, if wanted later: a deploy key used only by `board-commit.sh` as the sole bypass
actor, so no agent can push code to `main` (counsel, NIS-3; a card of its own).

## Apply (John)

Order: NIS-3 merges with no ruleset → read the exact check names from its green run → apply →
verify → tell the live lane holders (`tools/lanes/claude-lane`).

```bash
R=john-wallace-apps/utility-portal-azure-demo
gh api -X POST repos/$R/rulesets --input .github/rulesets/main-history.json
gh api -X POST repos/$R/rulesets --input .github/rulesets/main-merge-gate.json
gh api repos/$R/rulesets --jq '.[] | "\(.id) \(.name) \(.enforcement)"'
```

(Or Settings → Rules → Rulesets → New → Import a ruleset, one JSON file each.)

## Verify

1. A board commit right after applying prints `PUSHED` (not `STOPPED:`).
2. The rules are in force on `main`: `gh api repos/$R/rules/branches/main --jq '.[].type'` lists
   `deletion`, `non_fast_forward`, `pull_request`, `required_status_checks`. (Never test the force
   push on `main` itself; a real non-fast-forward push would destroy other lanes' commits if it got
   through.)
3. The next PR shows the five checks as **Required**.
4. Live copy equals the file: `gh api repos/$R/rulesets/<id> --jq '{name,enforcement,bypass_actors,rules}'`
   compared with the JSON.

## Roll back

Set enforcement to `disabled` (Settings → Rules → the ruleset), or delete it:
`gh api -X DELETE repos/$R/rulesets/<id>`. (`evaluate` mode is Enterprise-only; not available here.)

## Related repo settings (state on 2026-12-05)

- Secret scanning and push protection: ON. Dependabot alerts: ON. Dependabot security updates: OFF
  (John's choice, NIS-3).
- Default workflow token permissions: read. CodeQL default setup: not configured (the workflow file
  is used instead; the two cannot run together).
- Optional, alerts only: secret scanning "non-provider patterns" (private keys, generic connection
  strings).
