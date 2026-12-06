# NIS-61 proof (2026-12-06)

- `tools/dev/mvn -pl payment-processor clean test`: 66 tests, 0 failures (63 + 3 in BlobInboxFailureTest).
- What our log line says for each failure, observed with no-network fakes (BlobInboxFailureTest):
  - transport (HttpClient errors with UncheckedIOException): `blob read failed for PAY-20261204.csv (RuntimeException <- IOException)`
  - identity (TokenCredential errors with ClientAuthenticationException): `blob read failed for PAY-20261204.csv (RuntimeException <- ClientAuthenticationException)`
  - an identity 401 with a response: `ClientAuthenticationException status=401`
  Both fetch failures are now an IOException, so PaymentPass drains again and logs its summary (exit 1).
- Guard 1: with fetch catching only BlobStorageException, BlobInboxFailureTest has 2 of 3 FAIL (a RuntimeException escapes).
- Guard 2 (positive control for "no message in our logs"): with `e.getMessage()` planted into InboxRun's archive
  warning, `InboxRunTest#blobFailuresLogTheStatusAndErrorCodeButNoUrlOrKey` FAILS on
  `RequestId:4f6705f7-…`. The message is the service's error body, not a URL (NIS-52's stated reason corrected).
- Not driven on the stack: a logging and catch change only, whose happy path is unchanged (NIS-52's drive
  covers it). Lane stacks stay down at the Coordinator's ask.
