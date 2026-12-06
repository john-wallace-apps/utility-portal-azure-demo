# NIS-20 counsel: Pragmatist (Plan v1 at 6f1d56f)

2026-12-05 21:36 EST. Read-only. I used the Investigator's facts as given (above all #1, #10, #15).

## Read

The scope growth is real and belongs here. No other card reads a blob or archives one in Azure:
NIS-29 only starts the job, and NIS-25 only creates storage. If we wait, Monday has to build it before
the 6 PM Azure decision. So the shape is right: one source, one archiver, the job archives on 0, and
the watcher is a loop around the same `runOnce`. It is one decider (the exit code) with readers, not
a second rule. Slope is CLEAN.

The size band is low. I count roughly: BlobConfig with two auth branches ~50, BlobFileSource ~45,
BlobArchiver ~35, the `runOnce` refactor of PaymentFileJob (73 lines today) +30, the watcher with
landing ~90, compose ~20, drop-file.sh ~15. That is **~280-340 code lines**, plus ~300 lines of
Azurite tests. Honest band: **M at the top, likely just over.** It fits Sunday only if nothing
surprises.

Where it will grow (guesses, apart from #10):
- **Landing cannot delete today** (Investigator #10). The sftp inbox is 1001:100 `drwxr-xr-x`, and the
  image runs as uid 10001. The plan has no answer. Smallest fix: `user: "1001:100"` on the
  `payment-watcher` compose service, one line. Decide this in the plan, not mid-build.
- Azurite behaviour on creation time and on `ifMatch` for delete is unchecked (#16).
- atmoz/sftp runs emulated on arm64.
- The `azure` Testcontainers jar is not in ~/.m2 yet.
- The watcher service needs `healthcheck: { disable: true }`, as the job has. The image healthcheck
  curls :8080, which never listens. The plan leaves this out (one line).

## Smallest right version: cuts, ranked

1. **Drop container creation from the job.** Keep it in the watcher only, which runs locally.
   NIS-25's Bicep owns the containers in Azure. *If we do nothing: the job needs container-create
   rights it should not hold, and the same thing is created in two places.*
2. **Drop the stop flag on context close.** A SIGTERM mid-blob is just a crash: the blob stays in the
   inbox, the run stays RUNNING, and the next poll resumes it. The class-3 guard is already the
   "archive only on 0" rule. *If we do nothing: `docker compose stop` mid-run means a resume on the
   next start, which is already designed and tested.*
3. **Merge the test list to six Azurite cases.** (a) Blob mode archives on 0, and checks the source's
   name, time and bytes in the same test. (b) Exit 1 leaves the blob. (c) An exception leaves it.
   (d) An archive failure gives 1. (e) A changed ETag is not deleted. (f) One watcher poll: settled vs
   unsettled vs busy name, then processed and archived. Keep all four deletion proofs: they are
   class-3-adjacent and never-exempt in spirit, and not mine to trim.

Keep everything else: the settle check, overwrite=false, the ETag delete and the timestamped archive
path. Each is a line or two, and each closes a silent-loss path. A half-written file that lands and
posts first would make the full file a DUPLICATE_RUN, so the rest of its rows would never post. Keep
the managed-identity branch too (~10 lines): Monday at 6 PM is the worst time to write it, and ADR-003's
fallback (the watcher in Azure) needs it.

## Lanes and calendar

- **pom:** put the Azure SDK BOM import in payment-processor's own `dependencyManagement`, not in
  `services/pom.xml` (Services' shared file, #15). Tell Services, because NIS-14 (shared outbox relay,
  In Progress) edits the same pom and PaymentFileJob's imports. Whoever lands second rebases. Expect a
  small conflict in `PaymentFileJob`, so keep the `runOnce` refactor minimal.
- **Platform files:** NIS-48 (processor-is-a-job cleanup, queued) edits the same compose service,
  README and .env.example. Tell Platform before the build, not at the PR.
- **Day:** labelled Sunday, and it is planned Saturday night, which is right. It must merge Sunday,
  because NIS-29 (Monday) depends on the env var names and the archive rule.

## Recommendation

Go with Plan v1, plus the uid fix, the healthcheck line and cuts 1-3. Re-state the band as "M,
~300, may cross". Add an **early check at ~400 code lines**: stop and re-check cuts before the 600
gate. The round-3 trigger stays.

## What would change my mind

- If Azurite does not honour `ifMatch` on delete or returns no creation time, take the cheaper path.
  Use the last-modified time, and download the bytes once and compare SHA-256 before delete. Do not
  spend Sunday on Azurite workarounds.
- If the Risk seat shows that a settle window cannot be trusted under emulated sftp, I would accept a
  longer default (10s) rather than more code.
