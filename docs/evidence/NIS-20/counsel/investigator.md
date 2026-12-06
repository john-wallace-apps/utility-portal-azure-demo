# NIS-20 counsel: Investigator facts (Plan v1 at 6f1d56f)

2026-12-05 21:34 ET. Read-only. Worktree HEAD da6ebfa is an ancestor of main 6f1d56f; the 5 commits between them are board commits only.

## Claims checked

| # | Claim in the plan / notes | Verdict | Evidence |
|---|---|---|---|
| 1 | "NIS-19 defines the seam: a FileSource interface" (Implementation Notes) | WRONG | No `FileSource` type exists. `source/` holds `PaymentFile` (record) and `LocalFileSource` (final class, static `read(Path)`). `PaymentFileJob` calls `LocalFileSource.read(Path.of(paymentFile))` directly. |
| 2 | `PaymentFileJob.execute()` exists; exit = `RunResult.Kind.exitCode`, forced to 1 when `after.pending() > 0` | CONFIRMED | PaymentFileJob.java: package-private `int execute()`; IOException gives 1. Main: `System.exit(SpringApplication.exit(...))`. |
| 3 | Exit 0 = FINISHED, DUPLICATE_RUN, no file; 1 = BAD_FILE_NAME, CHANGED_FILE, UNFINISHED, read failure, pending events; README "archive on 0, never on 1" | CONFIRMED | RunResult.java enum; payment-processor README "Exit codes" table. |
| 4 | "Archive failure gives 1, the re-run is a DUPLICATE_RUN, then archives" | CONFIRMED (by code) | PaymentRunService.process: any non-RUNNING run under the name returns DUPLICATE_RUN before bytes are compared. Consequence in code: a DIFFERENT file under a finished name is also DUPLICATE_RUN, exit 0. |
| 5 | Duplicate detection = `payment_run.file_name` unique | CONFIRMED | V1__payment_ops_schema.sql:9 `file_name text NOT NULL UNIQUE`; database.md:91. |
| 6 | payment-file.md says the processor strips the blob path | CONFIRMED | payment-file.md "File name and re-drops". |
| 7 | LocalFileSource gives mtime as receivedAt | CONFIRMED | `Files.getLastModifiedTime(path)`. |
| 8 | README "Not here" lists the blob source and archive as NIS-20 | CONFIRMED | payment-processor README last section. |
| 9 | Compose: sftp is to be "also in profile data"; azurite already in data | CONFIRMED (today: sftp `[all, platform]`, azurite `[all, platform, data]`) | docker-compose.yml:87, :100. README profile table says `data` = postgres, kafka, azurite: it changes with this. |
| 10 | Landing: files are "deleted locally" by the watcher after upload | CONFLICTS WITH TODAY'S PERMISSIONS | Image runs as `useradd --uid 10001 app` / `USER app` (services/Dockerfile). Throwaway atmoz/sftp:alpine container with the repo's chown-inbox.sh (removed after): inbox is `drwxr-xr-x 1001:100`; demo is uid 1001 gid 100. Unlinking needs write on the directory; uid 10001 has none. |
| 11 | Watcher service: "restart unless-stopped" | CONFIRMED available | `x-service` anchor sets `restart: unless-stopped`, `mem_limit: 320m`. The image HEALTHCHECK curls :8080; the job service sets `healthcheck: { disable: true }` because there is no web server (`web-application-type: none`). |
| 12 | "about 1 GB" azcopy/az-cli image on "a 4 GB shared Docker" | Docker CONFIRMED; image size UNCHECKABLE | `docker info`: MemTotal 4110065664, 2 CPUs. No azure-cli image cached to measure. |
| 13 | Azurite has no SFTP | CONFIRMED (locally) | compose runs `azurite-blob` only (3.38.0, `--loose --skipApiVersionCheck`). |
| 14 | Test dep `org.testcontainers:azure` (AzuriteContainer) | CONFIRMED | Boot 3.5.16 manages testcontainers 1.21.4; azure-1.21.4.jar from Maven Central contains `org/testcontainers/azure/AzuriteContainer.class`. Not in ~/.m2 yet. |
| 15 | `com.azure:azure-storage-blob`, `azure-identity` via "Azure SDK BOM" | No Azure dependency anywhere in services/ today | Boot's parent does not manage `com.azure`; the BOM import goes in a pom (`services/pom.xml` is a shared file, lanes.md row Services). |
| 16 | Azurite returns blob creation time and honours ifMatch on delete | UNCHECKABLE here | Not run. The plan's own tests (source returns creation time; changed ETag not deleted) would show it. |
| 17 | Azure Blob SFTP billed hourly | CONFIRMED | learn.microsoft.com/azure/storage/blobs/secure-file-transfer-protocol-support (ms.date 2026-02-26): "Enabling SFTP has an hourly cost". |
| 18 | (Not in plan) Azure Blob SFTP prerequisites | FACT | Same page: "SFTP support requires hierarchical namespace to be enabled." |
| 19 | (Not in plan) When BlobCreated fires | FACT | learn.microsoft.com/azure/storage/blobs/storage-blob-event-overview (ms.date 2024-04-24): to fire only on a fully committed blob, filter on CopyBlob, PutBlob, PutBlockList or FlushWithClose. |
| 20 | Credentials: connection string locally, endpoint + DefaultAzureCredential in Azure | Matches NIS-25 AC #2 | NIS-25: "No connection string or secret in Container Apps settings; ... managed identity". .env.example has no storage variable today (only AZURITE_BLOB_PORT=17022, SFTP_PORT=17023, SFTP_PASSWORD). |
| 21 | `tools/forest/forest.py` not adopted | CONFIRMED | `ls tools/forest`: no such directory. |

