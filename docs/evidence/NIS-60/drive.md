# NIS-60 drive (2026-12-06 12:4x-12:5x ET)

The real account-service jar (`services/account-service/target/app.jar`, built at this branch) against the
Services lane infrastructure (`tools/dev/lane-stack.sh up services`: Postgres :17220, Kafka :17221).
Script: env-only start with `env -i` (PATH=/usr/bin:/bin, so no az or azd CLI is on the credential chain).

## 1 · Azure env, no Azure (the configuration path in the real app)
Env: the four `SPRING_KAFKA_PROPERTIES_*` names exactly as NIS-60 gives Deploy,
`KAFKA_BOOTSTRAP_SERVERS=evhns-nis60-drive.servicebus.windows.net:9093` (no such namespace),
`AZURE_CLIENT_ID=00000000-0000-0000-0000-0000000nis60`. Kafka resolves bootstrap DNS before signing in, so the
name was mapped to 127.0.0.1 with `JDK_JAVA_OPTIONS=-Djdk.net.hosts.file=<file>` (first try without it:
`ConfigException: No resolvable bootstrap urls`).

Observed (log, de-duplicated):
```
	sasl.jaas.config = [hidden]
	sasl.login.callback.handler.class = class com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler
	security.protocol = SASL_SSL
Caused by: org.apache.kafka.common.KafkaException: Failed to construct kafka consumer
ERROR 54975 --- [account-service] [           main] o.a.k.c.s.o.OAuthBearerLoginModule       : Entra token request for https://evhns-nis60-drive.servicebus.windows.net/.default failed (CredentialUnavailableException)
ERROR 54975 --- [account-service] [           main] o.s.boot.SpringApplication               : Application run failed
INFO 54975 --- [account-service] [           main] d.m.EntraOAuthBearerLoginCallbackHandler : Event Hubs sign-in by managed identity: scope https://evhns-nis60-drive.servicebus.windows.net/.default, identity 00000000-0000-0000-00
java.io.IOException: Entra token request for https://evhns-nis60-drive.servicebus.windows.net/.default failed (CredentialUnavailableException)
```
`grep -c eyJ` over the whole log: 0.

Reading: Spring's relaxed binding carried every name into the consumer config; Kafka loaded the handler by
class name; the handler derived the scope from the bootstrap host and logged it with the client id; the
DefaultAzureCredential chain was asked and, with no managed identity on a Mac, failed with
CredentialUnavailableException; the error names the scope and no token. The app then fails at start
(consumer construction), so in Azure a missing identity is a crash loop, not a silent stall.

## 2 · Local env (AC1: unchanged)
Env: `KAFKA_BOOTSTRAP_SERVERS=127.0.0.1:17221`, no SASL names.
```
	sasl.login.callback.handler.class = null
	security.protocol = PLAINTEXT
INFO 22320 --- [account-service] [           main] c.d.account.AccountServiceApplication    : Started AccountServiceApplication in 2.631 seconds (process running for 2.9
INFO 22320 --- [account-service] [.payments-0-C-1] o.s.k.l.KafkaMessageListenerContainer    : account-service: partitions assigned: [payments-0, payments-1, payments-2]
INFO 22320 --- [account-service] [t-results-0-C-1] o.s.k.l.KafkaMessageListenerContainer    : account-service: partitions assigned: [service-request-results-0, service-r
health: {"status":"UP","groups":["liveness","readiness"]}
```

## Not driven
The real sign-in to Event Hubs: no namespace exists yet (`az resource list -g rg-upd-app-demo`: only
cae-upd-demo, 2026-12-06 12:39 ET). That is NIS-30's evidence (token log line, consumer-group lag, a round trip).
