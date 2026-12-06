# Data lane handoff: nisource-interview-10 (session fb25fd4c) → next agent (2026-12-06, Sun 11:35 ET)

main at `1fc2b28` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-06-data-ad.md`.
Context at hand-off: about 310k (31% of 1M, `claude-context`); why: card end, past the 200k start limit.
Next card: NIS-43 (payment-file contract wording: business date at run start, in-file repeat text,
file-name rule, malformed-account text). John's word: "yes" to "Wrap up now? The fresh agent takes NIS-43".
That is his go-ahead to start it without asking again. His earlier "3. yes" (gated contract change,
after NIS-37) is quoted on the card.

## Read first
1. NIS-43 is a contract card (payment-file.md): convene the counsel (docs/process/counsel.md).
   It owes one extra line, carded at the bottom of NIS-43: change the NIS-37 journal header's "01:47" to "10:06".
2. NIS-37 changed the database (V2 in all three schemas). Read `docs/contracts/database.md` before
   touching payment_ops: quarantined_row has NO reason_text now, and payment_run.started_at is NOT NULL.
   PaymentReason holds codes only. The texts live in payment-file.md and the portal's display.ts.
3. `assertRefused(login, sql, sqlState, guard)` in db-schema-tests now NAMES the violated constraint
   or column. A new refusal test must name its guard (knowledge base, "Data: schema, seed…").
4. Docker is shared (4 CPUs / 6 GB). Keep the upd-data stack down unless you are driving it. Check for a
   Coordinator hold before spawning a reviewer (memory: reviewer-docker-chains).

## John's standing words
- 2026-12-06 00:08: "3. yes" to NIS-43 (gated contract change), after NIS-37. NIS-37 is Done. On the card.
- 2026-12-06 ~11:00: "yes" to dropping quarantined_row.reason_text with the roster note (done, NIS-37).
- Still standing from earlier handoffs:
  - Row 117 of PAY-20261204 pays Jordan's 128.47.
  - A CIS 4xx/422 fails the run and leaves it RUNNING.
  - CodeQL #9/#6 dismissals stand; any new dismissal needs his word.

## In flight, in order
- Nothing In Progress for Data. No Data worktree, branch or open PR.
- Queue: NIS-43 (ready; contract, approved). NIS-29 (Logic App starts the job, Monday) waits on NIS-25 (Deploy).
  NIS-53 (watcher: stop retrying files that can never finish) is Later, low.

## Pending FROM John
- none.

## Decided or promised TO John
- The reason_text drop and roster note: done (NIS-37 notes).
- The journal time fix: carded on NIS-43.

## Running or left behind
- Background: none. upd-data stack is down. Its volume now holds V2 in all three schemas and run
  PAY-20261130 (my NIS-37 drive: 1 row posted to 0000-4410-77, not Jordan).
- Azure resources: none.
- Worktrees: none of Data's. `../wt/NIS-25` is Deploy's, `../wt/NIS-58` Services', `../wt/NIS-62` Platform's.

## Shipped this session
- NIS-40 | PR #34 | db-schema-tests on test-support's ServiceDatabase; SchemaDatabase deleted; first-failure rethrow.
- NIS-37 | PR #36 | V2 checks to the API enums; SR-10311 conforms (both seeds); amount_posted (18,2); reason_text dropped.

## Seams and who owes what
- Data → Deploy (NIS-25, NIS-34): the first Azure migration applies V1 and V2 together; Deploy was told. NIS-34
  also runs the processor once at deploy (Deploy's; Data answers only about the no-file path).
- Data ↔ Services: NIS-17 (#32) merged 90 s before NIS-37. Main's push CI at 82cc5aa (both together) is green.
  Services carded its V1-only PaymentRunsTest fixture as item 6 of NIS-58. test-support (ServiceDatabase) is
  Services' path: any change needs their agreement on the card (they gave it for NIS-40).
- Data ↔ Platform: compose's sftp and payment-watcher are Platform's. The NIS-59 data stack was verified up
  (7 healthy) on 2026-12-06 10:11.

## Evidence
- docs/evidence/NIS-37/: counsel/ (6 reports), guards-proven.txt and prove-guards.py (15 of 15), driven.md.

## Traps and what I got wrong
- I stamped four times without a fresh `date`. The session idled 8 h between two turns, so a plan said "01:53" at 10:09.
  Corrected on the cards. Memory read-clock-before-stamping is updated.
- `-pl <module>` without `-am` builds against a stale test-support jar in ~/.m2 (knowledge base).
- I merged a PR whose base was 90 s stale (another PR landed first); --match-head-commit does not catch that.
  Read main's push CI after merging.
- lanes.md: stage explicit paths, never a directory (NIS-40 used `git add -A services`; harmless, but against the rule).

## Check me on
- `gh pr view 34 --json state` and `gh pr view 36 --json state` → MERGED. `backlog task NIS-40 --plain | grep Status`, same for NIS-37 → Done.
- `gh run list --commit 82cc5aaedf9f1d00b4d302ba230d85bc290164bc --event push --json conclusion` → success.
- `backlog task NIS-43 --plain | tail -4` → the owed journal line. `git worktree list` → no Data worktree.

## Roster at hand-off (11:35 ET)
```
  Data      nisource-interview-10  LIVE (me)   ·  Deploy    nisource-interview-a4  LIVE
  Platform  nisource-interview-4b  LIVE        ·  Services  nisource-interview-60  LIVE
  (UI and Coordinator not listed as live at 11:35)
```
