# NIS-20 counsel: Risk steward (Plan v1 at 6f1d56f)

2026-12-05. Read-only. Uses the Investigator's facts (#4 and #10 above all).

## Read

The plan's core is right. The archive decision has one owner (the final exit code, after the second
drain). The archive is a copy of the exact bytes that were processed, followed by a delete that only
runs if the ETag still matches. Landing never overwrites. I walked these cases and found no double
post and no lost run: a crash between processing and archiving, between the archive copy and the
delete, or between the landing upload and the local delete. Each re-run is a DUPLICATE_RUN, which
re-archives, so the worst result is a second archive copy. Two instances working on one blob (Event
Grid delivers at least once) are covered by NIS-19's run-id rules and the CIS's idempotency on
payment_id. Re-rating the card to FLAGGED is correct for a second reason: `services/payment-processor/**`
is a flagged path in card-review.md §1 table. The card's "unflagged" was wrong from the start.

## Findings

**R1. Never-exempt class 3, to John: a partial upload can be processed, and the rest of the file is then lost.**
The mechanism, step by step: (1) atmoz/sftp's internal-sftp writes straight to the final name, with no
temp-then-rename. (2) A client pauses for more than PAYMENT_LANDING_SETTLE (3 s). The SFTP server here
is amd64 emulated on arm64 (Investigator side fact), and a GUI client can stall. (3) Landing uploads
the half-written file and unlinks it. The server keeps writing to the orphaned inode, so the client
reports success. (4) The partial file runs and FINISHES, then is archived. A truncated last row fails
its column checks and is quarantined, so no wrong amount is posted. But every row after the cut never
reaches a run. (5) Re-dropping the full file is a DUPLICATE_RUN under the contract, so it is archived
silently. The contract has no trailer or row count, so nothing downstream notices.
Fix (about 10 lines, in this card):
- `drop-file.sh` puts to a temp name such as `.PAY-YYYYMMDD.csv.part`, then runs an sftp `rename`.
  The rename is atomic on the volume.
- Landing picks up only names that match `PaymentRunService.FILE_NAME`. That is one existing rule,
  reused, not copied.
- Keep the settle check as a second guard for a hand-typed `sftp put`. The README says to use
  drop-file.sh.
- Test: a `.part` file is never landed. Prove the guard by deleting the name filter.
- Note for NIS-29: the Event Grid filter takes committed writes only (PutBlob, PutBlockList,
  FlushWithClose; Investigator #19).

**R2. Landing cannot delete what it uploaded (Investigator #10). Must be fixed for AC #1; not never-exempt.**
The watcher runs as uid 10001, and the inbox directory is owned by 1001:100 with mode 755. So the
local delete fails. The file then lands again after every archive. Each time it is a DUPLICATE_RUN
plus a fresh archive copy, every ~10 s, for as long as the stack runs. Nothing posts twice, but the
demo log and the archive fill up.
Fix: set the SFTP user's uid to 10001 in compose (`demo:…:10001::inbox`), so the watcher can delete
the files. The alternative is a shared gid plus g+w. Also, a failed local delete must log a warning
and must stop that file from being landed again. One compose run of drop-file.sh is enough to prove
it; it does not need a unit test.

**R3. Class 4, small and in this card: log a file name only after it passes the name pattern.**
NIS-19 deliberately keeps non-matching names out of the log ("it could hold anything":
PaymentRunService.process logs the length instead). The plan's logging rule ("blob name, run id,
codes") would log raw SFTP and blob names in landing, list and archive. The fix is to reuse the same
rule: the name if it matches FILE_NAME, else its length. With R1's filter, landing never sees
another kind of name anyway.

## Irreversible here, and where rigour goes

The one step that cannot be undone is the inbox delete. The archive is only a copy. The ETag guard
covers it in this card. In Azure, both an overwritten inbox blob (CHANGED_FILE: a RUNNING run's
bytes are gone) and a mistaken delete are undone by blob soft delete or versioning. That is one Bicep
property on the account. I suggest a note on NIS-25 (Azure storage and job), not work in this card.

## Ceremony check

The four deletion proofs are proportionate; keep them. Do not add a skip list, a lease or lock, or a
second "finished?" check: the exit code is enough. The Azurite well-known key is public and is not a
secret. Keeping it in compose env and .env.example is correct; do not take it through Key Vault.
The endpoint + managed-identity branch, unit-checked only, is acceptable here because NIS-29 proves it.

## Recommendation

Go, with R1 to R3 added to the plan, about +30 to 40 lines, still inside M. R1 goes to John as
never-exempt: I recommend fixing it in this card rather than carding it, because the fix is smaller
than a card. Slope: CLEAN. The new classes read the one decider, and R1 reuses the one name rule.

**What would change my mind:** on R1, a measurement showing that atmoz/sftp writes to a temp name and
renames, or that a stalled put cannot leave a settled partial file. On R2, the Investigator's reading
of the permissions turning out wrong when compose runs with the real volume.
