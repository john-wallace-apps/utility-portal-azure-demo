# NIS-60 guard proofs (2026-12-06)

Each guard was weakened in place, `tools/dev/mvn -q -f services/pom.xml -pl messaging -o test -Dtest=EntraOAuthBearerLoginCallbackHandlerTest` was run, and the file restored (`git status` clean of the change afterwards). Output, trimmed:

```
## G1 host suffix weakened to contains()
[ERROR] Tests run: 19, Failures: 3, Errors: 0, Skipped: 0, Time elapsed: 0.200 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost(String)[1] -- Time elapsed: 0.007 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost(String)[2] -- Time elapsed: 0.003 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost(String)[3] -- Time elapsed: 0.006 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost:128 
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost:128 
## G2 SASL_SSL check deleted
[ERROR] Tests run: 19, Failures: 4, Errors: 0, Skipped: 0, Time elapsed: 0.243 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnyProtocolButSaslSsl(String)[1] -- Time elapsed: 0.011 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnyProtocolButSaslSsl(String)[2] -- Time elapsed: 0.003 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnyProtocolButSaslSsl(String)[3] -- Time elapsed: 0.002 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAMissingProtocol -- Time elapsed: 0.002 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesAMissingProtocol:158 
## G3 mechanism check deleted
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.204 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnyMechanismButOauthBearer -- Time elapsed: 0.107 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesAnyMechanismButOauthBearer:167 
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0
## G4 one-host check deleted
[ERROR] Tests run: 19, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 0.170 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost(String)[5] -- Time elapsed: 0.005 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.refusesTwoHostsGivenAsAList -- Time elapsed: 0.002 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesAnythingButOneEventHubsHost:128 
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.refusesTwoHostsGivenAsAList:138 
[ERROR] Tests run: 19, Failures: 2, Errors: 0, Skipped: 0
## G5 scope as a constant
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.183 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.scopeComesFromTheConfiguredHostNotAConstant -- Time elapsed: 0.018 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.scopeComesFromTheConfiguredHostNotAConstant:88 
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0
## G6 token toString deleted (default Object.toString) replaced by value-printing
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0, Time elapsed: 0.192 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.tokenToStringNeverCarriesTheValue -- Time elapsed: 0.016 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.tokenToStringNeverCarriesTheValue:114 
[ERROR] Tests run: 19, Failures: 1, Errors: 0, Skipped: 0
## G7 principal from token instead of client id
[ERROR] Tests run: 19, Failures: 2, Errors: 0, Skipped: 0, Time elapsed: 0.224 s <<< FAILURE! -- in com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.tokenToStringNeverCarriesTheValue -- Time elapsed: 0.034 s <<< FAILURE!
[ERROR] com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandlerTest.principalIsTheClientIdOrAConstantNeverTheToken -- Time elapsed: 0.003 s <<< FAILURE!
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.principalIsTheClientIdOrAConstantNeverTheToken:105 
[ERROR]   EntraOAuthBearerLoginCallbackHandlerTest.tokenToStringNeverCarriesTheValue:114 
[ERROR] Tests run: 19, Failures: 2, Errors: 0, Skipped: 0
```
