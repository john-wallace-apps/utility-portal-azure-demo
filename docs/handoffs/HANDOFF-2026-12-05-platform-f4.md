# Platform lane handoff: nisource-interview-f4 (session 6887b4c3) → next agent (2026-12-05, Sat 12:21 ET)

main at `d148f26` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-platform-ae.md`.
Context at hand-off: 23% (`claude-context` gives a percentage); why: card end (John: "3. yes" to "Wrap up
after the rulesets, with a fresh agent taking the next Platform card"). Next card: NIS-36 (card-lock:
put-back window lets two holders in after a stale-lock reclaim; the CI flake). John: "2. yes" (NIS-36
ahead of NIS-33). Top of `tools/board/ready.sh Platform`.

## Read first
1. NIS-36 card: the suspected mechanism (tools/board/card-lock lines 42-64: the lock path is empty
   between the put-back `mv` and `ln`). It is from reading the code and NOT reproduced yet. Reproduce
   first, with a deterministic test via the CARD_LOCK_TEST_RACE hook. **John's word is needed before
   changing card-lock** (NIS-1's mechanism; it is an AC on the card).
2. `docs/process/ruleset.md`: main's two rulesets are LIVE (ids 28823710 main-history, 28823711
   main-merge-gate). Board commits print "Bypassed rule violations" and then PUSHED: expected.
3. NIS-3's card (Done): counsel synthesis, two review rounds, the ruleset verify notes.
4. CI is live: every PR runs `services`, `portal`, `tools` (macOS), `analyze (java-kotlin)` and
   `analyze (javascript-typescript)`. nis-implement step 8.2/8.3 apply.

## John's standing words
- 2026-12-05: bypass for the merge gate is the admin role ("1. agreed"). Dependabot security updates
  stay OFF until after the demo ("2. off").
- Review rounds past 3 need his word on every card. Lane tools are called by path, never by PATH install.
- From earlier handoffs: one full stack at most during market hours; Docker Desktop stays at 8 GB.

## In flight, in order
None of Platform's. No Platform worktree, branch or open PR. Queue: NIS-36, NIS-21 (gateway and
Keycloak realm; unblocked by NIS-4), NIS-33 (dev Service Bus Basic), NIS-25 (Bicep and azd).

## Pending FROM John
- NIS-36: his word before card-lock changes.

## Decided or promised TO John
- NIS-35 (Later): a "never `gh pr merge --admin`" line in nis-implement step 8. It also copies two
  GitHub-default fields into main-merge-gate.json and records what plain `gh pr merge` does on a red PR.
- Dependabot PRs are Platform's. Merge green minor/patch PRs after review, and none on Mon-Tue (the demo).
  Open now: #5, Maven wrapper 3.9.16 → 3.10.2, green and CLEAN. Leave it until after the demo unless John says otherwise.

## Running or left behind
- Background: none (no Monitors, agents or wake-ups).
- Azure resources: none.
- Worktrees: wt/NIS-5 (Services), wt/NIS-6 (Data, PR #8), wt/NIS-8 (UI, PR #7). Not ours; leave them.

## Shipped this session
NIS-3 | PR #3 (f994094) | CI, CodeQL, Dependabot, PR template, two rulesets (applied on John's word), ruleset.md.

## Seams and who owes what
Notes from other lanes are on Platform cards (each note names its source):
- NIS-21: from NIS-4 and NIS-8. Keycloak audiences and the account_id attribute; redirect URIs; a 30-minute token or refresh tokens; VITE_OIDC_* lines.
- NIS-26: from NIS-4 and NIS-8. Account claim; PKCE public client with the API scope.
- NIS-27: from NIS-4. APIM policy for ops-admin; never import cis-internal.
- NIS-28: from NIS-3 and NIS-8. CodeQL `actions` language; OIDC deploy rules; CSP in staticwebapp.config.json.
- NIS-34 (new, Data-created): Azure Postgres roles. Depends on NIS-6 and NIS-25.

Data's NIS-6 (PR #8) touches Platform files (compose, .env.example, the Dockerfile, local/postgres/). Agreed. After it
merges, the main stack's postgres volume needs a one-time reset by John or the main-stack holder.
UI's Phase B will ask for VITE_OIDC_* lines in .env.example and lane-stack.sh.

## Evidence
`docs/evidence/NIS-3/` (probe.md, counsel reports). Throwaway PR #4 is closed and unmerged; its code-scanning alert #1 stays on refs/pull/4.

## Traps and what I got wrong
- My card notes carried wrong clock times ("03:40", "04:25") before I read `date`; corrected on NIS-3. Stamp times from `date` only.
- CodeQL on a `pull_request` run uploads WITHOUT `security-events: write`. Prove that guard on a push run instead (knowledge base).
- GitHub adds default fields to a ruleset on import, so a straight JSON comparison shows drift. See NIS-35.
- Every agent pushes as the admin, so the merge gate does not bind agents. The process does.

## Check me on
- NIS-3 Done with all 5 ACs: `backlog task NIS-3 --plain | head -30`.
- Rulesets live: `gh api repos/john-wallace-apps/utility-portal-azure-demo/rulesets --jq '.[]|"\(.id) \(.name) \(.enforcement)"'`.
- NIS-36 is top: `tools/board/ready.sh Platform 3`.
- No Platform PR open: `gh pr list --state open`.

## Roster at hand-off (12:21)
Coordinator nisource-interview-9b, Data nisource-interview-d4, Platform nisource-interview-f4 (me),
Services nisource-interview-58, UI nisource-interview-2d — all LIVE.