## What the plan leaves out (facts)

- **Sources of the file:** SFTP inbox volume, inbox blob, PAYMENT_FILE (blob path from Event Grid, NIS-29). All three are used.
- **Who else holds or decides it:**
  - ADR-003: "two entry points (watcher, job argument) that call one `processFile(path)`". Also: "If the Logic App fights us on Monday, the fallback is the watcher running in Azure too (already built)." That fallback is the endpoint + managed-identity branch, which the plan unit-checks only.
  - architecture.md §3.2 and the PRD name the flow drop, land, trigger, process, archive. NIS-19's description still says it "archives the file"; NIS-19 is Done without archiving.
  - NIS-25 (Platform, open) creates "Storage with the payment containers" and sets the job's retry policy "on 1 only". The plan also creates containers from the job.
  - NIS-29 (Data, open) subscribes Event Grid "on `payments-inbox` BlobCreated". The archive writes go to `payments-archive`.
- **Inherited rules:** run id = UUID v5(name + SHA-256) (a resume needs the same bytes); archive only on 0; logs carry ids and counts only; the same image everywhere (config only, CLAUDE.md); no connection strings in Azure app settings (NIS-25 AC #2, CLAUDE.md).
- **Open cards on the same files** (forest tool not adopted):
  - NIS-14 (Services, In Progress, PR not open). Its notes: Data gave "go-ahead for NIS-14's PR to edit payment-processor's pom, its imports, ProcessorConfig and OutboxRelay.java". OutboxRelay moves to a shared module (`services/messaging` per John). PaymentFileJob imports `outbox.OutboxRelay` and `OutboxRelay.Drained`. So `pom.xml` and PaymentFileJob's imports are edited by both cards.
  - NIS-48 (Platform, queued): docker-compose.yml (the payment-processor service), README.md, .env.example, tools/dev/ports.sh. These are the files NIS-20 edits for compose, README and drop-file.sh.
  - Open PRs today: #22 (NIS-45, lanes.md), #5 (maven bump). Neither touches these files.
- **Ownership:** docker-compose.yml, local/ and tools/ are Platform's (lanes.md row Platform). `tools/dev/drop-file.sh` does not exist yet.
- **Side fact:** atmoz/sftp:alpine is linux/amd64 only and runs emulated on this arm64 host.
