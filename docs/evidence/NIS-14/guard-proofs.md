# NIS-14 guard proofs (2026-12-05)

Each guard deleted alone (planted by the script below, file restored after), its test run; red means proven.
P11's first run planted against the duplicate tests only and stayed green: the effects are idempotent too (decided stays decided, one feed row per object), so processed_event got its own test (anEventAlreadyRecordedAsProcessedIsSkipped), which the plant turns red.

## P1 GET binds the token's account
plant: ServiceRequestStore.java: `FROM service_request WHERE id = ? AND account_id = ?` -> `FROM service_request WHERE id = ? AND ? IS NOT NULL`
test: ServiceRequestsTest#anotherAccountsRequestIs404AndSoIsAMalformedId
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 82.01 s <<< FAILURE! -- in com.demoutility.account.ServiceRequestsTest
  [ERROR] com.demoutility.account.ServiceRequestsTest.anotherAccountsRequestIs404AndSoIsAMalformedId -- Time elapsed: 0.969 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P2 idempotency key scoped per account
plant: ServiceRequestStore.java: `WHERE account_id = ? AND idempotency_key = ?` -> `WHERE ? IS NOT NULL AND idempotency_key = ?`
test: ServiceRequestsTest#anotherAccountWithTheSameKeyGetsItsOwnRequest
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 76.30 s <<< FAILURE! -- in com.demoutility.account.ServiceRequestsTest
  [ERROR] com.demoutility.account.ServiceRequestsTest.anotherAccountWithTheSameKeyGetsItsOwnRequest -- Time elapsed: 0.928 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P3 /internal/** needs account-internal + account.internal
plant: SecurityConfig.java: `.requestMatchers("/internal/**").access(mockCis)` -> `.requestMatchers("/internal/**").authenticated()`
test: InternalAndMeTest#theInternalAudienceWithoutTheRoleIs403+aCustomerIs403OnInternal+anOpsAdminIs403OnInternal+theRoleWithoutTheInternalAudienceIs403
exit: 1
  [ERROR] Tests run: 4, Failures: 4, Errors: 0, Skipped: 0, Time elapsed: 73.47 s <<< FAILURE! -- in com.demoutility.account.InternalAndMeTest
  [ERROR] com.demoutility.account.InternalAndMeTest.anOpsAdminIs403OnInternal -- Time elapsed: 0.699 s <<< FAILURE!
  [ERROR] com.demoutility.account.InternalAndMeTest.theInternalAudienceWithoutTheRoleIs403 -- Time elapsed: 0.051 s <<< FAILURE!
  [ERROR] com.demoutility.account.InternalAndMeTest.aCustomerIs403OnInternal -- Time elapsed: 0.051 s <<< FAILURE!
  [ERROR] com.demoutility.account.InternalAndMeTest.theRoleWithoutTheInternalAudienceIs403 -- Time elapsed: 0.041 s <<< FAILURE!
  [ERROR] Tests run: 4, Failures: 4, Errors: 0, Skipped: 0

## P4 /api/me needs account-api + customer|ops-admin
plant: SecurityConfig.java: `.requestMatchers("/api/me").access(anyUser)` -> `.requestMatchers("/api/me").authenticated()`
test: InternalAndMeTest#theInternalAudienceIs403OnMe+aUserWithNeitherRoleIs403OnMe
exit: 1
  [ERROR] Tests run: 2, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 69.79 s <<< FAILURE! -- in com.demoutility.account.InternalAndMeTest
  [ERROR] com.demoutility.account.InternalAndMeTest.theInternalAudienceIs403OnMe -- Time elapsed: 0.751 s <<< FAILURE!
  [ERROR] com.demoutility.account.InternalAndMeTest.aUserWithNeitherRoleIs403OnMe -- Time elapsed: 0.036 s <<< FAILURE!
  [ERROR] Tests run: 2, Failures: 2, Errors: 0, Skipped: 0

## P5 /me roles from the one claim path
plant: MeController.java: `List<String> held = AudienceAndRole.roles(jwt, roleClaim);` -> `List<String> held = new java.util.ArrayList<>(AudienceAndRole.roles(jwt, roleClaim)); if (jwt.getClaimAsStringList("roles") != null) held.addAll(jwt.getClaimAsStringList("roles"));`
test: InternalAndMeTest#aRoleOutsideTheConfiguredClaimPathIsNotShown
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 69.86 s <<< FAILURE! -- in com.demoutility.account.InternalAndMeTest
  [ERROR] com.demoutility.account.InternalAndMeTest.aRoleOutsideTheConfiguredClaimPathIsNotShown -- Time elapsed: 0.722 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P6 a decided request stays decided
plant: ServiceRequestStore.java: `AND status NOT IN (%s)` -> `AND (status NOT IN (%s) OR true)`
test: ConsumersTest#aLaterRejectionNeverFlipsAConfirmedRequest
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 77.86 s <<< FAILURE! -- in com.demoutility.account.ConsumersTest
  [ERROR] com.demoutility.account.ConsumersTest.aLaterRejectionNeverFlipsAConfirmedRequest -- Time elapsed: 1.109 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P7 envelope account equals data account
plant: EventConsumers.java: `        EventGuards.requireAccountMatch(e);` -> `        // planted: guard removed`
test: ConsumersTest#anAccountMismatchGoesToTheDeadLetterTopicAndChangesNothing
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 96.26 s <<< FAILURE! -- in com.demoutility.account.ConsumersTest
  [ERROR] com.demoutility.account.ConsumersTest.anAccountMismatchGoesToTheDeadLetterTopicAndChangesNothing -- Time elapsed: 16.80 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P8 a result must name the request's own account
plant: EventConsumers.java: `if (!owner.equals(e.accountid())) {` -> `if (false) {`
test: ConsumersTest#aResultForAnotherAccountsRequestIsDeadLettered
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 96.42 s <<< FAILURE! -- in com.demoutility.account.ConsumersTest
  [ERROR] com.demoutility.account.ConsumersTest.aResultForAnotherAccountsRequestIsDeadLettered -- Time elapsed: 16.75 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P9 relay moves only CHECKED to SENT_TO_BILLING
plant: ServiceRequestStore.java: `WHERE id = ? AND status = 'CHECKED' RETURNING` -> `WHERE id = ? RETURNING`
test: OutboxTest#aLateRelayNeverMovesADecidedRequestBack
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 77.03 s <<< FAILURE! -- in com.demoutility.account.OutboxTest
  [ERROR] com.demoutility.account.OutboxTest.aLateRelayNeverMovesADecidedRequestBack -- Time elapsed: 1.406 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P10 a concurrent same-key submit answers from the winner
plant: ServiceRequests.java: `return replay(accountId, key, submitted).orElseThrow(() -> e);` -> `throw e;`
test: ServiceRequestsTest#concurrentSubmitsWithOneKeyMakeOneRequest
exit: 1
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 91.34 s <<< FAILURE! -- in com.demoutility.account.ServiceRequestsTest
  [ERROR] com.demoutility.account.ServiceRequestsTest.concurrentSubmitsWithOneKeyMakeOneRequest -- Time elapsed: 1.063 s <<< FAILURE!
  [ERROR] Tests run: 1, Failures: 1, Errors: 0, Skipped: 0

## P11 processed_event once-only
plant: EventConsumers.java: `if (fresh == 1) {` -> `if (true) {`
test: ConsumersTest#theSameResultDeliveredTwiceIsAppliedOnce+aPaymentAddsOneFeedRowEvenWhenDeliveredTwice
exit: 0
  [INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0

## P11 processed_event once-only
plant: EventConsumers.java: `if (fresh == 1) {` -> `if (true) {`
test: ConsumersTest#anEventAlreadyRecordedAsProcessedIsSkipped+theSameResultDeliveredTwiceIsAppliedOnce
exit: 1
  [ERROR] Tests run: 2, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 92.95 s <<< FAILURE! -- in com.demoutility.account.ConsumersTest
  [ERROR] com.demoutility.account.ConsumersTest.anEventAlreadyRecordedAsProcessedIsSkipped -- Time elapsed: 1.222 s <<< FAILURE!
  [ERROR] Tests run: 2, Failures: 1, Errors: 0, Skipped: 0


## The script
```python
import subprocess, sys, pathlib
WT = pathlib.Path("/Users/john/Desktop/Developer/AppsInc/Code/wt/NIS-14")
M = "services/account-service/src/main/java/com/demoutility/account/"
P = [
 ("P1 GET binds the token's account", M+"requests/ServiceRequestStore.java",
  "FROM service_request WHERE id = ? AND account_id = ?", "FROM service_request WHERE id = ? AND ? IS NOT NULL",
  "ServiceRequestsTest#anotherAccountsRequestIs404AndSoIsAMalformedId"),
 ("P2 idempotency key scoped per account", M+"requests/ServiceRequestStore.java",
  "WHERE account_id = ? AND idempotency_key = ?", "WHERE ? IS NOT NULL AND idempotency_key = ?",
  "ServiceRequestsTest#anotherAccountWithTheSameKeyGetsItsOwnRequest"),
 ("P3 /internal/** needs account-internal + account.internal", M+"config/SecurityConfig.java",
  '.requestMatchers("/internal/**").access(mockCis)', '.requestMatchers("/internal/**").authenticated()',
  "InternalAndMeTest#theInternalAudienceWithoutTheRoleIs403+aCustomerIs403OnInternal+anOpsAdminIs403OnInternal+theRoleWithoutTheInternalAudienceIs403"),
 ("P4 /api/me needs account-api + customer|ops-admin", M+"config/SecurityConfig.java",
  '.requestMatchers("/api/me").access(anyUser)', '.requestMatchers("/api/me").authenticated()',
  "InternalAndMeTest#theInternalAudienceIs403OnMe+aUserWithNeitherRoleIs403OnMe"),
 ("P5 /me roles from the one claim path", M+"web/MeController.java",
  "List<String> held = AudienceAndRole.roles(jwt, roleClaim);",
  'List<String> held = new java.util.ArrayList<>(AudienceAndRole.roles(jwt, roleClaim)); if (jwt.getClaimAsStringList("roles") != null) held.addAll(jwt.getClaimAsStringList("roles"));',
  "InternalAndMeTest#aRoleOutsideTheConfiguredClaimPathIsNotShown"),
 ("P6 a decided request stays decided", M+"requests/ServiceRequestStore.java",
  "AND status NOT IN (%s)", "AND (status NOT IN (%s) OR true)",
  "ConsumersTest#aLaterRejectionNeverFlipsAConfirmedRequest"),
 ("P7 envelope account equals data account", M+"messaging/EventConsumers.java",
  "        EventGuards.requireAccountMatch(e);", "        // planted: guard removed",
  "ConsumersTest#anAccountMismatchGoesToTheDeadLetterTopicAndChangesNothing"),
 ("P8 a result must name the request's own account", M+"messaging/EventConsumers.java",
  "if (!owner.equals(e.accountid())) {", "if (false) {",
  "ConsumersTest#aResultForAnotherAccountsRequestIsDeadLettered"),
 ("P9 relay moves only CHECKED to SENT_TO_BILLING", M+"requests/ServiceRequestStore.java",
  "WHERE id = ? AND status = 'CHECKED' RETURNING", "WHERE id = ? RETURNING",
  "OutboxTest#aLateRelayNeverMovesADecidedRequestBack"),
 ("P10 a concurrent same-key submit answers from the winner", M+"requests/ServiceRequests.java",
  "return replay(accountId, key, submitted).orElseThrow(() -> e);", "throw e;",
  "ServiceRequestsTest#concurrentSubmitsWithOneKeyMakeOneRequest"),
 ("P11 processed_event once-only", M+"messaging/EventConsumers.java",
  "if (fresh == 1) {", "if (true) {",
  "ConsumersTest#anEventAlreadyRecordedAsProcessedIsSkipped+theSameResultDeliveredTwiceIsAppliedOnce"),
]
only = sys.argv[1:] 
for name, f, old, new, test in P:
    if only and name.split()[0] not in only: continue
    path = WT / f
    src = path.read_text()
    assert src.count(old) == 1, (name, src.count(old))
    path.write_text(src.replace(old, new))
    try:
        r = subprocess.run(["tools/dev/mvn", "-B", "-f", "services/pom.xml", "-pl", "account-service", "-am", "test",
                            "-Dtest=" + test, "-Dsurefire.failIfNoSpecifiedTests=false"],
                           cwd=WT, capture_output=True, text=True)
        out = r.stdout
        lines = [l for l in out.splitlines() if ("Tests run:" in l and " in " not in l) or "<<<" in l]
        print(f"## {name}\nplant: {f.split('/')[-1]}: `{old}` -> `{new}`\ntest: {test}\nexit: {r.returncode}")
        for l in lines[:8]: print("  " + l.strip()[:200])
        print(flush=True)
    finally:
        path.write_text(src)
```
