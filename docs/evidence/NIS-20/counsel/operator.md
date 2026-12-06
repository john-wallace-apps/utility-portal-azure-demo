# NIS-20 counsel: Operator (Plan v1 at 6f1d56f)

2026-12-05 21:36 ET. Read-only. Inputs: the plan, the Investigator's facts, docker-compose.yml, NIS-25 and NIS-29.

## My read

This card costs nothing in Azure: no resource is created, and tests run against Testcontainers Azurite. The
Azure risk is in what it pins down for NIS-25 (Platform IaC) and NIS-29 (Logic App starts the job), both
still open:

- **Blob SFTP needs hierarchical namespace (Investigator #18).** The storage account NIS-25 builds must be
  created with `isHnsEnabled: true`. Changing it later means a one-way account upgrade or a new account.
  Blob SFTP is billed hourly (#17), so NIS-29's runbook turns it on only for the demo. This card's blob calls
  (getProperties, download ifMatch, upload overwrite=false, delete ifMatch) are plain Blob API calls. I expect
  them to work on an HNS account, but that is a guess: Azurite is not an HNS account, so nothing local proves it.
- **The job creating containers (scope item 6) costs us least privilege.** NIS-25 AC #3 wants scoped roles.
  Creating a container needs write rights above the container, so the job's identity would need an
  account-wide role just to make two containers that Bicep already makes. I have not checked the exact
  RBAC action.
- **DefaultAzureCredential with a user-assigned identity** (NIS-25 builds user-assigned ones) needs
  `AZURE_CLIENT_ID` set. Without it, the credential looks for a system-assigned identity and fails with a
  token error. The job exits 1, the blob stays in the inbox, and the retries burn without ever succeeding.
  The plan's config list does not mention this variable.
- **Event Grid must filter on the inbox.** Archive writes are also BlobCreated events. NIS-29's subscription
  must filter the subject on `/containers/payments-inbox/`, and on the committed-blob APIs (#19).
  Otherwise each archive write starts a job run (it would be a DUPLICATE_RUN, so a wasted execution, not a
  double payment). This belongs to NIS-29, but this card picks the archive layout, so I raise it here.

**What a restart loses in flight is handled well.** A kill mid-run leaves the run RUNNING and the blob in
the inbox, and the next poll resumes the same bytes, because nothing overwrites and the delete checks the ETag. One case
is not in the plan: a kill between the archive copy and the inbox delete leaves an archive copy behind. The
next poll reads the blob as a DUPLICATE_RUN and archives it again under a new timestamp prefix, so there are two
archive copies. That is harmless; say it in the README.

**The same image is used everywhere.** Behaviour is chosen by env, and PAYMENT_SOURCE defaults to local,
which keeps today's behaviour. To roll back, revert the PR: there is no schema change and no data to
migrate. Good.

**Shared resources.**
- **Docker memory.** The compose header says "Docker Desktop has 8 GB", but the Investigator measured
  4.11 GB (#12). Profile `all` already adds up to about 3.52 GB of `mem_limit` (postgres 256, kafka 900,
  azurite 256, sftp 64, keycloak 700, mailpit 64, jaeger 256, gateway 64, 3 x 320 for the services). The
  watcher's 320m takes that to about 3.84 GB, which is 93% of the measured total. Limits are ceilings, not
  what the containers use, but two JVMs at peak plus Kafka could hit an OOM kill during the demo.
- **The sftp image runs emulated** (amd64 on arm64), and it now joins profile `data`.
- **The landing delete fails today (#10).** The app runs as uid 10001 and the inbox is owned by 1001:100.

**Who is told when it fails.** The watcher has no web server, so it has no healthcheck. `unless-stopped`
restarts a crash but not a loop that is stuck or failing every poll. The signal that is missing is "nothing
happened", and right after a drop that looks the same as "still working". On demo day the person told is
John, at the keyboard, and only if `drop-file.sh` tells him.

## The smallest version that is right

Plan v1 as written, plus the three changes below. Together they add about 30 lines of code and compose,
and remove one mechanism (the job creating containers). The size stays in M.

## Changes, ranked

1. **The job never creates containers. Bicep (NIS-25) owns them.** The watcher creates them only locally,
   or creates them only when a connection string is configured. This replaces scope item 6's "and by the
   job". Tell NIS-25 (Platform) now, while it is open: (a) `isHnsEnabled: true`; (b) both containers in
   Bicep; (c) the job's identity gets Storage Blob Data Contributor scoped to the two containers;
   (d) `AZURE_CLIENT_ID` set on the job. On this card, add `AZURE_CLIENT_ID` to the env names the module
   README lists, and log the auth mode at start (connection string or managed identity, never the value).
2. **`drop-file.sh` waits for the outcome.** After the sftp put, it reads the watcher's logs for that
   file name for up to about 60 s. It prints `ARCHIVED <path>`, `LEFT IN INBOX exit=1 run=<id>`, or
   `NO OUTCOME after 60s (is payment-watcher running?)`. To feed it, the watcher logs one outcome line
   per blob (name, run id, exit code, archive path) and one start line. This is the "how will we know it
   answered" evidence for AC #1, and it turns a silent watcher into a visible failure. It costs about 15 lines.
3. **Fix the landing permission in compose, not in Java.** Give the `payment-watcher` service
   `user: "1001:100"`, the sftp user's uid and gid. The guard tests then prove the delete as well as the
   upload. Also correct the compose header's "8 GB" to the measured 4.11 GB, and either drop the watcher
   from profile `all` (it is needed only in `data`) or give it `mem_limit: 256m` and a 160m heap. Both
   compose edits are Platform's: tell Platform first, as the plan already says it will.

## Slope verdict

Mostly acceptable. The watcher and landing loop are local-only code in the production image, which is
justified because ADR-003 names "the watcher running in Azure too" as the fallback. But that fallback costs
money if it is ever used: a Container App kept at minReplicas 1 to poll would use up the monthly free
vCPU-seconds in a few days (a rough estimate). It should be enabled only for the demo, like Blob SFTP, and
NIS-29's runbook should say so. The job creating containers is the one step on the wrong slope; change 1
removes it.

## Recommendation

Proceed with Plan v1 plus changes 1 to 3. Tonight, send the NIS-25 note (HNS, containers in Bicep,
container-scoped role, AZURE_CLIENT_ID) and the NIS-29 note (filter on payments-inbox and on
PutBlob/PutBlockList/FlushWithClose).

## What would change my mind

- **On change 1:** if NIS-25 has already decided to give the job an account-wide role for another reason,
  container creation in the job costs nothing extra (it is still redundant).
- **On change 2:** if the Architect or Pragmatist shows that the demo watches the ops screen for the run
  rather than a terminal, the outcome line belongs there, and `drop-file.sh` can just put the file.
- **On memory:** a measured `docker stats` peak for profile `all` well under 3.5 GB.
