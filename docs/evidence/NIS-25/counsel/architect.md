# NIS-25 counsel: Architect (2026-12-06 00:20 EST)

Material: the NIS-25 plan at 9931083; Investigator's facts (taken as corrected); architecture.md, ADR-002/005/006, lanes.md, account-service and payment-processor yml.

## Read

The infrastructure shape is right, and it matches architecture §4 row for row. Hand-written modules, `topics.json` loaded by `loadJsonContent` as the one home for hubs and Send/Receive rights, reusing `servicebus.bicep`, names and endpoints as the only outputs: all good factoring. The weakness is not in the Bicep. **Three decisions the services must code to are made inside an infra plan, with no written seam:**

1. **Event Hubs is Entra-only (`disableLocalAuth`) and Kafka uses OAUTHBEARER.** This puts a new library on the classpath of four services in two lanes. ADR-002 says "Spring Kafka only; bootstrap and SASL from configuration". The SASL settings can stay config-only (the account-service yml line 19-20 already routes them through `SPRING_KAFKA_PROPERTIES_*`), but the callback handler class has to come from a jar. That departs from ADR-002, so it needs an ADR, not a line on a card.
2. **Postgres logs in with a password from Key Vault.** NIS-34 AC #3 still leaves this open, and NIS-16 asked to be told first (Investigator rows 17-18).
3. **Mock CIS and account-service get external ingress.** NIS-27:44 and NIS-17 AC #5 record account-service `/internal/**` as "internal ingress only". On APIM Consumption, both apps must be external. The real guard is then the audience check (§5), not the network. The plan corrects the Mock CIS record but silently contradicts the account-service one.

**Challenging the frame.** I tried three alternatives:
- (a) SAS instead of Entra for Kafka. It fails: one Kafka SASL password cannot hold rights to two hubs scoped per hub, and a namespace-wide policy breaks never-exempt 2/4 (NIS-14).
- (b) A namespace per producer. Absurd on cost.
- (c) Leave auth modes to each consuming card. That is how the open questions on NIS-26 and NIS-34 came about.

So the frame "managed identity, per-entity RBAC" holds. What does not hold is the frame "infra card, services adapt later". **Auth mode per dependency is a seam fact with no home.** It lives in pieces: the NIS-25 plan, NIS-26 open notes, NIS-34 AC #3, NIS-33/NIS-18 env-name notes and NIS-20's (a)-(f). By what-already-knows-this §3, one concern ("how service X authenticates to dependency Y in Azure") is held or decided in 4+ places, with a SCATTERED signal (notes across five cards, two lanes). Grade: **MAJOR**, so encapsulate it now. It is cheap.

## Smallest version that is right

Keep the plan, plus about 60 doc lines and a few Bicep lines:

- **An "Azure auth" column or table in architecture.md §4, written in this PR.** One row per dependency:
  - Event Hubs: Entra OAUTHBEARER, per-hub roles from `topics.json`.
  - Service Bus: Entra, scoped to the queue.
  - Blob: Entra, scoped to the containers.
  - Postgres: password via a Key Vault secret reference (per ADR-005 login).
  - Internal tokens: decided by NIS-26.
  - ACR: AcrPull per identity.

  Also state there that both apps have external ingress on APIM Consumption, and that `/internal/**` is guarded by audience (§5), never by network position. NIS-27's and NIS-17's records then point here. CLAUDE.md already requires the architecture doc to change in the same PR.
- **ADR-009 (short): "Azure data planes are Entra-only, per-entity RBAC".** Kafka uses OAUTHBEARER through the Azure callback jar, with the SASL properties still from env, which amends ADR-002's "Spring Kafka only". Postgres stays on passwords in Key Vault for the demo (Entra for Postgres would need a JDBC plugin in three services; record it as a gap). That closes NIS-34's open choice. Say so on NIS-34 and tell Services (NIS-16's ask).
- **The Services seam card adds the jar once, in `services/messaging/`** (the shared Kafka plumbing that account-service and payment-processor already use; NIS-17/18 would inherit it), not in four poms. Bicep sets the `SPRING_KAFKA_PROPERTIES_*` values in one shared env block for every Kafka app.
- **One home in Bicep, too:**
  - Key the identities by the exact `topics.json` service names, and have `test-arm.sh` assert that every producer and consumer has an identity.
  - Put the built-in role GUIDs in one variable file, not in each module.
  - Give each app's env one param object, so adding NIS-17/18 names later is one edit. Wire only names that exist in a yml on main. Invent none for mock-cis Kafka or notification-worker (Investigator row 16).
  - Set `AZURE_CLIENT_ID` on every app, not only the job: the Kafka callback and any `DefaultAzureCredential` need it for a user-assigned identity.
- **ADR-006 survival, the RG name.** `rg-upd-<env>` with an env called `dev` is `rg-upd-dev`, the NIS-33 namespace the tunnel fallback needs until 12-09 (Investigator row 3). `azd down` would delete it. Name the RG so it cannot collide (`rg-upd-azd-<env>`, or the env fixed as `demo`, stated in azure.yaml). This is one line, and it protects the fallback ADR-006 relies on.
- **The Service Bus param split.** `dev-servicebus.bicep` must pass `disableLocalAuth: false` explicitly in the same PR, or its next deploy breaks the SAS the dev stack runs on (row 14). Tell the NIS-17 holder, who is asking for a Listen rule in the same file.
- **One home for the infra guards.** CI already runs `tools/dev/test-servicebus.sh` over all of `infra/`. Ask Platform to have its CI step also call `infra/tests/test-arm.sh` (one line, Platform's path), rather than leaving a second guard set that only runs by hand.

Rough size: Bicep is unchanged at about 600-800 lines; docs add about 60; the seam card (Services) is about 20 lines plus a test.

## Slope

The card adds the second copy of the env wiring (priced, MINOR, unavoidable) and, today, a fifth place that decides auth modes. With the §4 table and ADR-009 it removes that scatter instead: NIS-26, NIS-34 and the Services seam card all build from one row. A senior developer racing to Monday would still write the table, because it is what stops three lanes guessing on Sunday night.

## Recommendation

Approve the plan with these changes, ranked:

1. The §4 auth table plus the ingress statement, and ADR-009, both in this PR. The Kafka seam card points at them.
2. A collision-proof RG name, and an explicit `disableLocalAuth: false` in `dev-servicebus.bicep`.
3. Identities keyed by the `topics.json` names, with a test; `AZURE_CLIENT_ID` on every app; no invented env names.

This replaces nothing in the shared rules. It removes four scattered records by giving them one home.

## What would change my mind

- If NIS-26 settles internal tokens on Key Vault client secrets, the table still holds; only one row changes.
- If the Operator finds that Event Hubs Kafka OAUTHBEARER with a user-assigned identity cannot work from Container Apps by Monday, the frame falls back to SAS. That reopens never-exempt 2/4 and would need John's call, not a quiet downgrade.
- If John prefers to drop the ADR and carry the decision in architecture §4 alone, I accept that, provided ADR-002's "Spring Kafka only" line is amended in the same PR.
