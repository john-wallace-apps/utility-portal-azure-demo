# NIS-19 (Payment Processor) counsel: Operator

Mode: plan. Inputs: card at fde10c6 (plan + Plan amendment 1), the Investigator's report (its corrections taken as fact).

## My read

The run design restarts cleanly. Killing it anywhere costs nothing: a SIGTERM, a replicaTimeout kill or a lost
connection mid-chunk leaves the CIS rows posted and the local tx uncommitted, and the resume turns those into
same-run DUPLICATE, counted as POSTED. The session advisory lock is freed when its connection dies. That part is good.

The gaps are about the job's place in Azure, and none of them is costly to close now.
This card creates no Azure resource. **Cost from this card: about nil.** A Consumption job billed per execution
second, a 10 to 20 s JVM start plus 4 chunks, falls well inside the free monthly grant. Event Hubs, Postgres and
Blob SFTP bill while idle, but they belong to NIS-25 and NIS-29.

1. **Exit codes as a Container Apps job sees them (guess, from my memory of Microsoft Learn, the same as the Investigator's).**
   A non-zero exit marks the execution Failed and is retried up to `replicaRetryLimit`.
   - Exit 1 (CIS down, run RUNNING): a retry is a resume, which helps. But 3 in-process tries plus a few
     immediate replica retries cover seconds to minutes, not an outage. After that the run sits RUNNING and nothing
     restarts it, because the Logic App fired once.
   - Exit 3 (duplicate or locked): every re-drop shows as a **Failed** execution and burns the retries.
     A Failed run you are meant to ignore teaches ops to ignore Failed runs. That is the absent-signal trap in reverse.
2. **The outbox drain at job end has no stated outcome.** Kafka or Event Hubs is down, or the topic is missing,
   while the rows are posted. What exit code is that? In Azure no standing relay exists (NIS-20's watcher is local
   only), so the events wait for the **next file drop**, which could be the next day. The notification consumer
   then misses the live demo. A synchronous send to a missing topic blocks for `max.block.ms`, 60 s by default,
   per record. Locally auto-create is ON with 1 partition today, and NIS-25 is turning it off.
3. **In Azure, the job is handed a blob path and nothing reads it.** This confirms the Investigator: no card owns a
   blob file source or the archive step in Azure. NIS-20 is local, and NIS-29 only starts the job.
   This card builds the seam, which is right, but the gap needs a named owner today or Monday's drop fails.
4. **A silent hang.** Without `PAYMENT_FILE` the same image starts as a health-only web app. If the job is started
   without the variable (a Logic App mapping slip), it runs until replicaTimeout, billed, and logs nothing that
   reads as wrong.
5. **"How will we know it answered?"** The plan logs ids and counts but names no single line that proves a run.
6. **A real run on the Data lane stack is not possible** (Investigator #19). mock-cis and keycloak are not in the
   `data` profile. The `all` profile adds Keycloak, the Mock CIS and the processor to Docker Desktop's memory,
   on top of the other lanes' stacks.

## The smallest version that is right (about +40 code, +2 tests)

- **Exit codes:** 0 finished; **0 for a duplicate run as well**, with the WARN line naming the existing run
  (it is a correct outcome, not a failure); 3 locked (a retry is wanted); 1 failure. Put in the module README the
  re-run command for a run left RUNNING (`az containerapp job start` with the same `PAYMENT_FILE`).
  The ops screen already shows RUNNING runs (Investigator #11), so a stuck run is visible, not silent.
- **Order:** drain the outbox first, then the duplicate check, then the run, then drain again. If the last drain
  leaves rows unpublished, exit **1** (the run stays POSTED). A replica retry then drains first and exits 0 as a
  duplicate. Set the producer's `max.block.ms` and `delivery.timeout.ms` from config, with short defaults (about 10 s).
- **Fail fast:** if `PAYMENT_FILE` is set but unreadable, exit 1. Job mode stays explicit and the watcher stays
  NIS-20's, so one image, two modes, holds.
- **One summary line at INFO per run:** `run=<id> file=<name> status=<S> total=<n> posted=<n> quarantined=<n>
  eventsPublished=<n> eventsPending=<n> exit=<c>`. That is the Log Analytics query for the Azure evidence, next to
  the revision name and the consumer-group lag.
- **Route** the Azure blob source and archive to an owner now: a note on NIS-29, or a new card (a gated board
  decision for John). Write in the README which `replicaRetryLimit` and `replicaTimeout` the job assumes, for NIS-25.
- **Hikari:** the advisory lock pins one connection for the run, so the pool needs at least 2. Postgres Burstable
  has a small connection budget shared with the Mock CIS, which is fine at this size.
- Run the real check on the `all` profile, or borrow Platform's, and say so on the card.

## Slope

Flat. Each item replaces an unstated behaviour with a stated one and adds no mechanism. No standing relay in Azure is
the right deferral for a four-day demo, provided the drain failure exits non-zero so the platform's own retry does
the job.

## Recommendation, ranked

1. Duplicate run exits 0. A drain failure exits 1. Drain before the duplicate check. Short producer timeouts.
2. The one INFO summary line per run, plus a README with the exit codes, the re-run command and the job settings assumed.
3. Name an owner for the Azure blob source and archive today (NIS-29 or a new card).

## What would change my mind

- Learn shows that Container Apps does not retry on a non-zero exit, or NIS-25 sets `replicaRetryLimit: 0`.
  Then exit 1 on a drain failure buys nothing, and a small scheduled drain job, or the next drop, is the way out.
  Exit 0 for a duplicate stands either way.
- John wants re-drops to alarm. Then keep exit 3, but NIS-25 must alert on it as a distinct exit code, which costs
  more than a log query.
