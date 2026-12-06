# NIS-19 (Payment Processor) counsel: Architect

Plan and Plan amendment 1 read at fde10c6. The Investigator's corrections are taken as fact (notably
#6, #9, #17, #18, #19, #20 and "what the plan leaves out").

## My read

The shape is right. The processor is one module in Data's path. The CIS ledger is the one holder of
what posted, and the plan rightly rejected option (b), a local `posted_row` table. Event ids, topics
and the envelope come from contracts-java. The file source is an interface, and the token goes through
a single helper, service-security's ServiceTokens, so the switch to Azure happens in one place. Three
places do not hold up. Each one either builds across a seam that is not ratified or will break in Azure.

**Frame challenge.** I tried three other shapes:
- a long-running consumer of BlobCreated instead of a job (ADR-003 decides the job);
- a local posted-row table (it would be a second holder of the posting truth);
- Kafka transactions instead of an outbox (events.md mandates the outbox whatever the tier).

The frame holds on all three. It is wrong in one place: the plan treats a 422 as a row outcome. A 422
is a contract breach. Stage 1 exists to make a 422 impossible.

## Changes, ranked (at most three)

1. **Delete the per-row 422 recovery. A 422 fails the run and leaves it resumable.** On a 422: exit 1,
   the run stays RUNNING, and the log gets the problem type and pointer only (no row data). Nothing is
   resent.
   - The `/payments/<i>/…` pointer format exists only in the mock's `ProblemAdvice`. cis-internal says
     only "422 for the whole batch, nothing is posted". Parsing the pointers builds across a seam that
     is not ratified.
   - The detail "Refused by billing: …" breaks payment-file.md's `detail` table (null for every other
     code) and QuarantinedRow's "ids and dates only" rule.
   - Worse is the plan's no-row branch (`/runId`, `/fileName`, an over-size batch, or an unreadable
     body). It quarantines up to 500 valid payments as BAD_ROW and then FINISHES the file. A finished
     file can never be re-dropped (file_name is unique). So a caller bug in our own code turns into
     500 customers' payments that are never posted.
   - Every known 422 trigger is already caught in stage 1 (pattern, amount digits, 1900 bound, in-file
     repeats, chunk ≤ 500), or by change 2 (the file name).
   - Class 3 still holds. No finished run lacks an outcome. The unsent rows are not lost: they are
     unposted, and the existing "Way out" (re-run the same file) finishes them after the bug is fixed.
     Ending the run REJECTED instead (the NIS-4 round-2 alternative) would be worse: posted payments
     and events under a REJECTED run.
   - Saves about 60 to 80 code lines, one test and one deletion proof. Keep one test: a 422 gives
     exit 1, the run stays RUNNING and nothing is quarantined.
   - If per-row recovery is wanted later, the pointer rule goes into cis-internal first (gated, like
     NIS-43).

2. **Make the producer schema a guard before money moves, not a failure at relay time.**
   - **File name.** The payment.posted.v1 schema requires `data.fileName` to match `^PAY-[0-9]{8}\.csv$`,
     which is also payment-file.md's naming rule. The mock CIS accepts any name. As planned, a file
     named `pay-1.csv` would post to the CIS, and then its outbox rows would break the event contract.
     Use that pattern as the one file-name check, before a run row is created (exit 1, log the length
     only). It replaces the amendment's "255 printable characters" rule, which it covers, so a rule is
     deleted, not added.
   - **traceparent.** The envelope requires it, and NOT DOING "traces" does not exempt it. Derive it
     from the run, with no tracing infrastructure: trace-id = the run uuid's 32 hex digits, span-id =
     the first 16 hex digits of the event id, flags `01`. It is deterministic, so a re-published event
     is byte-identical, and every event of one run shares one support reference (architecture §6).
     About 5 lines.
   - **Test.** Validate one relayed record against `contracts/events` (envelope + payment.posted.v1)
     in the relay test, not only "is CloudEvent JSON".

