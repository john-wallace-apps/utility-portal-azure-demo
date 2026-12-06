---
id: NIS-20
title: 'Payment file ingress locally: SFTP drop to Azurite blob, watcher, archive'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
updated_date: '2026-12-06 02:31'
labels:
  - sun
dependencies:
  - NIS-2
  - NIS-19
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Make the local pipeline real: a file dropped over SFTP lands in the `payments-inbox` blob container in Azurite (a small sync container or script), the processor's watcher picks it up, and processed files move to `payments-archive`. `tools/dev/drop-file.sh <file>` drives it for the demo.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 sftp put of a sample file results in a processed run without manual steps
- [ ] #2 Processed files move to the archive container
- [ ] #3 drop-file.sh documented in the README
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v1 (2026-12-05 21:35, Data: nisource-interview-ad)

**Still wanted?** Yes. If we do nothing, Sunday's demo has no "drop a file, watch it post" step, and the Azure job (NIS-29) has no way to read a blob or archive one.

**Re-rated: counsel YES, risk flag FLAGGED for the archive decision.** The card said "Counsel: no, unflagged". Since then the scope has grown (the 2026-12-05 note): the same source serves the Azure job, which crosses the Platform seam (compose, tools/, NIS-29's job start). Archiving a file whose run never finished leaves payment rows without an outcome, which is next to never-exempt class 3. So: core four + Operator, and each archive guard is proven by deleting it.

**Scope.** The smallest version that meets the need:
1. A **blob file source** in payment-processor: it reads one blob from the inbox container as PaymentFile(name = base name, receivedAt = the blob's creation time, bytes).
2. An **archiver**: copies the blob to `payments-archive`, then deletes it from the inbox only if its ETag is unchanged. It runs only after a confirmed exit 0.
3. **The job (Azure)**: with `PAYMENT_SOURCE=blob`, PAYMENT_FILE is a blob path whose last segment names the inbox blob. The job archives on 0 before it exits. An archive failure makes the exit 1, and the re-run is a DUPLICATE_RUN, then archives.
4. **A watcher mode (local)**: `PAYMENT_WATCH=true` loops forever. Each poll (a) lands SFTP files into the inbox and (b) runs each inbox blob through the same path as the job (drain, process, drain, archive on 0).
5. **Landing (local stand-in for Azure Blob SFTP):** `PAYMENT_LANDING_DIR` is the SFTP inbox volume. A file that has settled (mtime older than PAYMENT_LANDING_SETTLE, default 3s) is uploaded with overwrite=false, then deleted locally. If the inbox already holds that name (a run still pending), the file waits in landing. It never overwrites the bytes a RUNNING run resumes on.
6. **Containers**: the inbox and archive are created if missing at watcher start (and by the job, idempotently).
7. Compose: a `payment-watcher` service (profiles all/data, restart unless-stopped), with sftp also in profile data and the sftp-inbox volume mounted at the landing dir. `tools/dev/drop-file.sh <file>` does an sftp put. README section.
Done = AC #1–#3, plus the job reads and archives a blob (tested against Azurite).

**Goal served.** Milestone 2 (Sunday): the payment pipeline demo end to end locally. It also prepares the Azure job read path for Monday (NIS-29).

**Approach** (all new classes in `services/payment-processor/.../source/` and a new `BlobConfig`, so ProcessorConfig/OutboxRelay stay untouched for NIS-14):
- `BlobFileSource` (read by name: getProperties → download with ifMatch(etag) so name/time/bytes are one version; also `list()` of inbox names). `BlobArchiver.archive(name, etag, bytes)`: upload to the archive as `<UTC yyyyMMdd'T'HHmmss'Z'>/<name>` with overwrite=false, then delete the inbox blob with ifMatch(etag).
- `PaymentFileJob.execute()` is refactored into `runOnce(Supplier<PaymentFile>)` returning the code. Local vs blob is chosen by `PAYMENT_SOURCE`, and archiving happens only when code == 0 and the source is blob. The exit behaviour is unchanged when PAYMENT_SOURCE is unset (the default is local).
- `PaymentWatcher` (ApplicationRunner, active on PAYMENT_WATCH=true; the job's runner then does nothing). It loops over poll interval PAYMENT_WATCH_INTERVAL (default 10s): land, list, runOnce per blob, archive on 0. Any exception in one blob is logged by class and leaves that blob in the inbox. A stop flag on context close makes it exit between blobs.
- Config: `PAYMENT_STORAGE_CONNECTION_STRING` (local: Azurite's well-known dev account, from compose env, not hard-coded) OR `PAYMENT_STORAGE_ENDPOINT` + DefaultAzureCredential (Azure managed identity; no connection string in app settings). Plus `PAYMENT_INBOX_CONTAINER` (payments-inbox) and `PAYMENT_ARCHIVE_CONTAINER` (payments-archive).
- pom: `com.azure:azure-storage-blob`, `com.azure:azure-identity` (Azure SDK BOM), and test `org.testcontainers:azure` (AzuriteContainer).

**Options considered.**
- Watcher: (A, chosen) a mode in the same image: one code path, mirrors Azure (the job does one blob, the watcher loops). (B) A separate container running `docker compose run` per blob: needs the Docker socket, heavier.
- SFTP→blob: (A, chosen) a landing loop inside the watcher. It is a few lines, uses the same SDK, and is off unless PAYMENT_LANDING_DIR is set. (B) A sync container with azcopy/az-cli: about 1 GB of image on a 4 GB shared Docker, plus a second credential path. (C) Point SFTP at the blob directly: not possible locally (Azurite has no SFTP).
- Source selection: (A, chosen) an explicit PAYMENT_SOURCE=local|blob. (B) Infer from whether storage is configured: ambiguous, and a misconfigured local job would read the wrong place.

**Reversibility.** Archive layout `payments-archive/<timestamp>/<name>`: easy to change (NIS-29/runbook read it). Env var names are a seam with NIS-29 (Data's own card) and compose (Platform): named once, in the module README. No DB or contract change: payment-file.md already says the processor strips the blob path. Nothing persisted except blobs.

**What already knows this.**
- Sources of a file: the SFTP inbox volume (landing), the inbox blob (watcher/job), PAYMENT_FILE (job). Event Grid's subject is NIS-29's input; we take the last path segment, as payment-file.md says.
- Holders/deciders: "finished or not" is decided ONLY by RunResult.Kind.exitCode plus the outbox pending check in PaymentFileJob. The archiver asks that code and never re-decides. Duplicate-run detection stays in PaymentRunService (payment_run.file_name unique). receivedAt: today LocalFileSource gives mtime; blob gives creation time; PaymentFile holds it.
- Inherited rules: resume reads the same bytes (run id = name + SHA-256), hence no overwrite in landing and an ETag-conditional delete. Archive only on 0 (README seam table). Logs carry ids, names and counts, never rows. The same image everywhere (config only).

**Forest signals and grade.** `tools/forest/forest.py` is not adopted in this repo (no such path). By hand: one concern (the archive decision) lives in one place (the exit code). The new classes read it. CLEAN.

**Debt.** Adds: a second runner (watcher) beside the job, sharing runOnce, so no duplicated logic. The landing loop is local-only code in the image (off by default), so it is debt-light. It removes the README's "Not here" gap.

**NOT DOING.**
- An in-memory skip list for files that keep failing (BAD_FILE_NAME, CHANGED_FILE). If we do nothing, such a file is retried and logged every poll (10s) until someone removes it. That is acceptable noise for a demo, and the run row, not the log, is the record.
- Multiple watcher instances. If we do nothing, two watchers could process the same blob at once. Duplicate run detection plus CIS idempotency on payment_id still post each payment once, but we run one replica (compose has no scale).
- Managed-identity auth proven end to end: NIS-29 proves it in Azure. If we do nothing here, the endpoint+credential branch is compiled but only unit-checked locally.
- Azurite container creation outside the processor. If we do nothing, nothing breaks: the watcher creates them.

**The way out.** No user-facing refusal. A file stuck in landing (inbox name busy) moves on once the inbox blob is archived. The README says how to clear a stuck inbox blob.

**Other handlers on the same event.** None (no input handling).

**Conflicts with the project's principles.** None: Azure Blob stays the store, and local Azurite proves the code first (ADR-006). The local-only landing loop is a stand-in for Azure's Blob SFTP, said so in the README.

**For the implementer.**
- Class 3: archive ONLY on a confirmed 0. An exception, a crash or a code of 1 leaves the blob in the inbox. The ETag-conditional delete never removes bytes a resume would need. Landing never overwrites.
- No secret in code: the Azurite well-known key lives in compose env/.env.example only, never in Java or application.yml defaults.
- Logs: blob name, run id, codes; never bytes or rows.
- Don't touch ProcessorConfig/OutboxRelay (NIS-14). The pom edit is told to Services first.
- Compose, tools/dev/drop-file.sh: Platform paths, edited through this card, Platform told.

**Tests.** Testcontainers Azurite + the existing Harness (Postgres, Kafka, StubCis):
- the blob source returns name/creation time/bytes;
- the job with PAYMENT_SOURCE=blob processes and archives on 0;
- a CIS failure (exit 1) leaves the blob in the inbox and unarchived;
- an exception in processing leaves it;
- an archive failure gives exit 1;
- a changed blob (ETag) is not deleted;
- watcher one-poll: landing uploads a settled file, skips an unsettled one, leaves a file whose name is busy in the inbox;
- the whole loop: landing → processed → archived.
Guards proven by deletion: (1) the code==0 check before archive; (2) the ifMatch on delete; (3) overwrite=false on landing; (4) the settle check.

**Size band.** M (101–300 code lines), toward the top. **Re-plan trigger:** about 600 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, from NIS-19's counsel): scope addition. No card owned the blob file source or the archive step when the processor runs as the Azure job (NIS-29 only starts it). Build ONE blob file source here: name, receivedAt (the blob's creation time) and bytes. Archive the blob on finish. Credentials come from config. Use it in both the local watcher and the job (PAYMENT_FILE then names a blob path). NIS-19 defines the seam: a FileSource interface, PAYMENT_FILE, and exit codes 0 (finished, duplicate run or no file) and 1 (work left undone: re-run the same bytes). Archive only on exit 0, never on exit 1.

2026-12-05 21:33 (Data, nisource-interview-ad): took the lane from nisource-interview-3a; NIS-20 In Progress, plan v1 written, counsel convened (core four + Operator + Compliance and security).
- Platform (nisource-interview-7a) AGREES: NIS-20 edits docker-compose.yml (payment-watcher service, sftp in profile data, landing volume, Azurite env), a new tools/dev/drop-file.sh and a README section. Its asks: drop-file.sh tested with /bin/bash (macOS bash 3.2, the CI tools job); payment-watcher stays off the gateway (a worker, no health route). Sequencing: Platform's NIS-48 (drop the processor's gateway health route) touches the payment-processor compose service; Platform rebases if NIS-20 lands first.
- Services told (NIS-14, shared outbox module): NIS-20 edits payment-processor pom.xml and PaymentFileJob.java, and does not touch ProcessorConfig.java or OutboxRelay.java.
<!-- SECTION:NOTES:END -->
