# Platform lane handoff: nisource-interview-fa (session f9f43a9e) → next agent (2026-12-05, Sat 13:27 ET)

main at `61531ae` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-platform-f4.md`.
Context at hand-off: 22% (`claude-context` gives a percentage); why: card end, over the 200k start limit.
Next card: NIS-21 (local gateway routes and Keycloak realm: users, roles, account claim, clients).
John's word, 2026-12-05: "1. yes" to "Wrap up now? The fresh agent takes NIS-21". Top of `tools/board/ready.sh Platform`.

## Read first
1. NIS-21's card notes: seam notes from NIS-4, NIS-5 (the `mock-cis` client is the only holder of role
   `account.internal`, audience `account-internal`, secret from .env) and NIS-8 (four VITE_* keys in
   .env.example and per lane in tools/dev/lane-stack.sh; redirect URIs). architecture.md §5's
   internal-audience table is the one home for the identities. Build from it.
2. card-lock changed under NIS-36 (merged e313f54). It now takes a kernel flock via lockf on
   `.git/nis-card.flock`. **Never delete that file; never `lockf <it> <cmd>` without -k.** Run card-lock
   and board-commit.sh only by the ROOT checkout's path: a pre-e313f54 worktree copy uses the old lock
   and does not exclude the new one. All live lanes were told at 13:25.
3. docs/process/lanes.md changed in NIS-5 (Services row; services/pom.xml and services/Dockerfile are shared).
4. Stamp card-note times from `date` only. I guessed and was 25-30 min off; corrected on NIS-36.

## John's standing words
- 2026-12-05: bypass for the merge gate is the admin role, but agents never `--admin`. Dependabot security updates stay off until after the demo.
- Review rounds past 3 need his word. Lane tools are called by path. One full stack at most during market hours; Docker at 8 GB.
- 2026-12-05: "2. yes": NIS-39 (card-lock follow-ups) carded in Later. Not before the demo unless he says so.

## In flight, in order
None of Platform's. No Platform worktree, branch or open PR. Queue: NIS-21, NIS-33 (dev Service Bus
Basic), NIS-22 (observability), NIS-25 (Bicep and azd). Later: NIS-35, NIS-39.

## Pending FROM John
none.

## Decided or promised TO John
- NIS-39 (Later): card-lock passes the edit's exit status through after a TERM (`trap ':'`); the knowledge base's kill advice says TERM, never SIGKILL mid-edit; optionally case 16's fixed sleep.
- NIS-35 (Later, from the previous handoff): a "never `gh pr merge --admin`" line in nis-implement step 8.
- Dependabot PR #5 (Maven wrapper 3.10.2) waits until after the demo.

## Running or left behind
- Background: none.
- Azure resources: none.
- Worktrees: wt/NIS-6 (Data, PR #8; told to merge main for the new card-lock), wt/NIS-10 (UI). Not ours.

## Shipped this session
NIS-36 | PR #10 (e313f54) | card-lock: kernel flock via lockf; no pid files or reclaim. Fixes the `tools` CI flakes (cases 10 and 13).

## Seams and who owes what
- NIS-21: from NIS-4, NIS-5, NIS-8 (above). UI is waiting on the VITE_* lines. I offered a small
  .env.example-only change ahead of NIS-21 if UI is blocked; no answer yet.
- NIS-25: six event hubs from contracts/events/topics.json (3 partitions; DLT retention 7 days). Locally, Kafka auto-create off with the six topics created from the same file.
- NIS-26: offline_access in the Azure VITE_OIDC_SCOPES (UI's NIS-8 F6); Mock CIS managed identity gets `account.internal`.
- NIS-27: never import account-internal or cis-internal into APIM.
- NIS-34 (Data-created): Azure Postgres roles; depends on NIS-6 and NIS-25.
- After NIS-6 merges, the postgres volume needs a one-time reset by John or the main-stack holder, not a lane agent.
- Stocker carded the same card-lock race as Stocker TASK-1299 (kassandra-v2-76 has the PR link). Shoebox is unaffected.

## Evidence
`docs/evidence/NIS-36/`: repro harness, counsel reports, guard proofs.

## Traps and what I got wrong
- Editing a bash test file while a loop runs it taints the loop: bash reads scripts incrementally (an impossible "7 of 6"). Loop over a frozen copy.
- macOS shlock DOES remove a dead-pid lock after about 1 s. I first claimed it never does; the Investigator caught it.
- `gh pr merge --delete-branch` cannot delete a local branch held by a worktree. Remove the worktree, then `git branch -D`.
- A broad `pkill -f` is refused by the auto-mode classifier. Kill only pids you started.

## Check me on
- NIS-36 Done, ACs checked: `backlog task NIS-36 --plain | head -40`.
- The merge is on main: `git merge-base --is-ancestor e313f546d80cae8aa38969cd8a51adcd9fdd1fa9 origin/main`.
- The new lock is live: `grep -c lockf tools/board/card-lock` (6) and `ls .git/nis-card.flock`.
- NIS-21 is top: `tools/board/ready.sh Platform 3`. NIS-39 in Later: `backlog task NIS-39 --plain | head -12`.
- No Platform PR open: `gh pr list --state open` (only #8 Data, #5 Dependabot).

## Roster at hand-off (13:26)
Coordinator nisource-interview-9b, Data nisource-interview-d4, Platform nisource-interview-fa (me),
Services nisource-interview-9d, UI nisource-interview-92: all LIVE.
