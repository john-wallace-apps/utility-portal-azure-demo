# NIS-52 driven (2026-12-06 00:19–00:32 ET)

- Dependency tree (`mvn dependency:tree -Dincludes=io.netty,com.azure`): only azure-core 1.61.0 and
  azure-core-http-jdk-httpclient 1.3.0; **no io.netty**. (Before: azure-core-http-netty 1.17.0 with Netty
  4.1.135 and 4.2.19 jars.)
- `mvn -pl payment-processor clean package`: 63 tests, 0 failures. **0** `azure-netty-version` warnings in the
  log (before: the SDK warned of the 4.2.19/4.1.135 mismatch and a missing netty-codec-compression).
  `target/app.jar`: 0 `BOOT-INF/lib/netty*`.
- Guard proof: with `BlobInbox.describe` planted to return only the class name,
  `InboxRunTest#blobFailuresLogTheStatusAndErrorCodeButNoUrlOrKey` FAILS (line 222). Restored.
- Stack (upd-data, rebuilt image): the watcher starts (`blob storage: auth=connection-string …`,
  `polling every PT2S`). `drop-file.sh --stack data PAY-20261126.csv` gives `ARCHIVED`, and the run is NEEDS_REVIEW
  with 1845 rows. `app.jar` copied out of the RUNNING container: 0 netty jars; azure-core-http-jdk-httpclient-1.3.0
  present. 0 `azure-netty-version` lines in the watcher's log.
