# NIS-37 counsel: Operator (plan v1, 99ef969)

Written 2026-12-06 against main 1fd033e and the Investigator's report.

## Read

**Cost: none.** The card creates no Azure resource and needs no `azd up`. infra/ holds only Service Bus
Bicep. NIS-34 (Azure Postgres roles and schemas) is not Done, so no Azure database holds V1 today
(Investigator #17: I did not query Azure, by the read-only rule). V2 will ship in the first Azure
migration, not as an upgrade. Item 13 (the upgrade-path test) is still worth having, because local
volumes are real V1 databases.

**How it rolls out.** Each service runs its own Flyway when it boots (application.yml; ServiceDatabase
javadoc). So the rollout is "boot the new image", and a failed V2 means the container never comes up.
That is loud locally (compose `--wait`). In Azure it shows as a revision that never gets ready, or a
failed job execution. Postgres needs no table rewrite for the numeric(14,2) to (18,2) widening, and the
tables are tiny, so lock time is nil.

**The one change an older image cannot live with: item 4, dropping `quarantined_row.reason_text`.**
Every other check matches what today's code already writes (Investigator #2, #3, #9, #10, #12), so an
old image keeps working against V2. An old processor image does not: it still inserts
`reason_text` (PaymentRunService:230-233). On a migrated database that insert throws
BadSqlGrammar, which `post` does not catch (it catches only CisRefused, :105). The run is left
RUNNING, the job exits non-zero, and the file is not archived. It recovers: re-running the same file
with the new image finishes the run, because posting is idempotent. Where an old image can meet V2:
- **Lane stacks are per lane, not per worktree** (lane-stack.sh:40, project `upd-<stack>`, its own
  volume). If Data or Platform boots this branch on its stack and later boots a worktree cut before the
  merge, the old `payment-watcher` (profiles `all` and `data`, polling every 2s) fails every
  quarantined row on that volume. The log fills with the same error, and nobody is told.
- **Azure, later:** a job execution already running on the old image while a new execution migrates
  V2. It self-heals on the next execution.

The rest of the rollout is safe. The R__ seed changes checksum, so every SEED=true database re-runs
it, after V2's md5 rewrite (Investigator, Flyway order). An older image ignores V2 in the history table
(Flyway's default `*:future` ignore). No grants change.

**Shared resources.** Docker Desktop has 6 GB, and Shoebox's Colima CI shares the Mac. Run the four
suites (account-service, mock-cis, payment-processor, db-schema-tests) one at a time, not in parallel.
Item 13 should reuse the test class's Postgres container, not start another.

## Smallest right version

The plan as written, plus about 3 lines of process and no new mechanism:
1. **Roster note at merge** (Data tells the live lane holders): "NIS-37 adds V2 migrations. After you
   pull, rebuild your stack (`up --build`). Never run a pre-NIS-37 branch's payment-watcher on a
   volume that has run V2. If you did, `lane-stack.sh down <stack> --wipe`." One line in the PR Notes too.
2. **Evidence beyond green suites**, recorded in the PR:
   - Boot an EXISTING V1 volume (the Data lane stack, not a wiped one) on the branch image. Read
     `flyway_schema_history` in all three schemas: V2 `success = t`, and R__ re-applied in account.
   - Call `GET /api/service-requests/SR-10311` with a real customer token. The correlationId is 32 hex
     and details carry meterAccess. This proves the running stack, not only SeedTest.
   - Drop a sample file that quarantines at least one row. The run reaches a terminal status, and its
     quarantined rows have reason_code and detail. This proves the processor no longer writes the
     dropped column.
3. **Item 4, drop or nullable?** From this seat, both work. DROP NOT NULL has no mixed-version window
   at all. DROP has one, which recovers on re-run, and it removes the copy (Architect's ground). I accept
   DROP on condition of note 1. With no note, I would choose nullable.

Size: plan's M unchanged; +0 code, ~15 minutes of evidence.

## Slope

Flat. It adds no mechanism, no resource and no schedule. The CHECKs are guards the database contract
asks for.

## Recommendation

Build plan v1 with notes 1 and 2. Keep DROP for item 4 only if note 1 is sent.

**Gap, not for this card:** a failed migration or a stuck RUNNING run alerts no one, locally or in
Azure (no alert on job failure is planned here). If we do nothing: a stuck run is found only by looking
at the ops screen.

## What would change my mind

- Evidence that an Azure Postgres already holds V1 with live job executions (NIS-34 landing first). Then
  I would want V2 applied with the job paused, or nullable now and the drop in a later V3.
- A lane that must keep running pre-merge processor branches against a shared volume during the demo
  window. Then nullable now, and drop later.
