---
id: NIS-60
title: >-
  Kafka to Event Hubs with managed identity (OAUTHBEARER), once in
  services/messaging
status: In Progress
assignee:
  - services
created_date: '2026-12-06 05:34'
updated_date: '2026-12-06 17:53'
labels:
  - mon
  - seam
dependencies: []
priority: high
ordinal: 6500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30 (Azure end to end). Due Monday 2026-12-07 noon.
Lane: Services (seam with Deploy; Data's payment-processor gets it through the shared module). Risk flag: flagged (auth to the event stream, never-exempt 2/4). Counsel: per docs/process/counsel.md (a seam).

Created by Deploy (nisource-interview-a4) from NIS-25's counsel, on John's word (2026-12-06: "4. yes" to "create the Services card for managed-identity sign-in to Event Hubs, due Monday noon").

Why: in Azure, Event Hubs accepts Entra sign-in only (`disableLocalAuth: true`). Send rights are granted per hub to each service's user-assigned managed identity: only payment-processor may Send on payments, only account-service on service-requests, only mock-cis on service-request-results; consumers Send only on their topics' `.dlt`. Shared-access keys can't express that: one Kafka password can't carry rights to two hubs without a namespace-wide key, which reopens the hole NIS-14's counsel closed. If we do nothing: no service connects to Event Hubs on Azure, and the move flow stops at SENT_TO_BILLING.

What: Kafka SASL OAUTHBEARER with an Entra token from the managed identity, added ONCE in `services/messaging`, so account-service, payment-processor, mock-cis and notification-worker all get it. Candidate: Spring Cloud Azure's Kafka support (spring-cloud-azure-starter auto-configures OAUTHBEARER for `*.servicebus.windows.net:9093`), or azure-identity plus a small `AuthenticateCallbackHandler`. Verify against Spring Boot 3.x and the services' Kafka client version.

The Azure side (NIS-25 sets these on every app): `KAFKA_BOOTSTRAP_SERVERS=<namespace>.servicebus.windows.net:9093` and `AZURE_CLIENT_ID=<the app's user-assigned identity client id>`. Every other Kafka security setting comes from env (`SPRING_KAFKA_PROPERTIES_*`), never a literal, so the local stack (plain Kafka, no SASL) is unchanged. If your design needs more env names, write them on this card and NIS-25's; Deploy wires them.

ADR-009 (written in NIS-25's PR) records the decision and amends ADR-002's "Spring Kafka only" line.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Local stack unchanged: with no SASL env, services connect to compose Kafka as today (existing tests green)
- [ ] #2 With the Azure env set, a service authenticates to Event Hubs over OAUTHBEARER using DefaultAzureCredential/managed identity (AZURE_CLIENT_ID); no connection string or SAS key anywhere
- [ ] #3 Added once in services/messaging; account-service and payment-processor pick it up with no per-service security code; mock-cis and notification-worker inherit it when they depend on messaging
- [ ] #4 The env names it needs are recorded on this card and on NIS-25
- [ ] #5 Evidence on Azure is NIS-30's (consumer-group lag, an event round trip); this card proves the configuration path with a unit or slice test
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Scope.** Add one Kafka SASL OAUTHBEARER login callback handler in services/messaging. It takes an Entra token from DefaultAzureCredential, which picks up the user-assigned managed identity through AZURE_CLIENT_ID. In Azure it is switched on purely by env (SPRING_KAFKA_PROPERTIES_*). With no such env, nothing changes and local Kafka runs as today. Done means:
- a unit test proves the handler (scope, token mapping, refusals);
- a Spring slice test proves the env reaches the producer, consumer and admin configs, and so the DLT recoverer's KafkaTemplate;
- with no env, none of it is set;
- the four env names are on this card and NIS-25's.

**Goal it serves.** Monday's Azure end to end, NIS-30: the move flow past SENT_TO_BILLING on Event Hubs. ADR-009's Kafka line.

**Approach.**
- `services/messaging/.../EntraOAuthBearerLoginCallbackHandler.java` implements Kafka's `AuthenticateCallbackHandler`.
  - `configure()` requires mechanism OAUTHBEARER. It derives the token scope `https://<host>/.default` from the single `bootstrap.servers` host (Microsoft's documented pattern for Event Hubs Kafka). It refuses anything but exactly one host, and a host that is not `*.servicebus.windows.net`, so a token is never minted for another audience.
  - `handle()` answers `OAuthBearerTokenCallback` with `credential.getTokenSync(scope)`, mapped to an `OAuthBearerToken`: value, expiry as lifetimeMs, scope, start time. Any other callback throws `UnsupportedCallbackException`.
  - The credential is `DefaultAzureCredentialBuilder().build()`, as BlobInbox does. A package-private constructor takes a `TokenCredential` for tests.
  - Kafka's own refresh thread renews the token before it expires.
- `messaging/pom.xml` adds azure-identity 1.19.0 excluding azure-core-http-netty, plus azure-core-http-jdk-httpclient 1.3.0. These are payment-processor's exact versions and exclusion (NIS-52); payment-processor's own copies stay. Netty count in each app.jar stays 0.
- Env names, set by Deploy on every Kafka app in NIS-25's shared env block:
  - `SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL`
  - `SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER`
  - `SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG=org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;` (no secret: just the module)
  - `SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler`
  - plus the existing `KAFKA_BOOTSTRAP_SERVERS` and `AZURE_CLIENT_ID`.
- Docs:
  - services/messaging's pom comment;
  - architecture.md's Kafka line, if it names the auth;
  - a short "Kafka in Azure" paragraph in docs/knowledge-base.md (off the end of the file), and a journal entry (off the end of the file).

**Options considered.**
- (A) Spring Cloud Azure Kafka starter: auto-configures OAUTHBEARER for servicebus hosts. It brings a large auto-config tree and its own BOM against Boot 3.5.16, pulls azure-core-http-netty unless excluded (the NIS-52 trap again), and switches on by itself from the hostname, which is harder to see.
- (B) Chosen: azure-identity plus one small callback, switched on by env. One class, explicit, the same library payment-processor already ships, and Microsoft's documented sample shape.
- (C) An EnvironmentPostProcessor that sets the four properties itself when the bootstrap host is servicebus. Fewer env names for Deploy, but hidden behaviour. The card says the settings come from env.

**Reversibility.** Fully reversible: no persisted format and no contract. The env names are a small seam with Deploy, recorded on both cards. The class name sits in an env value, so renaming the class later means a Bicep edit.

**What already knows this.**
- ADR-009 (Kafka OAUTHBEARER from the user-assigned identity, once in messaging): this card implements it and decides nothing new.
- The bootstrap host is held by NIS-25's eventhubs.bicep output (`<ns>.servicebus.windows.net:9093`). The scope is derived from it, never a second copy.
- The services' application.yml comments already say auth comes through `SPRING_KAFKA_PROPERTIES_*`.
- The credential choice is shared with BlobInbox (DefaultAzureCredential plus AZURE_CLIENT_ID).
- The env names get one home: this card's note, mirrored on NIS-25 as Deploy asked.

**Forest signals and grade.** Run forest.py over services/messaging and services/*/application.yml before code; result in the counsel note.

**Debt.**
- Adds azure-identity to account-service and mock-cis images, a few MB.
- Removes none.
- No second holder: payment-processor keeps its direct azure-identity because BlobInbox uses it, at the same version. If versions drift, Maven picks the nearest, i.e. payment-processor's own, which is acceptable. Noted.

**NOT DOING.**
- Proving it on Azure: NIS-30 owns consumer lag and the round trip (AC5).
  - If we do nothing here: the first real sign-in is at NIS-30.
  - Mitigation, optional, read-only, no Azure resource created: if NIS-25's namespace exists, drive one produce from my laptop with my az CLI identity. A SASL authentication success followed by an authorization error (no Data Sender role) proves the token path. A green "it connected" would need a role on me, which I will not add.
- Event Hubs idempotent-producer support (`enable.idempotence: true` in all three yml).
  - If we do nothing: NIS-30 may hit an UNSUPPORTED error on its first produce.
  - I will check Microsoft's docs during the build and note the answer on NIS-30.
- notification-worker: inherits it once NIS-18 depends on messaging.
  - If we do nothing: nothing, NIS-18 is next in this lane.
- Topic creation on Event Hubs: Bicep makes the hubs, and no app declares NewTopic.

**The way out.** None: nothing is refused to a user. A misconfigured handler fails the Kafka client at start with a message naming the setting, and logs no token.

**Other handlers on the same event.** None: no input handling.

**Conflicts with principles.**
- "Azure hands-on is goal one" is served directly.
- "Same image locally and in Azure" holds: env only.
- ADR-002's "Spring Kafka only" is already amended by ADR-009 (NIS-25's PR #31, open). This card cites ADR-009 and does not rewrite ADR-002. If PR #31 has not merged when this merges, the citation points at a doc not yet on main; I'll note it on the PR.

**For the implementer.**
- Never-exempt 1: no token, client secret or connection string in code, logs, test fixtures or exception messages. Error messages name settings, never token values.
- Never-exempt 2/4: the scope is bound to the bootstrap host and refuses non-servicebus hosts. Rights stay per hub in Bicep (ADR-009); this card adds no namespace-wide anything.
- Same image: no literal host, scope or client id. Everything comes from bootstrap.servers and AZURE_CLIENT_ID.
- Netty: 0 netty jars in every app.jar (`unzip -l … | grep -c BOOT-INF/lib/netty`).
- Stay in the lane: services/messaging plus docs. The env wiring in Bicep is Deploy's (NIS-25). Platform's NIS-22 edits messaging/pom.xml (an opentelemetry-api dependency): a one-hunk neighbour, and I tell Platform. No change to OutboxRelay or the Dockerfile.

**Tests (flagged).**
- Unit, with a fake TokenCredential:
  - scope from host;
  - expiry mapped;
  - two hosts refused;
  - non-servicebus host refused;
  - non-OAUTHBEARER mechanism refused;
  - unknown callback refused;
  - credential failure surfaces as an error with no token text.
- Slice: an ApplicationContextRunner with KafkaAutoConfiguration and the four properties given in env-var form (through a SystemEnvironmentPropertySource, so relaxed binding is proven, not assumed). Asserts:
  - producer, consumer and admin config each carry the SASL keys;
  - the KafkaTemplate's producer factory, the one DeadLetters uses, carries them;
  - with no env, none are present (AC1).
- Plus the existing account-service, mock-cis and payment-processor suites stay green.
- Guard proofs: delete the host check and watch the refusal test fail; delete the mechanism check, likewise; drop the scope derivation for a constant and watch the scope test fail.

**Size band.** S to M; planned M (101-300 code, with the pom counted). Re-plan trigger: about 600 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:53 (Data, from NIS-52): payment-processor keeps Netty out of its image by excluding com.azure:azure-core-http-netty from azure-storage-blob and azure-identity, and using azure-core-http-jdk-httpclient (Netty 4.2 under Boot's 4.1 pins shipped both lines). If this card adds an Azure SDK artifact to payment-processor (or services/messaging, which it uses), exclude azure-core-http-netty there too, and check that `unzip -l services/payment-processor/target/app.jar | grep -c BOOT-INF/lib/netty` stays 0.

2026-12-06 12:18 ET (Services, nisource-interview-60): moved to the top of the Services queue (ordinal 6500, above NIS-18) on John's "yes" to "Wrap up now? The fresh agent takes NIS-60 ... it should jump NIS-18 in the queue". Next: the fresh Services agent takes it.

## Senior Counsel — plan (2026-12-06 12:45 ET)
Plan read at dfb30c4. Reports: docs/evidence/NIS-60/counsel/*.md (ride in the PR).

**Seats:**
- Investigator first.
- The core four: User advocate, Risk, Architect, Pragmatist.
- Operator: Azure deploy configuration (env wired by NIS-25's Bicep).
- Compliance and security: tokens, managed identity.

**Facts (Investigator) that changed things:**
- mock-cis has no KAFKA_BOOTSTRAP_SERVERS in apps.bicep (PR #31), and its yml has no default, so it would fail at start on Azure. Told Deploy; Deploy confirmed and wires it in NIS-30, recorded on NIS-30 and NIS-25.
- OAuthBearerToken also needs principalName(). kafka-clients only has an internal implementation, so the card writes its own token class.
- apps.bicep's header limits env names to those in a service's yml. Deploy (12:3x): "don't add them to the ymls. Relaxed binding is fine". Deploy widens the header rule.
- forest.py is not adopted in this repo: the step is dropped. Grade by judgement: MINOR (Architect).
- ADR-009 is only on PR #31's branch.

**Agreement (all seats):** go with option B (azure-identity plus one callback, switched on by env). The slope is flat; it stays in the M band. Rights stay in Bicep's per-hub roles. The host check is defence for the token (it keeps a bearer token off other brokers), not an authorization guard.

**Splits:**
- Where the Kafka env lives in Bicep. Architect and Operator: one `kafka` var applied to the Kafka workloads. Pragmatist: Deploy's choice. Deploy's lane: recommended to Deploy, not decided here.
- Laptop probe:
  - User advocate: make it the default, to move the first real sign-in to Sunday.
  - Risk: read-only only (AdminClient describeCluster, never a send), logs at INFO, `grep -c eyJ` on evidence = 0.
  - Pragmatist: only if cheap.
  - VALUE, John decides: it uses his az CLI identity against the live namespace.

**Adopted into the plan, ranked:**
1. A plain token class whose toString() omits the value (Risk, never-exempt 1), tested and guard-proven.
2. principalName() is AZURE_CLIENT_ID, or the constant "managed-identity" when it is unset. Never decode the JWT (Risk, Security).
3. configure() refuses any security.protocol other than SASL_SSL (Security).
4. Strict host check: lower-case, strip any `SASL_SSL://` prefix and the port, require endsWith(".servicebus.windows.net"). Tests: x.servicebus.windows.net.evil.example and evilservicebus.windows.net refused; upper-case accepted (Security, Risk).
5. Logs: INFO "scope <scope>" at configure, and "token acquired, expires <t>" per token. No token text (Operator).
6. `spring.kafka.listener.auth-exception-retry-interval: 30s` in account-service's and mock-cis's yml, so a listener that starts before its role assignment applies retries instead of stopping for good. In the yml, so no new env name (Operator).
7. The slice test sets the handler as the literal string Bicep holds, and asserts config maps only, never createProducer, which would build a real credential (Architect, Risk).
8. azure-identity, jdk-httpclient and the netty exclusion managed once in services/pom.xml <dependencyManagement> (Architect; services/pom.xml is shared). Data told it can drop its own versions in payment-processor.
9. Settle Event Hubs idempotent-producer support during the build from Microsoft's docs. If unsupported, an override env name goes on NIS-60 and NIS-30 (all seats).
10. KB paragraph with a 2-3 line demo talk track (User advocate).

**Dropped:**
- "One parameterised check" (Pragmatist): style, the reviewer's call.
- Telling Data about payment-processor's missing yml comment (Architect): cosmetic, folded into the Data message in item 8.

**Mechanism:** none needed. The env-handoff gap (mock-cis) came from cards landing out of order, and Deploy's NIS-30 owns the sweep.

changed: 10 plan items above (≈+25 code lines, still M).
became: final env names for Deploy are the four SPRING_KAFKA_PROPERTIES_* in the plan, plus KAFKA_BOOTSTRAP_SERVERS and AZURE_CLIENT_ID (confirmed after the build's binding test).
counsel paid: yes. Found a start-up failure on Azure (mock-cis bootstrap), a token-in-toString trap and a stuck-listener trap, before code.

2026-12-06 12:53 ET (Services, nisource-interview-bb): built; PR #41 at 5e78e1d. Size M: 170 code / 41 comment / 260 test. Suites green (account 100, mock-cis 78, payment 68, messaging 22); 7 guards proven (docs/evidence/NIS-60/guard-proofs.md); drive in docs/evidence/NIS-60/drive.md. No Event Hubs namespace exists yet, so no live probe. Next: review round 1.
Final env names for every Kafka app in Azure (account-service, mock-cis, the payment-processor job; notification-worker after NIS-18). None is a secret; plain { name, value } entries:
KAFKA_BOOTSTRAP_SERVERS=<ns>.servicebus.windows.net:9093
AZURE_CLIENT_ID=<the app's user-assigned identity client id>
SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL
SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER
SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG=org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;
SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler
Bound by Spring's relaxed binding, not written in any yml (Deploy agreed 2026-12-06, widening apps.bicep's header rule). Counsel recommends one shared `kafka` var in apps.bicep applied to the Kafka workloads (Deploy's call). Idempotent producer: supported by Event Hubs per Microsoft's docs, so no override env. NIS-30 evidence to read: each app logs "Event Hubs sign-in by managed identity: scope ..., identity <client id>" at start and "Event Hubs token acquired, expires ..." per token.
<!-- SECTION:NOTES:END -->
