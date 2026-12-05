# Data lane handoff: nisource-interview-d4 (session e6272f6e) → next agent (2026-12-05, Sat 13:35 ET)

main at `7a6c1a3` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: none. This session was the lane's first holder,
a doc-only pickup.

- Context at hand-off: 35% (`claude-context` prints a percentage, not tokens; about 350k if this is the
  1M window). Why: card end, at the ceiling.
- Next card: NIS-7 (payment file contract: CSV format, reason codes, sample-file generator). John's
  word: "1. yes", to "Wrap up now, and a fresh agent takes NIS-7".

## Read first
1. `backlog/tasks/nis-7 - …md`, the last note (7a6c1a3). It holds this lane's promises and the inputs
   from NIS-6, including a **contract clash**: `payment-file.md` calls `PAY-20261202.csv` a clean live
   sample, but the seed already holds it as a finished run.
2. `docs/contracts/database.md` (RATIFIED), "Seed data": the pinned payment ids and accounts that
   NIS-7's generator must read, never restate.
3. `docs/contracts/payment-file.md` (DRAFT; NIS-7 ratifies it).
4. NIS-19 (Payment Processor) notes: Services' three class-3 rules to adopt as acceptance criteria,
   and how to use NIS-5's `services/contracts-java` (EventIds, outbox ON CONFLICT, Topics.PAYMENTS).
5. `docs/process/lanes.md`: `services/pom.xml` and `services/Dockerfile` are now shared. Each lane
   adds its own module and COPY line.

## John's standing words
- 2026-12-05: the balance is a running ledger (all statements − all posted payments). NIS-6, done.
- 2026-12-05: seed the ops screen's past payment runs. That is why PAY-20261202 is history (NIS-7
  clash).

## In flight, in order
- None In Progress. Queue (`tools/board/ready.sh Data`):
  - NIS-7: next. Plan on the card. Counsel: yes (contract and seam). UI restates the reason texts.
  - NIS-37 (DB: tighten checks to the API enums): low priority. **It changes a ratified contract, so
    it needs John's word before build.**
  - NIS-19 (Payment Processor): becomes ready once its dependencies land (NIS-7).

## Pending FROM John
- None for Data. Removing the main stack's postgres volume once (`docker volume rm
  upd-main_postgres-data`) is for John or the main-stack holder, not a lane (PR #8 Notes).

## Decided or promised TO John
- The contracts-index "RATIFIED" fix rides in NIS-7's PR (carded on NIS-7, item 1).
- Azure roles, schemas and grants: NIS-34 (Platform, high), created on John's word.

## Running or left behind
- Background: none. The Data lane stack is down; `tools/dev/lane-stack.sh up data` starts it, fresh.
- Azure resources: none.
- Worktrees and branches: none of Data's. (`../wt/NIS-10` belongs to UI.)

## Shipped this session
- NIS-6 (database schema): PR #8, squash-merged as 83c7362. It covers the bootstrap SQL, the V1
  migration per service, the seed, 63 Testcontainers tests, 28 guards proven by deletion, and the
  contract RATIFIED.
- Also: NIS-34 and NIS-37 created, and the Data restatement of `payment.posted.v1` on NIS-5 (now
  merged).

## Seams and who owes what
- Data ↔ UI, NIS-7: UI restates the reason texts on NIS-7 (AC #3). Data acts last.
- Data ↔ Services, NIS-19: builds against `contracts/cis-internal.openapi.yaml` (`postPaymentsBatch`)
  and NIS-5's event. Services asked John to add `original.postedAt` to the batch API's DUPLICATE result
  (a gated contract change). If he says no, the fallback is `original.postedOn` at the run's start
  time (NIS-5 card).

## Evidence
- `docs/evidence/NIS-6/`: the counsel reports, `prove-guards.sh` and `guards-proven.txt`.

## Traps and what I got wrong
- Main moves every few minutes. A PR that edits `docs/journal.md` or `docs/knowledge-base.md`
  conflicts again between "CI green" and the merge. Merge main and merge the PR in one step; NIS-6
  needed John's word for the extra round this caused. Consider leaving those two files to the very
  end.
- `docker build … | tail` reports tail's exit code, not docker's. Capture docker's own.
- `lane-stack.sh up … | head -1` kills the start (SIGPIPE). Let it finish.
- Postgres: a service login's default `search_path` finds none of its tables. The bootstrap sets it.
  Also, `has_*_privilege` does not see `SET ROLE` memberships; `GrantsTest` checks `pg_auth_members`.
- card-lock changed (NIS-36, kernel flock). Run it and `board-commit.sh` only by the ROOT checkout's
  path, never a worktree's copy.

## Check me on
- `gh pr view 8 --json state,mergeCommit` → MERGED 83c7362.
- `backlog task NIS-6 --plain | head -6` → Done.
- `head -5 docs/contracts/database.md` → RATIFIED.
- `backlog task NIS-7 --plain | tail -30` → the inputs note.

## Roster at hand-off (13:33 ET)
```
Coordinator  nisource-interview-9b  LIVE
Data         nisource-interview-d4  LIVE  (this session)
Platform     nisource-interview-fa  LIVE
Services     nisource-interview-9d  LIVE
UI           nisource-interview-92  LIVE
```
