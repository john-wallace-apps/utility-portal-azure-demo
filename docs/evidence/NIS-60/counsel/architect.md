# NIS-60 counsel: Architect

Plan read at dfb30c4. I used the Investigator's corrections (12:27 EST) as fact, and checked these myself on 2026-12-06: `services/messaging` (4 classes, no auto-configuration, "plain beans a service wires itself"), ADR-009 and `infra/modules/apps.bicep` on `origin/NIS-25-azure-iac`, `docs/process/lanes.md`, and the services' application.yml files. No main code builds its own Kafka client or factory, so Boot's `spring.kafka.properties.*` reaches every producer, consumer, admin client and the dead-letter template.

## Read

- **Seam and ADR fit.** The change follows ADR-009's Kafka bullet exactly: OAUTHBEARER from the user-assigned identity, once, in messaging, configured from env, so the local stack is unchanged. It needs no new ADR. The only seam is the env names it agrees with Deploy. That seam is not a ratified contract under `docs/contracts/`, and it does not need to be one. But it does need a single home, and the plan gives it three: this card's note, NIS-25's note, and the Bicep. Only the Bicep is real; the two card notes are copies.
- **Azure survival.** Good. There are no literals, the scope comes from `bootstrap.servers`, and the identity comes from `AZURE_CLIENT_ID`. Two defects sit on the Deploy side of the seam, and this card should flag them:
  1. mock-cis gets no `KAFKA_BOOTSTRAP_SERVERS` in apps.bicep (Investigator #11). Its yml has no default for it, so it fails at start on Azure.
  2. The header of apps.bicep says "env names are only those in each service's application.yml". The four `SPRING_KAFKA_PROPERTIES_*` names bind by relaxed binding, so no yml holds them. As written, the plan breaks Bicep's own rule. Deploy should amend that line, not work around it.
- **Lane.** The work is in services/messaging plus docs, which is Services' lane. The Bicep is Deploy's. payment-processor's pom and yml are Data's. That is correct.

## Challenging the frame

1. **Option C: an EnvironmentPostProcessor keyed on the servicebus host.** Deploy would need no new env names. Rejected: it is auto-configuration, which the messaging pom rules out on purpose, and it switches on by hostname out of sight. That is the same objection the plan raises against the Spring Cloud Azure starter (option A).
2. **Option D: put the four keys in each service's yml with `${…:default}` placeholders.** That would satisfy the Bicep header rule. Rejected: it copies the fact into 3 ymls (4 after NIS-18), and an empty `sasl.jaas.config` default is not a safe no-op.
3. **A second token holder.** `ServiceTokens` (service-security) uses a client-secret grant for `/internal` HTTP; BlobInbox and this handler use DefaultAzureCredential. These are two different concerns: data-plane sign-in, where ADR-009 is the one home, and API calls, which NIS-26 owns. The DefaultAzureCredential holders are one-line builds with no shared logic. Grade: CLEAN.

**The frame holds for option B**, the explicit handler switched on by env. The fault is in where its settings live, not in the design.

**Grade (§3).** forest.py is not wired into this repo (Investigator), so the measured half is unavailable, and the plan's "run forest.py" step cannot run as written. By judgement, the concern "Kafka sign-in settings in Azure" has three per-workload copies in Bicep, four with NIS-18, scattered across apps: **MINOR**. Fix it in this card through the seam (recommendation 1). Drop the forest step from the plan, or say it ran from dev-practices' copy.

## Recommendations (ranked)

1. **Write the env block once in Bicep.** Ask Deploy (NIS-25) for one `kafka` var in apps.bicep: `KAFKA_BOOTSTRAP_SERVERS` plus the four SASL entries, concatenated into each Kafka workload (account-service, mock-cis, the payment-processor job, and notification-worker when NIS-18 lands). This fixes the mock-cis gap by construction. Then the two cards name the var instead of copying the values, and Deploy amends the header rule. Cost: about 10 Bicep lines on Deploy's side and one message. If we do nothing: mock-cis crash-loops at NIS-30, and every new Kafka app copies five lines and can miss one.
2. **Pin the class name in a test.** In the slice test, write the handler as the literal string Bicep holds (`com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler`), not `X.class.getName()`. A rename or package move then fails a test, instead of failing silently in Azure. Name that string's two homes in a comment. Cost: none. This replaces the plan's "renaming means a Bicep edit" note, which leaves the risk to memory.
3. **Keep the azure-identity version in one place.** Put the azure-identity and azure-core-http-jdk-httpclient versions, with the netty exclusion, in `services/pom.xml` `<dependencyManagement>` (a shared file), and declare them in messaging without a version. Tell Data that payment-processor can drop its own versions when convenient. Cost: about 15 lines. This replaces the plan's accepted "if versions drift, Maven picks the nearest", which is a second holder of one fact on a path where version drift already shipped two Netty lines (NIS-52). Smaller fallback if the shared pom is contended (NIS-22 is editing messaging's pom): a comment in each pom naming the other.

Minor items for the builder, not changes to the plan:
- payment-processor's yml lacks the `SPRING_KAFKA_PROPERTIES_*` comment the other two have (Investigator #5). It is Data's file, so tell Data rather than edit it.
- `principalName()` is unspecified (Investigator #15). Use the client id or a fixed label, never the token.

**Size.** Recommendations 2 and 3 add about 20 lines, so the work stays in the M band. Recommendation 1 is Deploy's lines.

**Slope.** It removes more than it adds: five copies of the settings become one var, and two version copies become one. A senior developer racing to Monday would make the same choices, because recommendation 1 also fixes a start-up failure on the critical path.

**What would change my mind.**
- If Deploy has already merged NIS-25 (PR #31) and a Bicep edit costs a new card before Monday, I would accept per-app lines for now, provided mock-cis's line is added, and card recommendation 1.
- If NIS-22's open edit to messaging/pom.xml would make recommendation 3 a merge fight today, I would take the comment fallback.
