---
id: NIS-61
title: >-
  payment-processor: identity and transport failures in a blob fetch get a
  status line and the full pass
status: In Progress
assignee:
  - '@data'
created_date: '2026-12-06 05:38'
updated_date: '2026-12-06 05:53'
labels:
  - mon
dependencies:
  - NIS-52
priority: medium
ordinal: 17500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: flagged (payment-processor). Counsel: no (S card or no trigger). Plan on this card before code. Wanted before NIS-29's first Azure run.

From NIS-52's review, round 1 (F2 and F3). Neither was caused by NIS-52.
1. `BlobInbox.fetch` catches only BlobStorageException. A transport failure (UncheckedIOException from the JDK client) or a managed-identity failure (ClientAuthenticationException) escapes `PaymentPass.run`, which catches only IOException. The second outbox drain and the `payment job: result=…` summary line are skipped, and InboxRun logs only the class. Fix: catch RuntimeException in fetch, describe it, and rethrow it as an IOException.
2. `BlobInbox.describe` gives a status only for BlobStorageException. Any azure-core HttpResponseException (an identity 400 or 401, for example) should log `getResponse().getStatusCode()`; getResponse() can be null.
Also (F1, a GAP on NIS-52): the knowledge base and the describe javadoc say the exception message "quotes the request URL". More likely it carries the raw service error body. Correct the reason, and give the test's "no message" half a positive control: plant e.getMessage() in describe and watch it fail.

If we do nothing: on Monday, an identity or network failure reads as a bare class name with no job summary line. Nothing is lost (exit 1, the file stays), but diagnosis is slower.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-06 00:47, Data: nisource-interview-ad). S card; John: "1 yes" (a follow-on, then wrap up).
**Still wanted?** Yes: NIS-29's first Azure run is the likeliest place for an identity or transport failure, and today those read as a bare class name with no job summary line.
**Scope.**
1. BlobInbox.fetch catches every RuntimeException (BlobStorageException included), logs describe(e) and rethrows it as an IOException, so PaymentPass completes its second drain and summary line (exit 1).
2. describe(): BlobStorageException gives status + code (as now); any other azure-core HttpResponseException with a response gives `<Class> status=<n>`; otherwise the class.
3. Correct the reason in the javadoc and KB: the exception's message carries the service's raw error response (RequestId, time, detail), not a URL. The test gains a check that no log line carries "RequestId", with a positive control: planting the message into the log turns it red.
**Approach.** BlobInbox only, plus a package-private factory (from an already-built BlobServiceClient) so a test can inject a failing HttpClient and TokenCredential without the network. Tests in the source package.
**Reversibility / what already knows this.** Logging and one catch; nothing persisted. Failure reasons stay in one helper (describe).
**Debt.** None added. Corrects a wrong stated reason.
**NOT DOING.** Real managed identity end to end: NIS-29. If we do nothing here, nothing changes.
**For the implementer.** Class 1: never log the message, a URL or a token. Class 3: unchanged; fetch failing is exit 1, and the file stays.
**Tests.** (a) A transport failure (an injected HttpClient that errors) makes fetch throw IOException and log `(UncheckedIOException)`. (b) An identity failure (a TokenCredential that errors, https endpoint, no network) makes fetch throw IOException and log `(ClientAuthenticationException)`. (c) describe of an HttpResponseException with a 401 response logs `status=401`. (d) InboxRunTest's log test asserts no "RequestId". Guards proven: remove the RuntimeException catch, and (a)/(b) fail. Plant e.getMessage() into the log, and (d) fails.
**Size band.** S. **Re-plan trigger:** about 200 lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:53 (Data): built, PR #30 at 454de4d, review round 1 running. 66 tests green after clean; 2 guards proven (docs/evidence/NIS-61/proof.md). Size S: 21 code. Next: dispositions, merge, Done, then the Data handoff (John: "1 yes" to this follow-on, then wrap up).
<!-- SECTION:NOTES:END -->
