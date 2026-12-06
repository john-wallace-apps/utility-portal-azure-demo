# Platform lane handoff: nisource-interview-03 (session a37d9bd7) → next agent (2026-12-06, Sun 10:56 ET)

main at `e0a4d22` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-06-platform-7a.md`.
Context at hand-off: 24%, about 240k (`claude-context`); why: card end, past the 200k start limit. Next card:
NIS-62 (compose creates the Kafka topics and .dlt topics from contracts/events/topics.json), taken FIRST,
ahead of NIS-22. John's word, 2026-12-06: "yes" to "Wrap up now? The fresh agent takes NIS-62 … first, ahead of NIS-22".

## Read first
1. `backlog` is not on PATH: `export PATH=/Users/john/.nvm/versions/node/v22.12.0/bin:$PATH`.
2. **Docker is shared and coordinated** (6 GB, 4 CPUs). The Coordinator (nisource-interview-9b) asks lanes
   to keep lane stacks DOWN unless driving, and may call a hold. Before spawning a reviewer, check for a hold:
   a reviewer's chained Docker test runs cannot be killed (classifier denies it) and must be waited out.
3. **The journal conflicts on every merge** while another PR lands (every card appends at the end of
   docs/journal.md). Merge main and keep both entries in time order just before merging; the new merge
   commit then needs a review round under --match-head-commit (NIS-48 needed round 3, NIS-59 asked John
   past round 3). Ask for the last round early, or merge main right before the final review round.
4. Never run another lane's stack name (`lane-stack up data` uses Data's volumes). To drive another
   profile, run compose under `-p upd-platform` with the platform env file and COMPOSE_PROFILES overridden
   (NIS-59's card shows how).
5. Build time stamps in the shell: `d=$(date …)`.

## John's standing words
- 2026-12-06 "yes": wrap up; the fresh agent takes NIS-62 first, ahead of NIS-22.
- 2026-12-06 "merge": NIS-59 merged on my check of a journal-only merge commit, with no round 4 (once only, not a standing rule).
- Still live from earlier handoffs: never `gh pr merge --admin`; Dependabot PR #5 waits until after the demo;
  review rounds past 3 need his word; rg-upd-dev deletion is gated, not before 2026-12-09 (Deploy's now).

## In flight, in order
None: no Platform branch, worktree, open PR or card In Progress. Queue (`tools/board/ready.sh Platform`):
NIS-62 (on John's word, first), then NIS-22 (observability; blocks NIS-30), NIS-24 (tunnel fallback),
NIS-46 (one-guard deletion-proof rule). NIS-62 still needs its plan; the card holds the shape and the ACs.

## Pending FROM John
None.

## Decided or promised TO John
- NIS-62 next (above). Created on John's "2. yes" (2026-12-06).

## Running or left behind
- Background: none. Lane stack upd-platform is DOWN (volumes kept).
- Azure: nothing of Platform's. rg-upd-dev / Service Bus Basic is Deploy's ($0/h idle).
- Worktrees: none of Platform's. Others: wt/NIS-17 (Services), wt/NIS-25 (Deploy), wt/NIS-37 (Data), wt/NIS-49 (UI).

## Shipped this session
- NIS-48 | PR #28 | payment processor is a job: gateway health route gone (404, tested), port 17N13 reserved.
- NIS-59 | PR #33 | payment-watcher healthcheck (compose up --wait exits 0 again); the data profile posts a
  payment file (keycloak, mock-cis, watcher; 7 containers, ~1.26 GiB). AC1 confirmed by Data at 10:11.
- Carded: NIS-59 (Coordinator's ask, for Data), NIS-62 (John's "2. yes").

## Seams and who owes what
- Deploy NIS-25 (Azure Bicep and azd, PR #31): Platform AGREED that Deploy adds `bash infra/tests/test-arm.sh`
  to ci.yml's tools job IN PR #31 (sign-in free, bash 3.2, `az bicep install` as its own step if needed,
  no dropped steps). On NIS-25. When it lands, check ci.yml still has every other step.
- Services NIS-17 (Mock CIS work queue, PR #32): Platform AGREED the mock-cis compose block gains
  KAFKA_BOOTSTRAP_SERVERS, ACCOUNT_SERVICE_INTERNAL_URL, ACCOUNT_INTERNAL_* and depends_on kafka healthy.
  NIS-59 added `profiles: [all, platform, data]` to the same block (expect a small conflict for Services).
- Data NIS-37: fixes services/payment-processor/README.md:68 ("profile all" → "all and data").
- From the 7a handoff, still open: when Deploy's NIS-28 deploy workflow lands, add its path to lanes.md's Deploy row.

## Evidence
On the cards: NIS-48 and NIS-59 notes (commands and outputs). Nothing in a scratchpad is cited.

## Traps and what I got wrong
- I told the Coordinator "clear" while my reviewer was still running; it then started more Docker runs.
  Memory: reviewer-docker-chains.
- A false knowledge-base claim (Docker cannot mount the scratchpad) came from misreading a missing-template
  failure; the reviewer caught it. Re-check a cause before writing it down as a rule.
- The NIS-59 drive note summed memory wrong (1.29 vs 1.26 GiB). Compute sums in the shell.

## Check me on
- NIS-48, NIS-59 Done: `backlog task NIS-59 --plain | head -8`; `git merge-base --is-ancestor 65ed4ff origin/main`.
- No Platform PR open: `gh pr list --state open` (35 UI, 32 Services, 31 Deploy, 5 Dependabot).
- Queue and NIS-62 content: `tools/board/ready.sh Platform`; `backlog task NIS-62 --plain`.
- The test-arm agreement is on NIS-25: `grep -n test-arm backlog/tasks/nis-25*`.

## Roster at hand-off (Sun 10:56)
Data nisource-interview-10, Deploy nisource-interview-a4, Platform nisource-interview-03 (me),
Services nisource-interview-60, UI nisource-interview-59: all LIVE. (No Coordinator entry in the roster;
nisource-interview-9b messages as Coordinator.)
