---
id: NIS-61
title: >-
  payment-processor: identity and transport failures in a blob fetch get a
  status line and the full pass
status: In Progress
assignee:
  - '@data'
created_date: '2026-12-06 05:38'
updated_date: '2026-12-06 05:46'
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
