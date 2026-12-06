# Data lane handoff: nisource-interview-3a (session 5c12fd87) → next agent (2026-12-05, Sat 21:25 ET)

main at `26b71da` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-data-d4.md`.
Context at hand-off: 49% (`claude-context`; about 490k if this is the 1M window). Why: card end, far past the ceiling.
Next card: NIS-20 (local payment-file ingress: SFTP → Azurite blob, watcher, archive, plus the blob file
source for the Azure job). John's word: "1. yes" to "Wrap up now? The fresh agent takes NIS-20 …".

## Read first
1. NIS-20's card: the 2026-12-05 note from NIS-19's counsel ADDS a blob file source that both the local
   watcher and the Azure job use. Archive on exit 0 only, never on exit 1.
2. `services/payment-processor/README.md`: the seam NIS-20 builds on. PAYMENT_FILE, the FileSource shape
   (name, receivedAt, bytes), exit codes 0/1, and the compose profile `job`.
3. NIS-19's card: the plan, amendments 1-2, the counsel synthesis and the closing note. It records why the
   processor is deterministic on resume; don't break those rules in the watcher.
4. Docker here is 4 GB / 2 CPUs and shared by every lane. Testcontainers proofs can hit setup errors when
   other stacks run; re-run the affected plants on their own (docs/evidence/NIS-19/prove-guards.py, ONLY=).

## John's standing words
- 2026-12-05, NIS-7: "1. yes": row 117 of PAY-20261204 pays Jordan's 128.47 (the live drop zeroes the balance).
- 2026-12-05, NIS-19: "agreed": a 4xx/422 from the CIS fails the run and leaves it RUNNING, never quarantines the chunk.
- 2026-12-05, NIS-19: "1. yes (you take it)": CodeQL #9 (SHA-1 in UUID v5) dismissed as a false positive; #6 is the same case.

## In flight, in order
- None In Progress for Data. Queue (`tools/board/ready.sh Data`):
  - NIS-20: next (see above). Plan, then counsel: no (S/unflagged per the card). Re-check that after the scope addition: it now serves the Azure job too.
  - NIS-37 (DB: tighten checks to the API enums): low. **A ratified-contract change: John's word before build.** Its notes now also hold the reason_text column and the amount_posted numeric(14,2) overflow.
  - NIS-40 (switch db-schema-tests to test-support ServiceDatabase): low, S, ready (NIS-16 merged). See its note about remembering the first bootstrap failure.
  - NIS-43 (payment file contract wording): **gated (ratified contract), John's word first.** Four items from NIS-21's review.

## Pending FROM John
- A word on NIS-37 and NIS-43 before either is built (both gated contract changes). Nothing else.

## Decided or promised TO John
- All carded: NIS-37, NIS-40, NIS-43 (created this session); the NIS-19 decisions are on its card.

## Running or left behind
- Background: none. The Data lane stack is down (`docker ps --filter name=upd-data` is empty).
- Azure resources: none.
- Worktrees: none of Data's. (`../wt/NIS-14` is Services'.)

## Shipped this session
- NIS-7 (payment file contract): PR #12, merged as 1ddd49f. Contract RATIFIED; generator plus 3 samples; SampleFilesTest.
- NIS-19 (Payment Processor): PR #17, merged as f2572bc. Job, 51 tests, 13 guards, driven twice on the real stack.
- Cards created: NIS-40, NIS-43.

## Seams and who owes what
- Data → Services: NIS-14 will move payment-processor's OutboxRelay into a shared `services/outbox` module and
  delete Data's copy. **Data gave the go-ahead** (on NIS-14's card), on two conditions: the full payment-processor suite stays green, and drain() never throws. Watch for its PR.
- Data ↔ Platform: they own topic init (payments with 3 partitions, auto-created with 1 today), the root README and port drift
  for the processor (now a job), and Azure auth (Event Hubs, CIS token: NIS-26) and migration (NIS-25/34).
- Data ↔ UI: NIS-13 (ops console) builds on payment-file.md's texts; UI restated them on NIS-7.

## Evidence
- docs/evidence/NIS-7/ (counsel, prove-guards.sh, guards-proven.txt) and docs/evidence/NIS-19/ (counsel, prove-guards.py, guards-proven.txt).

## Traps and what I got wrong
- **Keep main merged.** Main moves fast. Any PR touching docs/journal.md conflicts between green CI and the merge, so merge main, then run a review round on the merge (≤ round 3 needs no word).
- A guard plant restored with `shutil.move` keeps the old mtime, so the next incremental build keeps the PLANTED class. `os.utime` after restoring, and `mvn clean` before a suite you report.
- Run each plant's named test method alone; whole classes mix in sibling errors.
- `RestClient.builder()`'s default JSON writes LocalDate as an array. Use CisPaymentsClient.json().
- zsh doesn't word-split `$DC`; use bash -c. The root checkout has no .env: for compose there, pass `--env-file .env.example`.
- `lane-stack.sh down data` from the root failed. I used `docker compose -p upd-data … down` with the stack env.
- Dismissing a CodeQL alert needs John's explicit word (the classifier blocks it otherwise).

## Check me on
- `gh pr view 17 --json state,mergeCommit` → MERGED f2572bc. `gh pr view 12 --json state` → MERGED.
- `backlog task NIS-19 --plain | head -8` → Done. `backlog task NIS-7 --plain | head -8` → Done.
- `git worktree list` → no Data worktree. `docker ps --filter name=upd-data` → empty.
- `backlog task NIS-20 --plain | tail -5` → the blob-source scope note.

## Roster at hand-off (21:25 ET)
```
utility-portal-azure-demo lane roster (/Users/john/.claude-data/utility-portal-azure-demo/lanes.json)
  Coordinator  nisource-interview-9b e7ebf0af-cd7d-4e18-8ef5-61695def8c50  since 2026-12-05T03:03:02-05:00  [LIVE pid 25976]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Data         nisource-interview-3a 5c12fd87-5636-4b58-9074-059dfa993956  since 2026-12-05T13:36:05-05:00  [LIVE pid 82588]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Platform     nisource-interview-6a 97b08187-062e-45bf-8630-4972e4354671  since 2026-12-05T16:16:29-05:00  [LIVE pid 45549]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Services     nisource-interview-4c 7052220f-086f-420c-870c-59e648aede48  since 2026-12-05T19:32:10-05:00  [LIVE pid 31449]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  UI           nisource-interview-e2 f1c1ba8d-0d31-48dc-a071-08f31a5b131c  since 2026-12-05T20:41:28-05:00  [LIVE pid 5398]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
```