3. **Make the job contract survive Azure (ADR-006, ADR-003).**
   - **No `PAYMENT_FILE`.** The plan's "health only" mode never exits. As a Container Apps job it
     would hang until the replica timeout. Make no-file mean: migrate, drain the outbox, exit 0. The
     watcher becomes NIS-20's explicit switch.
   - This also answers a question no card covers: who runs the `payment_ops` Flyway migration and seed
     in Azure before the first drop? The Mock CIS ops reads (NIS-17) and the ops screen (NIS-13) need
     `payment_run` to exist. Answer: Platform's deploy runs the job once with no file (a note to NIS-25
     and NIS-34). It also needs `SEED=true` for the life of the database (NIS-25's 14:51 note), so name
     the seed switch and the DB env names in the plan.
   - **File source.** Make the interface `name`, `receivedAt` and `InputStream`. `receivedAt` is the
     blob's creation time, or the file's modified time locally, so `received_at` (NOT NULL) has a
     source. The plan does not give one today.
   - **Azure gaps, both in Data's own lane.** No card owns the blob reader in Azure or the archive
     step in Azure. Put both into NIS-20's scope: Azurite locally, the blob endpoint plus managed
     identity in Azure, no connection string in app settings. NIS-29 then only starts the job with the
     path.

## Corrections to wording (no new scope)

- **Run statuses.** There is no FINISHED status. "Finished" means not RUNNING (POSTED, NEEDS_REVIEW,
  REJECTED). A re-drop of a REJECTED file is also a duplicate run.
- **Env names.** The plan body still says `CIS_TOKEN_URL`. The amendment's `CIS_TOKEN_URI` (matching
  NIS-15) is right; fix the body.
- **"Key Vault in Azure" for the client secret.** Architecture §5 says a managed identity with an
  app-role assignment, and NIS-26 has not decided yet. Write "the token source is NIS-26's choice".
  The client depends only on the token supplier.
- **Real run.** It is not possible "on the Data lane stack": mock-cis and keycloak are not in the
  `data` profile. Use the `all` profile.
- **Topics.** Never create topics from code (topics.json is their home; NIS-25 creates them). Tests
  create `payments` from `Topics`.
- **Advisory lock.** Map the uuid to a bigint (or two int4 keys) and hold a session lock on one
  dedicated connection for the whole run. In Azure, connect on 5432 directly, never through Flexible
  Server's built-in PgBouncer in transaction mode, which silently drops session locks. Say this in the
  README seam section.

## Duplicated knowledge (graded by what-already-knows-this §3)

- **Reason codes and texts: MINOR.** Three holders: payment-file.md, the portal's map and the planned
  enum. No COUPLED or RECURRING signal has been measured. contracts-java already sets the precedent
  with `Enums.RejectReasonCode`: code and text, tested against the OpenAPI enum. The better home is a
  `QuarantineReasonCode` beside it, tested against account-api's `QuarantinedRow.reasonCode` enum and
  payment-file.md's table. That path is Services', so it needs their one-line agreement on this card.
  If they do not answer quickly, the plan's enum in the processor plus its table test is acceptable.
  Either way, fix it in this card.
- **Outbox relay: MINOR, rising.** NIS-14 (Account Service, outbox relay) and the Mock CIS results
  publisher (NIS-17) will each need the same relay. Keep this card's relay free of payment knowledge:
  topic, key and payload come from the row. Tell Services on NIS-14, so the second copy lifts this one
  into a shared module instead of writing it again. No scope change here.

## Smallest right version, slope, recommendation

- **Size.** About 500 code lines (the plan's 550, minus the 422 handling, plus about 20 for
  traceparent, the file-name rule and the no-file mode). Still L, well under the re-plan trigger.
- **Slope: healthy.** One module, with every shared fact read from contracts-java. The only surface
  the plan adds that it did not need is the 422 pointer parsing, and change 1 removes it.
- **Recommendation.** Proceed with changes 1 to 3 and the wording fixes. Route the NIS-20 scope line,
  the NIS-25/NIS-34 migrate-once note and the NIS-14 relay note.

## What would change my mind

- On change 1: Services ratifies pointer-based per-row 422s in cis-internal, or someone shows a 422
  trigger that stage 1 cannot prevent.
- On change 3's no-file mode: Platform decides the processor runs in Azure as a long-running app
  rather than a job (an ADR-003 change).
