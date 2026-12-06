# NIS-51 (split a Deploy lane off Platform) — Risk steward, rules mode

2026-12-05, against 8c7b7e4 (wt/NIS-51), with the Investigator's report as fact.

## Read

The change is prose, a status list and frontmatter: no code, no secret, no Azure call, nothing
irreversible. Every line can be undone by a revert. It touches no flagged path itself. The risk is
not in the diff. It is in what the split does to ownership of the flagged paths that move:
`infra/**` identity and Key Vault rules (NIS-25, NIS-34), Entra app roles that define `ops-admin`
(NIS-26, class 2), and the OIDC deploy workflow's `permissions` (NIS-28, classes 1 and 2), all
`card-review.md` §1. Each moved card keeps its "Risk flag: flagged" line and its security notes
(checked: the NIS-25 Event Hubs Send-rights note, 21:33, is on the branch's copy; the moved cards'
diff is only `status`, `assignee`, `updated_date`). So the flags go with the work to the new lane.
A fresh Deploy agent reads them in the cards it takes.

## How it could malfunction

1. **The CodeQL `actions` scan falls between the lanes (class 1/2, plausible).** NIS-28's note
   (line 37, from the NIS-3 counsel) says: add `actions` to `.github/workflows/codeql.yml` and its
   check to `.github/rulesets/main-merge-gate.json`. After the split, both files are Platform's, and
   the workflow they would scan is Deploy's. A Deploy agent that stays inside its own paths, as
   `lanes.md` tells it to, ships a workflow holding `id-token: write` and Azure deploy rights that no
   scanner checks for workflow injection. That is how a stranger's branch name or PR title gets the
   run's Azure identity. The existing rule ("with that lane's agreement on the card") covers it, but
   only if someone asks. **Fix here, one line:** this PR already rewrites NIS-28. Add Platform's
   agreement as a note on it: "Deploy edits the codeql.yml matrix line and the ruleset check name
   for this card; Platform agrees (NIS-51). The ruleset re-apply stays John's gated step." Cost: one
   note. If we do nothing: it depends on the Deploy agent reading line 37 and asking Platform.
2. **A security note lost in a merge conflict (class 2/4 guard, low likelihood).** The PR rewrites
   six card files that other lanes append notes to. GitHub flags a conflict, so nothing is lost
   silently. The danger is a hand resolution that keeps the branch's copy and drops a newer note,
   such as a Send-rights rule. The plan's mitigation (take theirs, then re-apply the two fields) is
   right. Add one check after the squash-merge:
   `git show <merge> -- backlog/tasks/` shows only `status`/`assignee`/`updated_date` lines on the
   six cards. Cost: one command.
3. **Not a finding (checked):** the gated steps (rulesets, GitHub secrets, first `azd up`, deleting
   resources) bind any lane, so Deploy gains no authority Platform did not have. Review cards from
   `dev-practices.json` still land in Platform: misfiled, harmless. The stale "ask Platform" on
   NIS-17 and the stale "Lane: Platform." description lines on the moved cards misroute a question.
   They cannot leak or post anything. They belong to the Architect or Pragmatist seat.

NOT DOING (no Deploy port block, no Deploy handoff doc): neither gap is never-exempt. The flags and
seams are on the cards, and `card-review.md` §1 already names `infra/**` and workflow permissions.

## Smallest right version

As committed, plus the NIS-28 agreement note (1 line) and the post-merge frontmatter-only check
(1 command). Size stays S.

## Slope

Neutral to good. The split adds a session but no gate, approval or state, so it adds no ceremony.
It also puts the four flagged Azure cards in front of one agent whose whole lane is them.

## Recommendation

Merge with item 1 added on NIS-28 in this PR, and item 2 run after merge. Neither needs John.
Nothing here is a never-exempt gap to escalate.

## What would change my mind

If NIS-28 is re-planned to write no new workflow (a deploy job inside `ci.yml`, Platform's file),
item 1 becomes Platform's own concern and the note is unnecessary. If the Deploy holder turns out to
be the same session as Platform, both items are moot.
