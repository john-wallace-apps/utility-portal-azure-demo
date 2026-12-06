---
id: NIS-52
title: >-
  payment-processor: take the Azure SDK off mixed Netty 4.1/4.2; log blob error
  codes
status: In Progress
assignee:
  - '@data'
created_date: '2026-12-06 03:43'
updated_date: '2026-12-06 05:08'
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
- [ ] #1 No Netty 4.2 jar in the image, or no Netty in the SDK path; no azure-netty-version mismatch warning at startup
- [ ] #2 Blob failures log status and error code; a test proves it and that no key or SAS is logged
- [ ] #3 Full payment-processor suite green; pom comment and KB corrected
<!-- AC:END -->
