# NIS-58 guard proofs (2026-12-06 11:41 ET)

Each guard broken in the source, its test run with `tools/dev/mvn -f services/pom.xml -pl <module> -am test -Dtest=<test>`, the file restored after.

```
FAILED (guard proven) | account-service: logServerErrorDetail line deleted | -Dtest=DriverDetailTest
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 14.25 s <<< FAILURE! -- in com.demoutility.account.DriverDetailTest
    [ERROR] com.demoutility.account.DriverDetailTest.aRefusedInsertNeverQuotesTheRow -- Time elapsed: 0.504 s <<< FAILURE!
FAILED (guard proven) | payment-processor: logServerErrorDetail line deleted | -Dtest=PaymentProcessorApplicationTest#aRefusedInsertNeverQuotesTheRow
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 20.63 s <<< FAILURE! -- in com.demoutility.payments.run.PaymentProcessorApplicationTest
    [ERROR] com.demoutility.payments.run.PaymentProcessorApplicationTest.aRefusedInsertNeverQuotesTheRow -- Time elapsed: 0.453 s <<< FAILURE!
FAILED (guard proven) | mock-cis: requestId pattern check deleted | -Dtest=RequestConsumerTest#aMalformedRequestIdIsDeadLetteredWithoutALookup
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 31.69 s <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    [ERROR] com.demoutility.cis.RequestConsumerTest.aMalformedRequestIdIsDeadLetteredWithoutALookup -- Time elapsed: 15.52 s <<< FAILURE!
```
