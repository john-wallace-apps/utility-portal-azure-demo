# NIS-19 (Payment Processor) counsel: Risk steward

Plan at fde10c6 (the plan plus Plan amendment 1), with the Investigator's corrections taken as fact. Also read: V1 `payment_ops`
schema and `postPaymentsBatch` on origin/main.

## Read

The core design is right for class 3 (a payment posted twice, or a row lost without an outcome). The ledger's
primary key on `paymentId`, the "DUPLICATE from this run counts as POSTED" rule, deterministic event ids with
`ON CONFLICT DO NOTHING`, and a full re-tally at finish make a crash, a 5xx with some rows committed, a lost
response and a rerun all converge on one outcome per row. Amendment 1 closed the midnight hole. One never-exempt
gap is still open (1). The rest is the 422 path, which carries more mechanism than risk, and the stub tests,
which must look like the real CIS where the guards live.

## Findings (ranked; at most three changes)

**1. Never-exempt (class 3), goes to John: a resume trusts that the file has not changed.** Step by step: a run
leaves RUNNING (the CIS is down for all 3 tries; the mock commits each row on its own, so part of a chunk is in the
ledger with no local outcome). Ops then re-drops a corrected file under the same name. In Azure, overwriting the
blob fires the Logic App again. The job finds the RUNNING row and resumes against the new content. (a) A
row posted from the old file that is missing from the new one never gets an outcome or an event: a row lost without
an outcome, and `rows_total` describes the wrong file. (b) A row whose amount changed comes back DUPLICATE from this run
(the CIS returns no amount), so it is counted POSTED, and the event and `amount_posted` carry the new amount while the
ledger holds the old one. **Fix here, no schema change:** make `run_id` = UUID v5(file name + SHA-256 of
the bytes), computed in one pass before processing. If a RUNNING row exists with the same name and a different
run_id, refuse: exit 1, a WARN naming both run ids, nothing sent. About 15 code lines and 1 test, proven by deletion. The
alternative is a hash column (a change to the ratified database contract, gated, NIS-37), or a card at high for
ingress to refuse overwrites (NIS-20/NIS-29). Both cost more and leave the hole open until they land.

**2. Shrink the 422 path to the contract, and fail closed on every other error.** The contract says a 422 rejects
the whole batch and posts nothing. Stage 1 plus the file-name guard now catch every 422 cause NIS-16 lists, so
the per-row path is code that should never run: pointer parsing, a resend loop that must end, and a detail text that
breaks payment-file.md (detail null) and account-api (ids and dates only) (Investigator #6). The class-3 property
is only that every row gets an outcome, which is simpler to get: **on a 422, quarantine the whole chunk as BAD_ROW,
detail null, and log the pointer at WARN.** That removes about 40 code lines. Two lines the plan lacks: (a) **401, 403, any
other 4xx, and a 200 whose results are not exactly one per sent `paymentId`** fail the run (exit 1, still RUNNING, nothing
quarantined). A misconfigured secret must never quarantine a file's worth of good payments, and results must be
mapped by `paymentId`, never by position. (b) Confirm that NIS-15's `ServiceTokens` refreshes before the token expires.
Otherwise a run longer than the token's life gets a 401, exits, resumes and gets a 401 again: a stuck loop, not a
class-3 event.

**3. Make the stub CIS faithful where the guards live. Otherwise the deletion proofs prove nothing.** (Test lines only,
about 80.)
- The stub keeps a ledger keyed by `paymentId`. AC #3 asserts against it: each id was written once, and each posted id has
  exactly one outbox row with `EventIds.paymentPosted`. Processor counts alone are not enough: deleting the
  same-run rule still makes the counts add up.
- Script the hard cases, not a plain 5xx: a 5xx **after committing a prefix of the chunk**, and a timeout **after
  committing the whole chunk** (the lost response).
- The stub returns `original.runId` in **lowercase** while the processor sends its own form. Otherwise the
  UUID-compare guard (NIS-16 note) is never exercised.
- A resume-dedupe case: the first occurrence goes to the CIS and comes back ACCOUNT_NOT_FOUND (final in
  `quarantined_row`), then a crash, then a later repeat with a valid account. On resume, the first occurrence is
  not resent, so unless "sent" is rebuilt from `quarantined_row` (rows that pass stage 1), the repeat goes out and
  POSTS. Without the crash it would be quarantined. Nothing posts twice, but the outcome depends on the crash, which is
  the same class of bug as the midnight one.
- `started_at` is set once at insert and never rewritten on resume. The midnight test covers it if the resume path
  runs through the real insert.
- One captured-log test over the sample run asserts that neither the client-secret value nor any raw row line
  appears (classes 1 and 4, both in one test).

## Ceremony to cut

- **The advisory lock is not a class-3 guard.** With it deleted, two concurrent instances still post once: the ledger
  key, the same-run rule, `ON CONFLICT`, and finishing with `WHERE status = 'RUNNING'`. Prove that, not the lock:
  run the concurrency test with the lock removed. Keeping the lock costs a connection held for the whole run (a session lock
  through Hikari), a uuid-to-bigint key, a re-read of the status after acquiring it (or a just-finished run is
  processed again), and an exit-3 meaning. I lean to dropping it. If it is kept, it is a load shield, not a deletion-proof item.
- A duplicate run means `status <> 'RUNNING'` (REJECTED and NEEDS_REVIEW included, Investigator #9), not "FINISHED".
- What cannot be undone here is small: the demo ledger is reset before the live drop (NIS-30), and re-published events
  are harmless. Rigour belongs on exactly-once posting and one outcome per row. Partitions, metrics and a perf test can wait.

## Slope

The plan adds about 550 code lines on one concern (posting a file). Change 2 removes more than changes 1 and 3 add
to the code. The one copied rule (the reason texts) is tied to the contract by a test and already routed to NIS-37. Healthy.

## Recommendation

Take 1 into this card (with John's word, as §1 requires), plus 2 and 3. Treat the lock as optional. Net: about
-25 code lines and +100 test lines, still band L.

## What would change my mind

- On 1: if ingress makes a same-name overwrite impossible (blob immutability, or the Logic App refusing an existing name),
  and a card already guarantees that, the hash check could be a card at high instead.
- On 2: if Services says the mock CIS can 422 for a row-level cause that stage 1 cannot see, the per-row path earns its keep.
- On the lock: if a step in finishing is not idempotent under two writers, keep it.
