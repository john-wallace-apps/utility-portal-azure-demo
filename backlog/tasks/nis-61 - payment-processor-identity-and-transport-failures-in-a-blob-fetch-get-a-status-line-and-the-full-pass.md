---
id: NIS-61
title: >-
  payment-processor: identity and transport failures in a blob fetch get a
  status line and the full pass
status: Done
assignee:
  - '@data'
created_date: '2026-12-06 05:38'
updated_date: '2026-12-06 17:14'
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

## Review dispositions — round 1 (1b083d8..454de4d)
Reviewer: the reviewer agent type (Read, Bash, Skill, SendMessage). Never-exempt classes 1–4: nothing from this diff.
- F1 no test covers a WRAPPED identity failure with a response (RuntimeException <- ClientAuthenticationException 401); the mutation `t == e &&` passed all tests: FIXED in edc3a57. Added the wrapped assertion. Reproduced: the mutation passes the old tests and fails the new one (anHttpFailureOtherThanStorageIsDescribedWithItsStatus:96).
- F2 two comments say UncheckedIOException where the observed chain is RuntimeException <- IOException: FIXED in edc3a57.
- F3 no committed test runs fetch failure → second drain → summary → exit 1 end to end: GAP — if we do nothing: a later narrowing of PaymentPass's catch could bring it back unseen. The reviewer ran it end to end (exit 1, summary line printed).
- F4 the SDK's own com.azure.* loggers print failure messages (identity detail text, error bodies) to the container log: GAP, for NIS-29 to check what the SDK logs in Azure (logging.level.com.azure if needed). Not never-exempt: error detail, not a credential, and not from this diff.
- F5 b.getStatusCode() when a BlobStorageException has no response: DROPPED (the reviewer's reason: the SDK constructs it with a response; pre-existing line).
- F6 broad RuntimeException catch, interrupt flag, 200-char cap: DROPPED (the reviewer's reason: chosen in the plan, the safe direction; bounded drain; local watcher; not realistic).
- CodeQL: 0 open on refs/pull/30/merge after analyze java-kotlin. CI green.
- examined: the card; reviewer.md; code-review.md; card-review.md; nis-implement §3; the full diff; BlobInbox, InboxRun, PaymentPass, PaymentWatcher's catch, InboxRunTest, Harness fields; the PR body. Ran: the suite (66/0), /code-review high, the CodeQL API, gh pr checks. In a scratch clone: the guard-1 revert, the planted-message control, the top-level-only mutation, and an end-to-end InboxRun → PaymentPass with a failing credential.
Round 2 next: the delta edc3a57 plus BlobInbox.java and BlobInboxFailureTest.java.

## Review dispositions — round 2 (454de4d..edc3a57)
Reviewer: the reviewer agent type. No FIX NOW; never-exempt: nothing in the delta. F1 and F2 confirmed fixed (the F1 mutation now fails BlobInboxFailureTest:96).
- R2-1 the new test comment could read as "a real identity failure logs a status": DROPPED (the reviewer's reason: the neighbouring test documents the no-response form; misleads no one who reads the file).
- R2-2 the 200-char cap ends the status search in a very long chain: DROPPED (the reviewer's reason: pre-existing, round 1 already dropped it as F6; real chains are 2–3 deep).
- CodeQL: 0 open (analysis on a merge whose parents include edc3a57). CI all green. Suite 66/0.
- examined: the card, reviewer.md, code-review.md, card-review.md §1 and §3, BlobInbox.java and BlobInboxFailureTest.java in full, describe( callers, UncheckedIOException grep. Ran: the suite, /code-review high, the CodeQL API, gh pr checks, and the F1 mutation in a scratch clone.

## Closing (2026-12-06 01:05, Data: nisource-interview-ad) — PR #30, squash 8248c71
Shipped: BlobInbox.fetch catches every RuntimeException and rethrows it as an IOException (the pass drains again and logs its summary, exit 1). describe walks the cause chain (the SDK wraps in a plain RuntimeException) and gives any HttpResponseException's status. The KB reason is corrected (the message is the service's error body, not a URL). A test factory BlobInbox.using.
Checks: CI green at edc3a57; CodeQL 0. Local 66/0 after clean. Guards proven: the wide catch (2 of 3 fail without it); the RequestId positive control; the wrapped-status assertion (the mutation fails it). docs/evidence/NIS-61/proof.md.
Review: 2 rounds. R1: F1 and F2 FIXED, 2 GAPs (an end-to-end test; SDK loggers print error detail, for NIS-29 to check), 2 dropped. R2: clean.
Size: planned S -> actual 21 code / 10 comment / 89 test.

2026-12-06 12:14 ET (Data, nisource-interview-01): NIS-25 round-2 review nit (Deploy, relayed by the former Data holder): BlobInbox.fetch turns every RuntimeException into an IOException without its cause. Decided: NOT CARDED. Reasons: (1) describe(e), logged at BlobInbox:106 before the rethrow, already names the cause chain's classes or the HTTP status, so a programming error shows as e.g. "blob read failed for PAY-… (NullPointerException)"; only the line number is lost. (2) Nothing in payment-processor logs a stack trace (PaymentPass:47 logs the class only), so attaching the cause would change no log. (3) Logging the trace would be a leak risk: Azure SDK messages can quote the request URL (a SAS) and response text, which is why NIS-52 logs status and code only. If we do nothing: a bug inside fetch is located by its class name, not its line; reproduce it locally to find the line.
<!-- SECTION:NOTES:END -->
