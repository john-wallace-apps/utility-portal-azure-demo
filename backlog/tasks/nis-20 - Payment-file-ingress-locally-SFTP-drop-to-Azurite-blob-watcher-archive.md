---
id: NIS-20
title: 'Payment file ingress locally: SFTP drop to Azurite blob, watcher, archive'
status: Done
assignee:
  - data
created_date: '2026-12-05T05:34:56Z'
updated_date: '2026-12-06 05:06'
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
- [x] #1 sftp put of a sample file results in a processed run without manual steps
- [x] #2 Processed files move to the archive container
- [x] #3 drop-file.sh documented in the README
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v2 (2026-12-05 21:50, Data: nisource-interview-ad). On John's word, "1. yes 2. yes", to the counsel synthesis: the rclone re-frame and the class-3 partial-upload fix in this card. Plan v1 is in git history (6f1d56f).

**Still wanted?** Yes. Without it, Sunday has no "drop a file, watch it post" demo, and the Azure job (NIS-29) cannot read or archive a blob.

**Risk flag: FLAGGED** (services/payment-processor is a flagged path; the archive decision is class-3-adjacent). **Counsel:** convened (synthesis in notes).

**Scope.**
1. **SFTP lands as a blob (local).** The compose `sftp` service becomes `rclone/rclone:1.69 serve sftp` onto Azurite's `payments-inbox`. It keeps SFTP_PORT, user `demo` and SFTP_PASSWORD, with profiles all/platform/data, and stays off the gateway. The atmoz service, the sftp-inbox volume and local/sftp/chown-inbox.sh are retired, and the KB entry gets a "superseded" note.
2. **One fetch-run-archive path** (`InboxRun.process(name) -> exit code`), used by the Azure job and the local watcher:
   - fetch the blob (properties, then download with ifMatch(ETag)) as PaymentFile(base name, the blob's creation time, bytes) plus its ETag;
   - run the existing pass (drain, process, drain);
   - archive ONLY on a final code 0. The archive copies the exact bytes to `payments-archive/<UTC yyyyMMdd'T'HHmmss'Z'>/<name>` (overwrite=false), then deletes the inbox blob with ifMatch(ETag).
   - Any exception, or a failed archive, makes the code 1 and leaves the blob in place.
3. **Job (Azure):** `PAYMENT_SOURCE=blob`. The last segment of PAYMENT_FILE names the inbox blob (the container part is ignored). The default `local` keeps today's behaviour.
4. **Watcher (local):** `PAYMENT_WATCH=true` polls every PAYMENT_WATCH_INTERVAL (compose: 2s).
   - It takes ONLY names matching PaymentRunService.FILE_NAME, so a `.part` upload is never touched (class-3 guard).
   - It logs one outcome line per blob: `watcher: file=… exit=… outcome=ARCHIVED|LEFT_IN_INBOX`.
   - It creates the two containers only when a connection string is configured (local). The job never creates them: NIS-25's Bicep owns them.
5. **Credentials:** exactly one of PAYMENT_STORAGE_CONNECTION_STRING (local, Azurite's public dev key in compose/.env.example only) or PAYMENT_STORAGE_ENDPOINT plus DefaultAzureCredential (Azure; AZURE_CLIENT_ID for a user-assigned identity). Both set or neither: fail at start, naming the variables, never the values. The chosen mode is logged.
6. **tools/dev/drop-file.sh <file>** (bash 3.2, driven by /usr/bin/expect):
   - it refuses a name that is not PAY-YYYYMMDD.csv;
   - it puts the file as `.NAME.part`, then renames (class-3 guard);
   - it skips host-key prompts for localhost only;
   - it waits up to 60s for the watcher's outcome line and prints ARCHIVED / LEFT IN INBOX / NO OUTCOME.
7. **Compose `payment-watcher`:** the same image, PAYMENT_WATCH=true, healthcheck disabled, mem 256m, profiles all/data, off the gateway.
8. **Docs:**
   - The module README: env table (adding AZURE_CLIENT_ID), the watcher, archive layout, the harmless second archive copy after a crash between copy and delete, and how to re-run (a new file date via generate.mjs; a re-drop is a duplicate run by contract).
   - Root README: a drop-file.sh section.
Done = AC #1–#3, plus the job reading and archiving a blob against Azurite.

**Goal served.** Milestone 2 (Sunday): the local payment pipeline end to end. It also prepares the Azure job's read path for Monday (NIS-29).

**Approach** (Data paths unless noted):
- `run/PaymentPass` (new): the drain–process–drain–summary logic moves out of PaymentFileJob unchanged and takes a `FileReader` (throws IOException; null = no file).
- `source/BlobInbox` (new): fetch, archive, eligible names, createContainers.
- `source/InboxRun` (new).
- `PaymentWatcher` (new ApplicationRunner, `payments.watch=true`). PaymentFileJob becomes conditional on watch being off, and routes blob or local.
- `BlobConfig` (new): built only when source=blob or watch=true.
- pom: the Azure SDK BOM imported in the processor pom (not services/pom.xml), azure-storage-blob, azure-identity, test org.testcontainers:azure.
- ProcessorConfig and OutboxRelay stay untouched (NIS-14).
- Platform paths, with its agreement on this card: docker-compose.yml, .env.example, tools/dev/drop-file.sh, README.md (append), knowledge-base note (append).

**Options considered.**
- Landing: (A, chosen, spiked) rclone serves SFTP onto the blob. This removes the landing loop, the permission problem and the symlink path, and matches Azure Blob SFTP. (B) A Java landing loop plus a compose permission fix: more code in the image that never runs in Azure.
- Partial uploads: (A, chosen) `.part` then rename, plus the FILE_NAME filter. (B) A settle timer: a guess, and the spike shows an aborted put still commits.
- Watcher: a mode of the same image (ADR-003's one processing path), rather than a docker-run-per-blob sidecar.

**Reversibility.**
- Env names and the archive layout are a seam with NIS-29 and NIS-25, named once in the module README.
- No DB or contract change: payment-file.md already says the blob path is stripped.
- The inbox delete is the one irreversible step: ETag-conditional, after a copy of the same bytes exists; soft delete in Azure (NIS-25 (e)).

**What already knows this.**
- Sources: the SFTP put lands as a blob (rclone locally, Blob SFTP in Azure). Event Grid's subject feeds PAYMENT_FILE (NIS-29).
- "Finished?" is decided only by RunResult.Kind.exitCode plus the outbox pending check (PaymentPass). The archiver reads that code.
- Duplicate runs are decided only by payment_run.file_name. The name rule is only PaymentRunService.FILE_NAME (the watcher reuses it, and drop-file.sh mirrors it for a friendly refusal).
- Containers: Bicep in Azure, the watcher locally.
- Inherited rules: resume reads the same bytes (run id = name + SHA-256); archive on 0 only; logs carry ids and valid names, otherwise lengths; the same image everywhere.

**Forest.** Not adopted here. By hand: CLEAN (one decider; the archiver and watcher read it).

**Debt.** Removes the atmoz service, its volume and chown script, and the README's "Not here" gap. Adds a second runner that shares PaymentPass and InboxRun, with no duplicated logic. drop-file.sh mirrors the name regex, which is acceptable: it is a demo nicety, and the processor stays the decider.

**NOT DOING.**
- A skip list for bad names: a gap card (Data, low). If we do nothing, a misnamed blob is never processed or shown to the clerk; the watcher skips it silently every poll.
- Multiple watchers. If we do nothing, two would race on one blob, but the duplicate-run check plus the ETag delete still post once. Compose runs one.
- Managed identity proven end to end: NIS-29 does it in Azure. If we do nothing, that branch is compiled and config-checked only.
- A graceful stop flag. If we do nothing, a stop mid-file is a crash, and resume handles it.

**The way out.** A blob left in the inbox (exit 1) is retried every poll. The README says how to remove one (the rclone sftp `rm`, or Azure Storage Explorer).

**Other handlers.** None.

**Conflicts with principles.** None. Azure Blob stays the store, and Azurite proves the code (ADR-006). rclone is a local stand-in for Blob SFTP, said in the README.

**For the implementer.**
- Class 3: archive only on a confirmed final 0; take only FILE_NAME names; ETag on fetch and delete; overwrite=false on the archive.
- Class 1: no key in Java/yml; the Azurite dev key only in compose/.env.example, commented as public and local-only.
- Class 4: never log bytes or rows; log names only after FILE_NAME passes.
- Stay off ProcessorConfig/OutboxRelay; tell Services about PaymentFileJob → PaymentPass.

**Tests** (Testcontainers Azurite + Harness: Postgres, Kafka, StubCis):
1. fetch returns the name, creation time and bytes;
2. exit 0 archives (archive holds the same bytes, inbox empty);
3. CIS 422 → exit 1, blob still in the inbox, archive empty;
4. a pass that throws leaves the blob;
5. a failed archive → exit 1;
6. a blob changed after fetch is not deleted (ETag);
7. the watcher ignores `.PAY-….csv.part` and other names;
8. job blob mode via PAYMENT_FILE path;
9. the credential check (both, neither).
Guards proven by deletion:
- (1) the code==0 check before archive;
- (2) ifMatch on delete;
- (3) the FILE_NAME filter in the watcher;
- (4) overwrite=false on the archive.
Driven: the stack up, drop-file.sh of a new-dated file → ARCHIVED, the run row, and the archive listing. drop-file.sh is checked under /bin/bash.

**Size band.** M (101–300 code lines). **Re-plan trigger:** about 600 code lines (early re-check at about 400), or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, from NIS-19's counsel): scope addition. No card owned the blob file source or the archive step when the processor runs as the Azure job (NIS-29 only starts it). Build ONE blob file source here: name, receivedAt (the blob's creation time) and bytes. Archive the blob on finish. Credentials come from config. Use it in both the local watcher and the job (PAYMENT_FILE then names a blob path). NIS-19 defines the seam: a FileSource interface, PAYMENT_FILE, and exit codes 0 (finished, duplicate run or no file) and 1 (work left undone: re-run the same bytes). Archive only on exit 0, never on exit 1.

2026-12-05 21:33 (Data, nisource-interview-ad): took the lane from nisource-interview-3a; NIS-20 In Progress, plan v1 written, counsel convened (core four + Operator + Compliance and security).
- Platform (nisource-interview-7a) AGREES: NIS-20 edits docker-compose.yml (payment-watcher service, sftp in profile data, landing volume, Azurite env), a new tools/dev/drop-file.sh and a README section. Its asks: drop-file.sh tested with /bin/bash (macOS bash 3.2, the CI tools job); payment-watcher stays off the gateway (a worker, no health route). Sequencing: Platform's NIS-48 (drop the processor's gateway health route) touches the payment-processor compose service; Platform rebases if NIS-20 lands first.
- Services told (NIS-14, shared outbox module): NIS-20 edits payment-processor pom.xml and PaymentFileJob.java, and does not touch ProcessorConfig.java or OutboxRelay.java.

## Senior Counsel — plan (2026-12-05 21:45)
**Seats:** Investigator; core four; Operator (Container Apps job, Azure storage auth); Compliance and security (credentials, managed identity). Reports are in docs/evidence/NIS-20/counsel/ (they ride the PR). Every seat is the proper agent type; the worktree was untouched apart from the report files.
**Facts:**
- No FileSource interface exists (only the PaymentFile record and LocalFileSource).
- The watcher (uid 10001) cannot delete files from the atmoz SFTP inbox (1001:100, mode 755). Plan step 5 fails as written.
- payment-processor is a flagged path (card-review §1), so the card was never unflagged.
- The image healthcheck curls :8080, so the watcher service needs `healthcheck: disable`.
- Docker has 4.11 GB, and profile `all` already reserves about 3.5 GB.
**Spike (mine, docs/evidence/NIS-20/counsel/rclone-spike.md):**
- `rclone serve sftp` over Azurite lands a put as an inbox blob. A slow put shows no blob until it is complete.
- An ABORTED put commits a partial blob under the final name.
- Put to `.NAME.part`, then rename, works.
**Agreement:** the core is sound. One decider (the final exit code after the second drain), the archive is a copy of the exact processed bytes, the delete is ETag-conditional, and the watcher runs as a mode of the same image. The job must NOT create containers: Bicep (NIS-25) owns them, and creating them would need account-wide rights (Operator, Architect, Pragmatist). Keep the 4 guard proofs. Slope CLEAN.
**Splits:**
- FACT (spike, settled): where landing lives. The Architect's re-frame, rclone as the SFTP server onto Azurite, removes the landing loop, the settle timer, the permission problem and the symlink-secrets path (Security #1). It matches Azure Blob SFTP. The Pragmatist, Operator and User advocate instead fix permissions in compose (user 1001:100). Security rejects running the watcher as the SFTP user. The spike shows rclone works.
- **SAFETY (class 3), Risk R1:** a stalled or aborted upload can leave a partial file under the final name (now proven for rclone; Risk argues the same for atmoz). A partial run then makes the full re-drop a duplicate run, so the remaining rows never post. Fix in the card: drop-file.sh puts `.PAY-….csv.part` and renames; the watcher takes only names matching FILE_NAME. NIS-29: Event Grid is filtered to `payments-inbox/blobs/PAY-*.csv`.
**Recommendation (plan v2):**
1. Replace the atmoz sftp service with rclone serve sftp onto Azurite (Platform's compose: agreement needed). Delete the landing loop and PAYMENT_LANDING_DIR.
2. `.part`+rename in drop-file.sh, plus the FILE_NAME filter in the watcher (guard).
3. ONE fetch-run-archive method used by the job and the watcher. The blob read returns file+ETag; the ETag stays out of PaymentFile.
4. The job never creates containers; the watcher creates them only on a connection string (local).
5. Exactly one storage credential branch, else fail at start; log the mode only (Security #2). AZURE_CLIENT_ID goes in the README env table (Operator).
6. Names that fail FILE_NAME are logged by length only (Security #3, Risk R3).
7. drop-file.sh: expect-driven (no sshpass here), no host-key prompt for localhost, a name check before the put, and it waits up to 60 s for the watcher's outcome line, then prints ARCHIVED / LEFT IN INBOX / NO OUTCOME. PAYMENT_WATCH_INTERVAL=2s in compose. The watcher logs one outcome line per blob.
8. Compose watcher: healthcheck disabled, mem 256m, profiles all/data, off the gateway.
9. README: a re-run means a new file date (generate.mjs); a re-drop is a duplicate run by contract. A copy between archive and delete can leave a second archive copy, which is harmless.
**Dropped:**
- The stop flag (a mid-file stop is a crash, and resume handles it).
- A skip list (bad names get a gap card instead).
- The Azure BOM in services/pom.xml (Services' shared file, one user today; it goes in the processor pom).
- user 1001:100 (made moot by rclone).
**Cross-lane:** NIS-25 lines to Platform (HNS for Blob SFTP, both containers in Bicep, Blob Data Contributor scoped to the two containers, AZURE_CLIENT_ID on the job, blob soft delete). NIS-29 lines on its card. Gap card: bad-name files are retried every poll and never shown to the clerk.
**Mechanism:** none new. The Investigator's live permission check caught it.
changed: landing moves out of Java into rclone; the partial-file guard is added; the job doesn't create containers. became: plan v2 (on John's word). counsel paid: yes (a class-3 path and a broken step found before code).

2026-12-05 21:44 (Data): Platform (nisource-interview-7a) AGREES, if John agrees, to replacing the atmoz/sftp compose service with rclone serve sftp onto Azurite. Its conditions:
- keep the SFTP_PORT name (ports.sh offset 23);
- pin the rclone image tag (1.69);
- keep the service off the gateway;
- the KB is append-only: add a "superseded by rclone (NIS-20)" note under knowledge-base.md:34 rather than deleting.
Nothing of Platform's uses the sftp-inbox volume or chown-inbox.sh. Platform has put the NIS-25 lines (a)–(f) on NIS-25 (43dd61f).
WAITING ON JOHN: plan v2 (rclone re-frame) and the class-3 partial-upload fix in this card (both recommended yes). No code until he answers.

2026-12-05 22:35 (Data): built, PR #25 at 88ba8f0, review round 1 next.
- Tests: 62 green after mvn clean (51 existing + 11 new). 4/4 guards PROVEN by deletion (docs/evidence/NIS-20/guards-proven.txt).
- Driven on upd-data (docs/evidence/NIS-20/driven.md): archive; duplicate run; refusals; wrong password; an aborted upload leaves only `.part` (no run); CIS down gives LEFT IN INBOX, then ARCHIVED once it is back.
- Fixed while driving: expect one-line blocks were literal patterns (60 s stalls, dead failure branches); the sftp healthcheck log noise.
- Size: 458 code lines, past my early re-check (~400) and under the trigger (600). About 100 are the job logic moved into PaymentPass (counted as added and removed); about 160 are compose, drop-file.sh and yml. All in plan v2, so no re-plan.
- watcher profile: [all] only, not all/data as planned. Posting needs keycloak and mock-cis, which are not in the data profile. sftp is in all/platform/data.

## Review dispositions — round 1 (252d3ee..88ba8f0)
Reviewer: the reviewer agent type (tools Read, Bash, Skill, SendMessage). No FIX NOW, nothing ESCALATED. Never-exempt classes 1–4 checked: nothing found.
- F1 mixed Netty 4.1.135 / 4.2.19 in the image (azure-core-http-netty 1.17.0); the pom/KB claim "Boot manages Netty" is wrong: CARDED NIS-52 (medium, blocks NIS-29). Reproduced from the test log: "azure-netty-version":"4.2.19.Final" vs "netty-common":"4.1.135.Final", netty-codec-compression missing.
- F2 a re-drop over an unfinished blob overwrites the only copy of its bytes, and the run stays RUNNING: CARDED NIS-53 (low). Not never-exempt: visible as RUNNING; the sender holds the file; Azure soft delete (NIS-25 (e)) recovers it; the same as with atmoz.
- i1 drop-file.sh can report an older same-name blob's outcome: GAP — if we do nothing: a same-name re-drop while the old one retries prints the old outcome (the README steers to fresh dates).
- i2 PAYMENT_WATCH values other than true/false switch every runner off: DROPPED (the reviewer's reason: never set in Azure, no loss, TRUE fails loudly).
- i3 baseName strips container/folder: DROPPED (the contract requires stripping; NIS-29's filter documented).
- i4 endless 2 s retries of never-clearing files: CARDED NIS-53.
- i5 watcher profile [all] vs the plan's all/data: GAP — recorded on the card at 22:35 (posting needs keycloak and mock-cis). If we do nothing: drop files on the main or platform stack; the data stack gives NO OUTCOME.
- i6 watcher depends_on lacks kafka/keycloak/mock-cis: GAP — if we do nothing: one LEFT IN INBOX right after a compose up, which heals on the next poll.
- i7 drop-file.sh path quoting, and a stray .part after a failed rename: GAP — if we do nothing: an odd path fails the put, or a .part blob the watcher ignores (README: how to rm).
- i8 blob failures logged by exception class only: CARDED NIS-52 (item 2).
- i9 profile summary comments stale: DROPPED (the reviewer's reason: a slight, comment-only mislead).
- CodeQL: 0 open alerts on refs/pull/25/merge (after analyze java-kotlin passed). Dependabot: 0.
- examined: range origin/main...88ba8f0, 29 files (+1502/−59). Read in full: every Java main/test file in the diff, pom.xml, application.yml, docker-compose.yml, .env.example, tools/dev/drop-file.sh, both READMEs, knowledge-base, journal, evidence (driven.md, guards-proven.txt, prove-guards.py, rclone-spike.md). Also: RunResult, PaymentRunService, FlywaySeedConfig, PaymentProcessorApplication, lane-stack.sh, payment-file.md. Ran: mvn -pl payment-processor -am test (62/0/0), /code-review high, gh pr checks 25, the CodeQL and Dependabot APIs, and a throwaway docker run listing the Netty jars in app.jar. Not done: drove the stack; checked rclone's rename overwrite.

## Closing (2026-12-05 22:45, Data: nisource-interview-ad) — PR #25, squash ede3bb9
Shipped:
- payment-processor: PaymentPass (the job's pass, unchanged); InboxRun (fetch pinned to the ETag, run, archive ONLY on a final 0); BlobInbox (exactly one credential: connection string locally, endpoint + managed identity in Azure; the archive never overwrites; the delete is ETag-conditional); PaymentWatcher (PAYMENT_WATCH=true, takes only PAY-YYYYMMDD.csv names); PaymentFileJob routes PAYMENT_SOURCE=local|blob.
- compose: sftp is rclone/rclone:1.69 serving SFTP onto Azurite (atmoz, its volume and chown script removed); payment-watcher (profile all).
- tools/dev/drop-file.sh: bash 3.2 + expect; .part then rename; prints the outcome.
- Docs: module and root READMEs, KB, journal.
Checks: CI green at 88ba8f0 (services, tools, stack, portal, CodeQL ×2); CodeQL 0 open; Dependabot 0. Local: mvn clean test 62/0/0; 4/4 guards PROVEN (docs/evidence/NIS-20/guards-proven.txt). Driven: docs/evidence/NIS-20/driven.md.
Review: one round, no FIX NOW. Carded NIS-52 (mixed Netty + blob error codes, blocks NIS-29) and NIS-53 (files that never finish); 4 GAPs; 3 DROPPED.
Size: planned M (101–300) -> actual 458 code / 93 comment / 233 test / 49 prose (about 100 code lines are moved job logic counted twice; under the 600-line trigger).

2026-12-06 00:06 (Data): John's word to Platform on replacing atmoz/sftp with rclone, as relayed by Platform (nisource-interview-7a) and quoted from its session: "ok". (John's own answer to Data on the same choice: "1. yes 2. yes", in plan v2.)
<!-- SECTION:NOTES:END -->
