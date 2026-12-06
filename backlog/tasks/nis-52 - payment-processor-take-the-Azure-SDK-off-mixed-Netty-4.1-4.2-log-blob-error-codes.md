---
id: NIS-52
title: >-
  payment-processor: take the Azure SDK off mixed Netty 4.1/4.2; log blob error
  codes
status: Done
assignee:
  - '@data'
created_date: '2026-12-06 03:43'
updated_date: '2026-12-06 05:53'
labels:
  - mon
dependencies:
  - NIS-20
priority: medium
ordinal: 17000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-29 (the first Azure run of the job).
Lane: Data. Risk flag: flagged (payment-processor). Counsel: no (S card or no trigger). Plan on this card before code.

From NIS-20's review, round 1 (F1 and inner finding 8, both deferred to before the first Azure run).

1. **Mixed Netty.** azure-core-http-netty 1.17.0 (from azure-storage-blob 12.37.2) is built on Netty 4.2.19, while Boot 3.5's BOM pins Netty 4.1.135. The image ships both lines, with `io.netty.handler.codec.*` classes from 4.1 netty-codec and from 4.2 netty-codec-base, plus QUIC natives. Reproduced 2026-12-05: the SDK warns at startup with `"azure-netty-version":"4.2.19.Final"`, `"classpath-netty-version-io.netty:netty-common":"4.1.135.Final"`, and `netty-codec-compression: unknown (not found and is required)`. Plain HTTP to Azurite works; HTTPS, token acquisition and managed identity in Azure are untested on this classpath.
   Smallest fix: exclude azure-core-http-netty and add azure-core-http-jdk-httpclient (the JDK client, no Netty), or pin an azure-core-http-netty built on 4.1. Correct the pom comment and the knowledge-base line ("Boot keeps managing … Netty"), which are wrong.
