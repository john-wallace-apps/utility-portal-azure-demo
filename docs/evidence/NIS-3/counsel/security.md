# NIS-3 counsel: Compliance and security (plan at 1508e32), 2026-12-05

## Read

The workflow hygiene in the plan is right and needs nothing added. It has `contents: read` at the
top level, `security-events: write` only on the CodeQL job, SHA pins, `persist-credentials: false`,
no `pull_request_target`, no `${{ github.event.* }}` inside `run:`, and no secrets at all. The repo
default is already `read`, and `can_approve_pull_request_reviews` is false (Investigator #2). On a
public repo, PRs from forks get a read-only token and no secrets, so CI running outside code on the
runner can reach nothing. Today there is no OIDC and no stored credential, which is correct: nothing
deploys yet (NIS-28).

The exposure question is what the ruleset really constrains. Every agent pushes as
john-wallace-apps, the only collaborator and an admin (Investigator #5). Option (a) bypasses with mode
`always` for the admin role, and **bypass covers every rule in the ruleset**. That includes
`non_fast_forward` and `deletion`, not only the PR and checks rules. So under (a), an agent's
accidental `git push --force origin main` still succeeds. The plan's line "the ruleset stops accidents
and outsiders, not us" is true for the PR rule. It is not what the plan intends for history.

Corrections I take as fact: secret scanning and push protection are **already on** (Investigator #1).
So the class 1 guard against a pushed secret exists today, and it applies to admin pushes too. The
NOT DOING line "I will ASK John to turn them on" should instead read "verified on, 2026-12-05". Dependabot
alerts are on. Dependabot *security updates* are off (a gated setting).

## Smallest right version (about +25 lines over the plan)

1. **Split the ruleset in two (rank 1).** `main-history.json` covers `deletion` and `non_fast_forward`
   with **no bypass**. `main-merge-gate.json` covers `pull_request` and `required_status_checks` with
   the admin role bypassing, as in (a). board-commit.sh only fast-forwards (it does `pull --rebase` and
   then pushes, Investigator #16), so the history rules never block it. With the split, the
   no-force-push rule binds agents as well. The way out is unchanged: to scrub a leaked secret from
   history, John disables `main-history` for the duration, and ruleset.md says so. Verify after
   applying: a board commit prints PUSHED, and `git push --force` on a scratch commit is refused.
2. **Pin required checks to GitHub Actions (rank 2).** Set `integration_id: 15368` on each required
   check, so a status posted by another app or token cannot satisfy it. Separately, ruleset.md and the
   reviewer should state the one honest limit: a PR runs **its own** version of `ci.yml`, so a PR that
   edits a workflow can make its own checks pass. The only guard for that is review of
   `.github/workflows/**`, which card-review.md §1 already flags. Nothing new is needed, only the
   sentence.
3. **The throwaway PR for AC #5 (rank 3, a note for the implementer).** `refs/pull/<N>/head` stays
   public on GitHub after the PR is closed and the branch deleted. Plant only the SQL concatenation.
   Never plant a secret-shaped string "to test push protection", and never use real data. Push
   protection is verified by its setting, not by a test.

Put to John at the same gated moment, optional and one line each: turn on Dependabot security
updates (alerts are already on; if we do nothing, fixes arrive only through the weekly version
PRs), and set "require approval for all outside collaborators" for fork PR runs (if we do nothing, a
stranger's PR can use runner minutes, with no secrets reachable). Do not add Dependabot auto-merge.

**For NIS-28, recorded here so the pattern holds:** set `id-token: write` only on the deploy job; use
OIDC federation with the subject bound to a GitHub `environment` restricted to `main`, never to
`pull_request`; store no Azure secret in the repo.

## Slope

Flat. This is one new concern (`.github/`) with one home, and point 1 swaps one JSON file for two
rather than adding a mechanism. `actions: read` on the CodeQL job is needed only on private repos.
It is harmless, so I do not ask to remove it.

## Recommendation

Approve the plan with points 1 to 3 folded in. Take option (a) for the merge gate only, not for history.

## Steelman, and what would change my mind

The Pragmatist will say that one ruleset is simpler and that John can undo a force-push from a local
reflog. That is true, but an agent's clone is the only reflog that would hold the lost commits, and
the split costs one file. I would drop point 1 if GitHub turned out not to allow two rulesets on one
branch with different bypass lists. To my knowledge it does, because rulesets layer, but this is
unchecked here (Investigator #27), so read it from docs.github.com before John applies the rulesets.
I would also drop point 1 if board-commit.sh ever needed a non-fast-forward push. It does not.
