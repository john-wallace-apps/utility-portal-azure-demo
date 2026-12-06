# NIS-20 counsel: Architect (Plan v1 at 6f1d56f)

2026-12-05, read-only. Inputs: the plan, the Investigator's report (its corrections taken as fact),
ADR-003, ADR-006, architecture.md §3.2 and §5, payment-file.md, lanes.md, PaymentFileJob, source/,
the processor README, NIS-25/29/48.

## Read

The core holds. "Archive only on 0" has one decider (the exit code), and it matches ADR-003's "two
entry points, one processFile". No ratified contract changes: payment-file.md already says the
processor strips the blob path. Investigator #1 matters: no `FileSource` interface exists, so the
note's "NIS-19 defines the seam" is wrong. The plan's `runOnce(Supplier<PaymentFile>)` effectively
creates that interface, which is fine. But a Supplier cannot throw IOException, and it drops the ETag
the archiver needs. Three seams are open and not written down, and one piece of the frame is wrong.

## Challenging the frame: the landing loop is in the wrong home

The question I tried: should the processor own "SFTP volume to blob" at all? In Azure it does not.
Blob SFTP writes straight to the blob, and NIS-29's Event Grid filter (Investigator #19) decides when
a file is whole. The plan instead puts local-only code (a settle timer, overwrite=false, a local
delete) into the production image. Two of its four guard proofs test code that never runs in Azure.
It also breaks on today's permissions: uid 10001 cannot unlink in the 1001-owned 755 inbox
(Investigator #10), so it needs a Platform change anyway. And overwrite=false protects locally
against something Azure lets happen: a re-drop over SFTP overwrites the inbox blob. In Azure, the
CHANGED_FILE refusal and the ETag-conditional delete are what handle that. The local build should
exercise those, not a stand-in rule.

**Better shape (needs a spike, unverified):** swap atmoz/sftp for one container running
`rclone serve sftp` on an azureblob remote pointed at Azurite. Then an sftp put lands directly as an
inbox blob, the same shape as Azure Blob SFTP. A block blob shows up only after its commit, which is
the local twin of the FlushWithClose filter. The landing loop, the settle check, guard proofs 3 and
4, PAYMENT_LANDING_DIR and the uid problem all go away. I believe the rclone image is multi-arch,
which would end the amd64 emulation. I am guessing about rclone's emulator/endpoint flags and its
upload-on-close behaviour: spike it for 20 minutes. **What would change my mind:** the spike fails,
or Platform declines the sftp swap. Then keep the plan's landing loop, behind a Platform fix for the
inbox permissions agreed on the card. The watcher-as-a-mode frame holds: I tried a separate container
(Option B) and Event Grid locally. ADR-003 already decides this, and the watcher is also ADR-003's
Azure fallback.

## Seams and Azure survival (in-card fixes)

1. **Fetch, run, archive is one method.** Example: `InboxRun.process(name) -> code`, called by both
   the job in blob mode and the watcher. The blob source returns `(PaymentFile, etag)`. Keep the ETag
   out of `PaymentFile`, which is domain. Otherwise the archive rule ends up written twice.
2. **Container existence has three holders**: NIS-25's Bicep, the watcher and the job. Graded MINOR
   (3 holders, no measured signal: forest is not adopted). Fix: drop create-if-missing from the job.
   In Azure the containers are Bicep's. A job that creates them needs rights beyond least privilege
   (NIS-25 AC #3) and makes a call on every run. Only the watcher creates them, locally.
3. **The config seam with Platform (NIS-25) needs a line on NIS-25's card, not a message**
   (lanes.md):
   - PAYMENT_SOURCE=blob, PAYMENT_STORAGE_ENDPOINT, and the container names;
   - **AZURE_CLIENT_ID**: the plan misses it. With a user-assigned identity, DefaultAzureCredential
     needs it, or it fails in Azure only;
   - HNS on the account if Blob SFTP will be demoed (Investigator #18).
   The module README stays the one home for the names. Bicep reads them from there.
4. **NIS-29 obligations, on its card:**
   - the Event Grid subject filter scoped to `payments-inbox`, so archive writes never trigger a job;
   - FlushWithClose/PutBlob/PutBlockList only, so the job never reads a half-written SFTP file. A
     partial file would get its own run id and post.
   - PAYMENT_FILE's accepted format: the plan uses the last path segment and always reads the
     configured inbox. Say in the README that the container part is ignored.
5. **The watcher service must set `healthcheck: { disable: true }`** like the job service. The image's
   HEALTHCHECK curls :8080, which never listens (Investigator #11).
6. **Lane paths:** docker-compose.yml, tools/dev/drop-file.sh and the root README are Platform's, and
   NIS-48 is queued on the same lines. Get Platform's agreement on the card before building (lanes.md
   line 17), as NIS-14 did. Tell Services about the pom and PaymentFileJob import overlap with NIS-14.
   Put the Azure SDK BOM import in `services/pom.xml` (the shared file), so other services use the one
   version when they need azure-identity.

## Smallest right version, size, slope

The plan minus the job's container creation, plus the one-method fetch/run/archive. With rclone: also
minus landing, about 150 to 220 code lines in Data plus about 15 compose lines in Platform. Without
rclone: the plan's top-of-M band. **Slope:** fine if the landing goes. Otherwise it adds a local-only
concern to a production image, with its own tests, that Azure never runs. That is small debt, but
debt rather than deferral.

## Recommendation (ranked)

1. Spike rclone-over-Azurite as the SFTP server. If it works, delete the landing loop from the plan.
2. Merge fetch, run and archive into one method; drop the job's container creation; disable the
   watcher's healthcheck.
3. Write the NIS-25 lines (env names, AZURE_CLIENT_ID, HNS) and the NIS-29 lines (subject filter,
   commit-only events, PAYMENT_FILE format) on those cards, and get Platform's agreement on NIS-20.