2. **Blob error codes in logs.** InboxRun, PaymentWatcher ("poll failed") and PaymentPass (via BlobInbox.fetch's IOException) log only the exception class. An Azure 403 (missing RBAC), a 412 and a 404 all read the same. Log BlobStorageException's status and error code (never the message's URL query or a key).

If we do nothing: the first HTTPS or managed-identity run on Monday is also the first test of a mixed Netty classpath, and an RBAC failure shows only "BlobStorageException".
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 No Netty 4.2 jar in the image, or no Netty in the SDK path; no azure-netty-version mismatch warning at startup
- [x] #2 Blob failures log status and error code; a test proves it and that no key or SAS is logged
- [x] #3 Full payment-processor suite green; pom comment and KB corrected
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-06 00:09, Data: nisource-interview-ad). S card; John: "1. yes" to taking it next as a follow-on.
**Still wanted?** Yes. If we do nothing, Monday's first Azure run (NIS-29) is also the first test of a mixed Netty classpath, and an RBAC failure shows only "BlobStorageException".
**Scope.** (1) Exclude com.azure:azure-core-http-netty from azure-storage-blob and azure-identity and add com.azure:azure-core-http-jdk-httpclient 1.3.0 (azure-sdk-bom 1.3.10's version). The SDK finds the one HttpClientProvider on the classpath, the JDK's java.net.http, so the image has no Netty at all (the dependency tree shows azure-core-http-netty as its only source). (2) Blob failures log status and error code: one helper in BlobInbox (`describe(Throwable)`), used by InboxRun and PaymentWatcher, and BlobInbox.fetch logs its code before it throws, since PaymentPass logs only the class of an IOException. (3) Correct the pom comment and the KB line.
**Approach.** pom; BlobInbox (describe, plus a log line in fetch); InboxRun and PaymentWatcher call describe. Never log the exception message: its URL can carry a SAS token. Status and error code only.
**Reversibility.** All reversible: no persisted format, no contract change.
**What already knows this.** The HTTP client choice exists only in the pom (the SDK's ServiceLoader). Error logging sits in InboxRun, PaymentWatcher and PaymentPass, and the one helper keeps it in one place. Holds no other fact.
**Debt.** Removes a mixed classpath and a false comment; adds none.
**NOT DOING.** HTTPS and managed identity proven end to end. If we do nothing here, NIS-29 proves them in Azure. This card makes the classpath consistent and checks the JDK client against Azurite.
**The way out / other handlers / conflicts.** None.
**For the implementer.** Class 1: never log the message, a URL (it may hold a SAS) or a key. The same image everywhere.
**Tests.** The full payment-processor suite stays green (the blob tests now run over the JDK client). New: an archive into a missing container logs status=404 with code ContainerNotFound, and a fetch of a missing blob logs status=404 with code BlobNotFound. Both assert that no URL or key appears in the log. Check: no io.netty jar in the built app.jar, and no azure-netty-version warning in the test log.
**Size band.** S (up to 100). **Re-plan trigger:** about 200 lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:33 (Data): built, PR #29 at 757435a, review round 1 next. 63 tests green after clean; new log test proven by planting; no Netty in the tree, app.jar or running image; drop ARCHIVED on the rebuilt stack (docs/evidence/NIS-52/driven.md). Size S: 32 code. upd-data stack stopped (Coordinator's ask: Docker near its limit).

## Review dispositions — round 1 (01e5a51..757435a)
Reviewer: the reviewer agent type (Read, Bash, Skill, SendMessage). No FIX NOW; never-exempt classes 1–4: nothing found.
- F1 the test's no-URL/no-key half may have no positive control, and the stated reason (URL/SAS in the message) is probably wrong (it is the error body): CARDED NIS-61 (item 3). GAP until then: if we do nothing, the exact-format assertion still guards it, and this system uses no SAS.
- F2 non-BlobStorageException fetch failures (transport, identity) skip the second drain and the summary line, and log only the class (pre-existing): CARDED NIS-61 (medium, before NIS-29).
- F3 describe gives no status for other HttpResponseException types (an identity 400/401): CARDED NIS-61.
- F4 the KB keeps the wrong NIS-20 line with an italic correction under it: DROPPED (the reviewer's reason: it reads correctly; the KB is append-only).
- inner 2 createContainers runs outside the poll try at startup: DROPPED (the reviewer's reason: pre-existing, a local-only startup race).
- CodeQL: 0 open on refs/pull/29/merge after analyze java-kotlin. Dependabot: 0. CI all green.
- examined: range origin/main...757435a, 8 files (+109/−5). Read in full: BlobInbox, InboxRun, PaymentPass.run, PaymentWatcher, pom.xml, services/Dockerfile. Diffs of InboxRunTest, knowledge-base, journal, driven.md. Ran: mvn -pl payment-processor -am clean package (63/0/0; 0 netty warnings); unzip -l app.jar (0 netty jars; azure-core 1.61.0 with jdk-httpclient 1.3.0); javap on the jdk-httpclient timeouts; the CodeQL and Dependabot APIs; /code-review high.

## Closing (2026-12-06 00:39, Data: nisource-interview-ad) — PR #29, squash 1b522ec
Shipped: azure-core-http-netty excluded from azure-storage-blob and azure-identity, and azure-core-http-jdk-httpclient 1.3.0 added (no Netty in the image). BlobInbox.describe: storage failures log status and error code, never the message; fetch logs its reason before throwing; InboxRun and PaymentWatcher use describe. pom comment and KB corrected.
Checks: CI green at 757435a; CodeQL 0; Dependabot 0. Local: clean package 63/0/0; 0 netty warnings; 0 netty jars (local and running image). Guard proven by planting. Driven: docs/evidence/NIS-52/driven.md.
Review: one round, no FIX NOW; F1–F3 carded as NIS-61 (medium, before NIS-29); 2 dropped.
Size: planned S -> actual 32 code / 10 comment / 40 test.

2026-12-06 00:53 (Data): triage of 4 findings Platform raised in NIS-48's round-3 review (over a merge of main):
- P1 Netty 4.2 can return through another Azure SDK artifact (the exclusion covers only storage-blob and identity): VALID. Noted on NIS-60 (Kafka managed identity, Services), the next card likely to add one. Its done-check: `unzip -l app.jar | grep -c BOOT-INF/lib/netty` stays 0.
- P2 after a 412 on delete (the blob was replaced after the fetch), the line says "the next pass is a duplicate run": REJECTED. Archive runs only on exit 0, so the run's name is finished, and the next pass over the replacement bytes IS a DUPLICATE_RUN (payment-file.md: a re-drop of a finished file is never processed again). The line is accurate.
- P3 logsOf's ListAppender on the root logger records every thread: DROPPED (nit; surefire runs these classes on one thread; the test's assertions are positive matches).
- P4 BlobInbox ↔ InboxRun cyclic dependency (BlobInbox uses InboxRun.loggable): GAP — if we do nothing: a static helper call between two classes in one package; it moves with the next change to either.
<!-- SECTION:NOTES:END -->
