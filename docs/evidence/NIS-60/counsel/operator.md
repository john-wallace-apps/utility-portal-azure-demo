# NIS-60 counsel: Operator

Plan read at dfb30c4. I used the Investigator's corrections (notably #11: mock-cis has no `KAFKA_BOOTSTRAP_SERVERS` in apps.bicep, and #15: `principalName()` is unspecified). I also read `origin/NIS-25-azure-iac` eventhubs.bicep and apps.bicep, 2026-12-06. Where I say "guess", it is from memory of Spring Kafka and Kafka client behaviour, not checked here.

## Read

- **Cost: nil from this card.** It creates no resource, and token fetches from the managed identity are free. The cost sits in NIS-25: an Event Hubs Standard namespace at 1 TU with auto-inflate off (eventhubs.bicep:40-47), billed while idle at roughly $0.03/hour (about $0.75/day; a guess from list price). The optional laptop probe in the plan costs nothing, but it needs NIS-25 already deployed. That deploy is a gated step, and not this card's.
- **Same image, rolled out by env: yes.** One ordering coupling: the Bicep env names the handler class. If an image built before NIS-60 runs with that env, the Kafka client fails with a ClassNotFoundException. Without the env it fails anyway, because Event Hubs refuses PLAINTEXT, so nothing gets worse. Deploy should still ship both together in one `azd up`. Rollback means removing the env, which leaves Kafka down on Azure either way. There is no partial state to lose: the outbox keeps unsent rows (OutboxRelay retries), so a failed sign-in loses no payment or event in flight.
- **How we will know it answered: the weak spot.** Actuator health does not include Kafka (the services' yml exposes `health` only, with no Kafka indicator). So `/actuator/health` through the gateway reads UP whatever Kafka is doing. Failure modes:
  - Consumers (account-service, mock-cis): a token failure at login throws when the consumer is built, so the listener container fails to start and the app crash-loops. That is loud and visible (guess, fairly confident).
  - **Silent case 1: the producer.** KafkaTemplate builds its producer lazily, on the first send from the outbox relay or the payment-processor job. A token failure then shows only as relay errors in the logs, with health UP.
  - **Silent case 2, the one I would act on: RBAC propagation.** Role assignments made by the same `azd up` can take minutes to apply. A consumer that starts first can get an authentication or authorization error. Spring Kafka 3.x then **stops that listener permanently** (`authExceptionRetryInterval` is null by default) while the app stays UP. On demo day that reads as "deployed, healthy, nothing moves" (guess on the exact Event Hubs error, confident on the Spring default).
- **Mis-wiring that will bite first** (Deploy's, but it lands on this seam): mock-cis has no `KAFKA_BOOTSTRAP_SERVERS` in apps.bicep, and its yml has no default. It will fail at start in Azure before OAUTHBEARER matters. The plan says the four names go in "NIS-25's shared env block". That block is `common`, which also feeds notification-worker. It is harmless there (no Kafka on its classpath), but it is the wrong home. A `kafka` array concatenated onto the three Kafka apps and the job, alongside `KAFKA_BOOTSTRAP_SERVERS`, puts one holder next to the bootstrap value.
- **Shared resources:** one namespace and its connection quota. At maxReplicas 1 per app, that is trivial. There is no Docker load from the new unit and slice tests. The existing Testcontainers suites are unchanged.

## Smallest version that is right (plan plus about 10 lines)

1. **A startup log line, and one per token** (about 5 lines in the handler). In `configure()`, log at INFO the scope derived from the host. In `handle()`, log at INFO "Entra token for Kafka acquired, expires <instant>", with no token text and no claims. This is the line NIS-30 can find in Log Analytics to tell "sign-in worked, authorization failed" apart from "never signed in". Set `principalName()` to a fixed, non-identifying value or the client id, never a person. Kafka logs it on refresh.
2. **Listener retry on auth errors.** Set `spring.kafka.listener.auth-exception-retry-interval` (for example PT30S): either one yml line in account-service and mock-cis, or the env `SPRING_KAFKA_LISTENER_AUTH_EXCEPTION_RETRY_INTERVAL` in Deploy's `kafka` array. This turns silent case 2 into a delay that heals itself. If it goes in env, record it as a fifth name on both cards.
3. **On NIS-25 (Deploy), not this card:** add `KAFKA_BOOTSTRAP_SERVERS` to mock-cis, and hold the Kafka names in their own array rather than in `common`.

## Slope

Flat. One class plus a pom hunk, with the env the only switch. It deletes nothing, but nothing else holds this concern, so a new home is justified. My items 1 and 2 add no mechanism: one is a log line, the other a stock Spring setting.

## Recommendation

Proceed with option B as planned, plus items 1 and 2. Send item 3 to Deploy now, because NIS-30 is Monday. NIS-30's evidence should be: the handler's token log line in each app's revision logs, consumer-group lag on `service-requests` and `service-request-results` going to zero, and one event round trip. Never health UP alone.

## What would change my mind

- If Spring Kafka 3.3.16 already retries listener auth errors by default: drop item 2.
- If Event Hubs returns a SASL failure that crash-loops consumers, rather than stopping them quietly: item 2 still helps, but becomes optional.
- If NIS-25's role assignments are known to apply before the apps start (for example, a dependsOn plus a wait): drop item 2.
