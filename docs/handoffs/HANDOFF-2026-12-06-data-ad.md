# Data lane handoff: nisource-interview-ad (session 723ba2ac) → next agent (2026-12-06, Sun 01:05 ET)

main at `c337b97` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-data-3a.md`.
Context at hand-off: 36% (`claude-context`, about 360k on the 1M window); why: card end, past the 350k ceiling.
Next card: NIS-40 (switch db-schema-tests to test-support's ServiceDatabase) — the lane's order per John below;
`tools/board/ready.sh Data` lists NIS-37 first by ordinal, but John's word sets NIS-37 *after* NIS-40.

## Read first
1. John approved both gated contract cards, in order: "2. yes" to NIS-37 (tighten V2 DB checks) "after NIS-52 and
   NIS-40", and "3. yes" to NIS-43 (payment-file contract wording) "after NIS-37". Quoted on each card (2026-12-06 00:08).
   NIS-52 is Done, so: **NIS-40 → NIS-37 → NIS-43**. Both 37 and 43 are contract cards: counsel per counsel.md.
2. The payment pipeline is now local end to end: `tools/dev/drop-file.sh [--stack <s>] <file>`, rclone SFTP onto
   Azurite, `payment-watcher` (profile `all` only: posting needs keycloak + mock-cis). Module README:
   `services/payment-processor/README.md` "The inbox, the watcher and the archive".
3. Docker is shared (now 4 CPUs / 6 GB after John's restart). The Coordinator (nisource-interview-9b) asks lanes to
   keep stacks DOWN unless driving, and to say "clear" before a Docker restart. To drive the pipeline on Data's ports:
   `tools/dev/lane-stack.sh env data > F; sed -i '' 's/^COMPOSE_PROFILES=.*/COMPOSE_PROFILES=all/' F;`
   `docker compose -p upd-data -f docker-compose.yml --env-file .env.example --env-file F up -d --build --wait postgres kafka keycloak mock-cis azurite sftp payment-watcher`.
4. Five lanes now (NIS-51 split Deploy off Platform): `infra/`, Bicep and NIS-25 are Deploy's. NIS-29 (Logic App)
   stays Data's.

## John's standing words
- 2026-12-05: "1. yes 2. yes" — NIS-20 plan v2 (rclone re-frame; partial-upload guard in the card). Done.
- 2026-12-06 00:08: "2. yes" NIS-37, "3. yes" NIS-43 (gated contract changes; order above). On the cards.
- Earlier, still standing (from the 3a handoff): row 117 of PAY-20261204 pays Jordan's 128.47; a CIS 4xx/422 fails
  the run and leaves it RUNNING (never quarantines); CodeQL #9/#6 dismissed as SHA-1-in-UUIDv5 false positives
  (any new dismissal needs his explicit word).

## In flight, in order
- None In Progress for Data. No Data worktree, branch or open PR.
- Queue: NIS-40 (S, ready) → NIS-37 (contract, approved) → NIS-43 (contract, approved).
- NIS-29 (Logic App starts the job; Monday): waits on NIS-25 (Deploy, In Progress). Its notes hold NIS-20's
  hand-over (PAYMENT_SOURCE=blob, Event Grid filter to `payments-inbox/blobs/PAY-*.csv`, AZURE_CLIENT_ID) and
  two GAPs to check in Azure: what the SDK's own com.azure.* loggers print; managed identity end to end.
- NIS-53 (watcher: stop retrying files that can never finish; show them to ops): Later, low.

## Pending FROM John
- none.

## Decided or promised TO John
- All carded: NIS-52, NIS-61 (Done), NIS-53 (Later), NIS-29 notes, NIS-60 note (Services: keep Netty out).

## Running or left behind
- Background: none. upd-data stack is down (volumes kept: its DB holds runs from NIS-19/20/52 drives).
- Azure resources: none.
- Worktrees: none of Data's (`../wt/NIS-17` Services, `../wt/NIS-25` Deploy, `../wt/NIS-38` UI).

## Shipped this session
- NIS-20 | PR #25 | SFTP drop → blob inbox → watcher → archive on exit 0; the Azure job's blob read; drop-file.sh.
- NIS-52 | PR #29 | Azure SDK on the JDK HTTP client (no Netty 4.1/4.2 mix); blob error codes in logs.
- NIS-61 | PR #30 | identity/transport fetch failures become IOException (full pass, exit 1); describe walks causes.

## Seams and who owes what
- Data → Deploy (NIS-25): storage items (a)–(f) are on NIS-25 (HNS, both containers in Bicep, Blob Data Contributor
  scoped to them, AZURE_CLIENT_ID, soft delete, job env). Data acts last on NIS-29.
- Data ↔ Services: NIS-14 (shared outbox) is Done (#26, 8e25de2), merged before NIS-52/61; PaymentPass still uses
  OutboxRelay. NIS-60 (Kafka MI, Services) must keep Netty out of app.jar (note on NIS-60).
- Data ↔ Platform: compose `sftp` (rclone) and `payment-watcher` are Platform's file, edited with its agreement
  (on NIS-20). Platform's NIS-48 touched the processor's compose service after NIS-20.

## Evidence
- docs/evidence/NIS-20/ (counsel ×8 incl. rclone-spike.md, prove-guards.py, guards-proven.txt, driven.md),
  docs/evidence/NIS-52/driven.md, docs/evidence/NIS-61/proof.md.

## Traps and what I got wrong
- `backlog task edit --dep X` REPLACES the dependency list (it wiped NIS-29's NIS-25/NIS-19; restored). Pass all.
- I guessed three note times; corrected from commit times. Read `date` every stamp.
- An unquoted heredoc in an `--append-notes` ran a backticked word as a command (fixed). Quote every heredoc.
- New cards from `backlog task create` land in **Later**: set `-s Data --ordinal` explicitly.
- expect: a one-line `expect { … }` is ONE literal pattern (KB). drop-file.sh uses multi-line blocks.
- Host→container port forwarding was 5–7 s per round trip under load; time inside the network first (KB).

## Check me on
- `git merge-base --is-ancestor c337b97 origin/main`; `gh pr view 25 --json state` / 29 / 30 → MERGED.
- `backlog task NIS-20 --plain | grep Status` (and 52, 61) → Done; `backlog task NIS-29 --plain | grep Dependencies` → NIS-25, NIS-19, NIS-52.
- `backlog task NIS-37 --plain | tail -3` and NIS-43 → John's go-ahead quoted.
- `git worktree list` → no Data worktree; `docker ps --filter name=upd-data -q` → empty.

## Roster at hand-off (01:05 ET)
```
  Coordinator  nisource-interview-9b  LIVE   ·  Data      nisource-interview-ad  LIVE (me)
  Deploy       nisource-interview-a4  LIVE   ·  Platform  nisource-interview-03  LIVE
  Services     nisource-interview-60  LIVE   ·  UI        nisource-interview-59  LIVE
```
