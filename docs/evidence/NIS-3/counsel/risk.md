# NIS-3 counsel: Risk steward (plan at 1508e32), 2026-12-05

## Read

Nothing in this card can post a payment or touch customer data (never-exempt classes 3 and 4). The
flagged path is `.github/workflows/**` permissions (classes 1 and 2). The plan already has the right
guards there: `contents: read`, `pull_request` and never `pull_request_target`, no `github.event.*` in
`run:`, actions pinned by SHA, `persist-credentials: false`, and no secrets at all. The repo default
for workflow tokens is already `read` (Investigator #2), so a missing `permissions:` block still gets
a read-only token. Almost everything here can be undone with a PR. Only two things cannot, so the
rigour goes on those two:

1. **History on main.** The plan's ruleset gives the admin role bypass mode `always`. Every agent
   pushes as that one admin account (Investigator, "Who the ruleset constrains"). So the
   no-force-push and no-deletion rules bind nobody. How it goes wrong: an agent's rebase or recovery
   step runs `git push --force origin HEAD:main` from a stale checkout (main moves about every
   minute, Investigator #18). Every other lane's board commits since that checkout vanish from
   origin. board-commit.sh's checks only compare its own file, so nothing notices. Getting them back
   depends on someone's local reflog. Of everything in this card, this is the only step a session
   could take by accident that cannot be undone with a PR.
2. **Anything pushed in AC #5's throwaway PR stays readable for good.** `refs/pull/<N>/head` stays
   readable on a public repo after the PR is closed and the branch deleted. The planted line must be
   fake code only (SQL string concatenation over a made-up table). No secret-looking string, no
   attempt to "test secret scanning" with a fake key, no sample customer row.

## Correction to the plan

- **Secret scanning and push protection are already ON** (Investigator #1). Drop that NOT DOING item
  and the ask to John. The plan was right to raise class 1 rather than park it. The premise was wrong.

## Smallest right version (ranked; adds about 15 lines of JSON and 3 lines of docs)

1. **Split the ruleset in two (recommended).** Ruleset A: `deletion` and `non_fast_forward` on the
   default branch, with **no bypass**. Board commits are fast-forward pushes (pull --rebase, then
   push), so they still work. Ruleset B: `pull_request` and `required_status_checks`, admin bypass
   per option (a). This replaces nothing and changes no process. It protects the one thing that
   cannot be undone, at no cost to board commits. ruleset.md's verify step stays as it is: one board
   commit prints PUSHED. Add one line to ruleset.md: rewriting main (say, to scrub a secret) means
   John disables ruleset A first, a gated act. For a leaked secret, **rotate first**: rewriting
   public history does not un-leak it.
2. **Write the AC #5 rule into the plan's "For the implementer"**: the throwaway PR holds fake code
   only, no secret-looking strings, no customer-like data. The reason is that PR refs are permanent.
3. **Optional, one click on the same visit as the ruleset:** ask John whether to turn on secret
   scanning's `non_provider_patterns` (private keys, generic connection strings). It is off today.
   Azure keys are provider patterns and are already covered. I would offer it, not push it: it
   raises alerts only, and the architecture uses managed identity, not connection strings.

## Ceremony to avoid

- Do not ask for Dependabot security updates, the `code_scanning` ruleset rule, or `sha_pinning_required`.
  None of them closes a never-exempt gap. The pins plus Dependabot github-actions already cover the
  supply chain for a four-day demo.
- The plan's three guards proven by deletion are enough. Deleting `contents: read` in ci.yml would not
  fail anything, because the repo default backs it up. Do not invent a test for that guard. Record that
  the repo setting is the second layer.
- A ruleset with admin bypass `always` is not a merge gate for agents. The plan says this honestly:
  nis-implement step 8 stays the real gate. Do not add machinery to fake one.
- Do not upload test-report artifacts from CI. On a public repo, any signed-in user can download
  them. None are planned, so keep it that way.

## Slope

CLEAN. The card adds `.github/` from nothing and a single copy of the shlock skip list, which has
its stated reason. A wrong ruleset fails safe: board-commit STOPS with the commit kept locally
(board-commit.sh:89-92), and the rollback is in ruleset.md. A stuck local commit blocks the next
board pushes from the root checkout until it is cleared. The plan's verify-right-after-applying
step catches that within one commit.

## What would change my mind

- If the GitHub docs show that `non_fast_forward` with no bypass also rejects something board-commit.sh
  does (it should not: board-commit never force-pushes), item 1 falls back to the single ruleset, and
  "never force-push main" goes into ruleset.md as a process rule.
- If a second human or a bot account with push rights is added, the admin bypass `always` needs a
  second look.
