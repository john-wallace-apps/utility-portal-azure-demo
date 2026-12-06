# NIS-17 guard proofs

Each guard was broken in the source, one at a time, and its test run with `tools/dev/mvn -f services/pom.xml -pl mock-cis -am test -Dtest=<test>`; the file was restored after each run (script: the card's notes). Run 2026-12-06 ~01:00-01:20 ET at the branch head plus the uncommitted test edits.

```
FAILED (guard proven) | ops gate: role half dropped (access(ops) -> authenticated()) | -Dtest=OpsSecurityTest
    [ERROR] Tests run: 5, Failures: 3, Errors: 0, Skipped: 0, Time elapsed: 25.46 s <<< FAILURE! -- in com.demoutility.cis.OpsSecurityTest
    [ERROR] com.demoutility.cis.OpsSecurityTest.aCustomerTokenIs403OnEveryRoute -- Time elapsed: 0.018 s <<< FAILURE!
    [ERROR] com.demoutility.cis.OpsSecurityTest.theUserAudienceWithoutTheRoleIs403OnEveryRoute -- Time elapsed: 0.013 s <<< FAILURE!
    [ERROR] com.demoutility.cis.OpsSecurityTest.aServiceTokenIs403OnEveryRoute -- Time elapsed: 0.014 s <<< FAILURE!
FAILED (guard proven) | decide once: AND status = 'PENDING' deleted from confirm | -Dtest=DecisionTest
    [ERROR] Tests run: 13, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 32.70 s <<< FAILURE! -- in com.demoutility.cis.DecisionTest
    [ERROR] com.demoutility.cis.DecisionTest.rejectThenConfirmIsOneEvent -- Time elapsed: 0.095 s <<< FAILURE!
    [ERROR] com.demoutility.cis.DecisionTest.aSecondConfirmIs409AndPublishesNothing -- Time elapsed: 0.042 s <<< FAILURE!
FAILED (guard proven) | one item per request: ON CONFLICT (request_id) DO NOTHING deleted | -Dtest=RequestConsumerTest#duplicateDeliveryCreatesOneItem
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 29.46 s <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    [ERROR] com.demoutility.cis.RequestConsumerTest.duplicateDeliveryCreatesOneItem -- Time elapsed: 4.098 s <<< FAILURE!
FAILED (guard proven) | transient lookup: backoff function deleted | -Dtest=RequestConsumerTest#aLookupThatIsDownIsRetriedUntilItAnswers
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 45.55 s <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    [ERROR] com.demoutility.cis.RequestConsumerTest.aLookupThatIsDownIsRetriedUntilItAnswers -- Time elapsed: 16.08 s <<< FAILURE!
FAILED (guard proven) | own not-found only: any 404 counted as account-service's | -Dtest=RequestConsumerTest#aBare404IsRetriedNotDeadLettered
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 57.76 s <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    [ERROR] com.demoutility.cis.RequestConsumerTest.aBare404IsRetriedNotDeadLettered -- Time elapsed: 15.86 s <<< FAILURE!
FAILED (guard proven) | DLT headers: excludeHeader deleted | -Dtest=RequestConsumerTest#deadLettersCarryNoExceptionText
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 39.73 s <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    [ERROR] com.demoutility.cis.RequestConsumerTest.deadLettersCarryNoExceptionText -- Time elapsed: 5.003 s <<< FAILURE!
FAILED (guard proven) | driver detail: logServerErrorDetail line deleted | -Dtest=WorkQueueLogSafetyTest#aRefusedInsertNeverQuotesTheRow
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 47.41 s <<< FAILURE! -- in com.demoutility.cis.WorkQueueLogSafetyTest
    [ERROR] com.demoutility.cis.WorkQueueLogSafetyTest.aRefusedInsertNeverQuotesTheRow(CapturedOutput) -- Time elapsed: 4.312 s <<< FAILURE!
FAILED (guard proven) | AC #10: the uuid check deleted (cast in SQL) | -Dtest=PaymentRunsTest
    [ERROR] Tests run: 3, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 38.28 s <<< FAILURE! -- in com.demoutility.cis.PaymentRunsTest
    [ERROR] com.demoutility.cis.PaymentRunsTest.quarantinedRowsOfARun -- Time elapsed: 0.807 s <<< FAILURE!
    [ERROR] com.demoutility.cis.PaymentRunsTest.aMalformedOrUnknownRunIs404 -- Time elapsed: 0.016 s <<< FAILURE!
FAILED (guard proven) | auto-confirm off: the switch check deleted | -Dtest=DecisionTest#autoConfirmActsOnlyWhenOnAndAfterTheDelay
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 37.28 s <<< FAILURE! -- in com.demoutility.cis.DecisionTest
    [ERROR] com.demoutility.cis.DecisionTest.autoConfirmActsOnlyWhenOnAndAfterTheDelay -- Time elapsed: 0.845 s <<< FAILURE!
FAILED (guard proven) | decide once (reject): AND status = 'PENDING' deleted from reject | -Dtest=DecisionTest#confirmThenRejectIsOneEvent
    [ERROR] com.demoutility.cis.DecisionTest.confirmThenRejectIsOneEvent -- <<< FAILURE!
```

## Round 1 additions (review F2)

```
FAILED (guard proven) | reset on exception change: setResetStateOnExceptionChange(true) -> false | -Dtest=RequestConsumerTest#aLookupThatComesBackAndSaysUnknownIsDeadLettered
    [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0 <<< FAILURE! -- in com.demoutility.cis.RequestConsumerTest
    java.lang.AssertionError: timed out waiting for the dead letter
```
Deleting the line instead does NOT fail the test: spring-kafka 3.3.16 already defaults the flag to true. The
explicit line pins that default, and flipping it to false is the mutation that proves the test sees it.
