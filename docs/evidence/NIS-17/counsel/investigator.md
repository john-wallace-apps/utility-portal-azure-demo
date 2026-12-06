# NIS-17 counsel: Investigator (plan v1, board commit 4a8ddd2)

Checked 2026-12-06 00:18 ET in worktree `wt/NIS-17` (main f5804c4). origin/main is now 7454d3a; between the two only `backlog/tasks/*` files changed (`git diff --stat HEAD origin/main`: 5 card files).

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Dependencies NIS-4, NIS-5, NIS-6, NIS-14, NIS-16 are Done | CONFIRMED | origin/main card files: `status: Done` for each |
| 2 | `/api/**` on the Mock CIS is already gated to audience account-api AND role ops-admin (NIS-16) | CONFIRMED | `mock-cis/.../config/SecurityConfig.java`: `.requestMatchers("/api/**").access(ops)`, then `anyRequest().denyAll()` |
| 3 | `cis.work_item`, `ops_setting`, `outbox` and `processed_event` exist, with the `work_item_decided` CHECK and `work_item_pending` index | CONFIRMED | `V1__cis_schema.sql` |
| 4 | ops_setting is seeded false/10; the seed holds CIS-771093 | CONFIRMED | `R__seed.sql` lines 80-94. ADR-007:11 gives "default 10 s" |
| 5 | V2 `cis_order_number_seq` is additive and conflicts with nothing | **WRONG (collision)** | mock-cis has only `V1__`. NIS-37 (Data lane, open: tighten the DB checks) plans "one `V2__` per affected schema" and lists cis.work_item finding F4 (a CHECK on reason_code/reason_text and cis_order_number). Two `V2__` files in `db/migration` of one schema make Flyway fail. |
| 6 | 401/403 count as transient because "ServiceTokens drops the cached token on them" | **WRONG for 403** | NIS-47 (open, Services: ServiceTokens 403 eviction) F2: "In Spring Security 6.5.11 only a 401 does". The ServiceTokens javadoc says 401 or 403, which is the wording NIS-47 corrects. |
| 7 | `ServiceTokens.clientCredentials` (mock-cis client, audience account-internal) | CONFIRMED | Signature `(tokenUri, clientId, clientSecret, scope, timeout)`; the secret is required (`ServiceJwt.required`). Realm `local/keycloak/demo-utility-realm.json:286` has client `mock-cis` with secret `${MOCK_CIS_CLIENT_SECRET}`, role `account.internal` and the account-internal audience mapper. account-internal.openapi.yaml says "the Mock CIS managed identity in Azure" (the NIS-26 switch). |
| 8 | Lookup outcomes: 200 details, 404 to the DLT, 5xx/timeout retried 1/10/60 outside the 3 attempts | CONFIRMED | events.md:83-86 (5xx or timeout; 404 or account mismatch to the DLT). Treating 401/403/connection refused as transient is the plan's own addition; events.md names only "5xx or timeout". |
| 9 | `DeadLetters.errorHandler(template)` exists; an overload with `setBackOffFunction` is possible | CONFIRMED | `DeadLetters.java`: `FixedBackOff(1000L, ATTEMPTS-1)`, `ATTEMPTS = 3`. `javap` on spring-kafka 3.3.16 (Boot 3.5.16): `FailedRecordProcessor.setBackOffFunction(BiFunction<ConsumerRecord,Exception,BackOff>)` exists |
| 10 | `max.poll.interval` (5 min) is above the 60 s sleep | CONFIRMED (Kafka default) | No override in any `application.yml` (grep empty). 300000 ms is the Apache Kafka client default. Event Hubs Kafka-endpoint limits: UNCHECKABLE offline (Deploy could check the Microsoft "Kafka configs for Event Hubs" page) |
| 11 | OutboxRelay is shared with no hook; OutboxDrain/MessagingConfig shape from account-service | CONFIRMED | `messaging/OutboxRelay.java` 4-arg constructor (no-op hook); it reads the unqualified table `outbox` (search_path resolves it to cis). `account-service/.../OutboxDrain.java` uses `@Scheduled(fixedDelayString="${demo.outbox.poll-ms}")` |
| 12 | `EventIds.requestConfirmed/Rejected`; insert ON CONFLICT (id) DO NOTHING | CONFIRMED | `EventIds.java`; events.md:78-80 |
| 13 | Reject builds `ServiceRequestRejected.of(code)` | STALE wording | The real signature is `of(requestId, accountId, type, notifyEmail, rejectedAt, reasonCode)`. The canonical constructor refuses any text that is not canned |
| 14 | notifyEmail comes from `payload->>'notifyEmail'` | **WRONG for some requests** | `NotifyEmail` is optional, default true (openapi:1031). `NewRequestValidator.java:96-102` stores the key only when it was sent, so the lookup's `details` may lack it and the expression returns NULL. account-service uses `d.path("notifyEmail").asBoolean(true)` (ServiceRequests.java:172). The requested event carries a required boolean `notifyEmail` |
| 15 | processed_event/listener name `mock-cis.service-requests`, idIsGroup=false, group mock-cis | CONFIRMED (convention) | account-service EventConsumers: `"account-service.service-request-results"`, `idIsGroup = false`. events.md:54: groups are named after the service |
| 16 | Ops routes and bodies follow the contract | CONFIRMED, with one omission | openapi:368-640. `GET /ops/payment-runs` takes the `limit` parameter (1-50, default 20); plan step 7 lists it only for the work queue. Settings 0-600 matches `OpsSettings`. 409 "Already handled" matches `AlreadyDecided` |
| 17 | payment_ops read-only grant to cis_svc | CONFIRMED | `V1__payment_ops_schema.sql:67-68`: USAGE plus SELECT on payment_run and quarantined_row; database.md:20 |
| 18 | OneHomeTest: assert all four code-to-text pairings (UI's ask) | CONFIRMED (the ask) | NIS-12:133 "Only 2 of the 4 code/text pairings are tested"; NIS-14:291. Today OneHomeTest compares the `reasonText` enum to `customerText()` by position. The schema holds the pairing as `if/then` rules (rejected.v1.schema.json:29-32), and `apps/portal/scripts/gen-api.mjs:141` reads them |
| 19 | The dead-letter tile has an error state on the live stack | CONFIRMED | `PaymentRunsPage.tsx:71-75`: DeadLetterTile is wrapped in QueryPanel. NIS-13 is Done; NIS-18 is in the Services column, not Done |
| 20 | DLQ peek-only Listen rule: ask Deploy (infra/ is Deploy's after NIS-51) | CONFIRMED (card note) | NIS-17 note of 2026-12-05 22:06; NIS-51 is Done |
| 21 | Compose's mock-cis block lacks Kafka and lookup env and `depends_on kafka` | CONFIRMED | `docker-compose.yml:229-241` has DB, SEED and postgres only. `ACCOUNT_SERVICE_INTERNAL_URL` appears in no compose, yml or bicep file today; only in the account-internal contract. Other services use `KAFKA_BOOTSTRAP_SERVERS: kafka:9092` |
| 22 | The local gateway routes /api/ops/ to the Mock CIS | CONFIRMED | `local/nginx/templates/default.conf.template:52-53` |
| 23 | forest: no signals, 9 cards | CONFIRMED | Re-ran `dev-practices/tools/forest/forest.py --days 90 --paths ...` with the same output. The tool is not vendored in this repo's `tools/`, though `dev-practices.json` carries a `forest` config |
| 24 | mock-cis module dependencies | Not stated in the plan | `mock-cis/pom.xml` has no spring-kafka, `messaging` or `contracts-java` dependency today. The plan needs all three |

## What the plan leaves out (facts)

- **Sources of notifyEmail:** two, the event (required boolean) and the lookup details (optional key). The plan uses only the second (claim 14).
- **Token-endpoint failure:** if the token request to Keycloak or Entra fails, the outcome is not in the plan's classification. The lookup outcomes list only the account-service responses.
- **A wrong `ACCOUNT_SERVICE_INTERNAL_URL` also returns 404.** The plan sends 404 to the DLT after 3 attempts. NIS-47 F3 records the same confusion for the CIS URL.
- **Clerk reasonText in practice:** the portal's ops form sends the canned text, never typed text: `apps/portal/src/ops/queries.ts:40` sends `reasonText: REJECT_REASON_TEXT[code]`. `WorkItem.rejection.reasonText` is described as "Customer-facing; shown on the Status timeline". NIS-50 (gated, Later) is the open contract question on that wording.
- **Spring Kafka defaults:** the default non-retryable exceptions (`ExceptionClassifier.defaultFatalExceptionsList`) skip retries and go straight to the recoverer. The plan does not state how its transient type interacts with them.
- **Holders and deciders not named in the plan:** `PrivacyAllowlistTest` with `allowed-event-properties.txt` (contracts-java; events.md:42) and `RecordSchemaParityTest`. Also NIS-37's planned cis CHECK on reason_code, reason_text and cis_order_number (F4). The reject path writes those columns.
- **Inherited rule with its reason:** a processed_event name is permanent, because renaming it re-applies old events (EventConsumers javadoc).
- **Files several open cards touch** (origin/main board):
  - the cis `V2__` migration and `work_item`: NIS-17 and NIS-37;
  - `services/messaging` (OutboxRelay): NIS-17 and NIS-54 (outbox relay per-row commit, Services);
  - `OneHomeTest`: NIS-17 and NIS-56 (BusinessZone copies, Services);
  - `docker-compose.yml`: NIS-17 and NIS-48 (payment processor as a job, In Progress);
  - FlywaySeedConfig in mock-cis: NIS-55 (seed switch, Services), which the plan does not touch.
