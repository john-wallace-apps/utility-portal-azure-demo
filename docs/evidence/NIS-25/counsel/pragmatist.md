# NIS-25 counsel: Pragmatist (plan mode, 2026-12-06)

Material: the NIS-25 plan at 9931083, read against the Investigator's report, whose corrections I take as fact.

## Read

The scope is right. Every resource on the list is needed by a card after this one (NIS-26, 27, 28, 29, 34), and placeholder images keep the card off the services' code. The changed AC #1 ("azd provision", with the full `azd up` left to NIS-30) is honest, and I support it. Three things worry me more than the line count. Two of the plan's premises are wrong. The Kafka seam is the real critical path to Monday. And the plan quietly makes decisions that belong to other cards.

## Before anything is provisioned (premise fixes, a few lines each)

1. **The azd env must not be named `dev`.** `rg-upd-<env>` would be `rg-upd-dev`. That group already holds NIS-33's Service Bus namespace, which the tunnel fallback needs until 2026-12-09, and `azd down` deletes the whole group. Name the env `demo` (or anything else). It costs one line. If we do nothing, the AC #1 down cycle deletes the ADR-006 fallback.
2. **Re-ask John: this is not trial credit.** The subscription is Pay-As-You-Go with the spending limit off, so his "ok" answered a false premise. That makes this a gated step again. My rough guess, not checked against the pricing pages: Event Hubs Standard plus three always-on Container Apps run about $1-2 a day, and Postgres B1ms, Service Bus Standard and ACR Basic about $1 a day together. So roughly $10-20 from now to Tuesday, if `azd down` runs after the demo. Put the teardown date in the plan. The RG-scoped budget will not see the VM in `AccountSystem`.
3. **Splitting `disableLocalAuth`:** `dev-servicebus.bicep` must pass `false` in the same PR. Otherwise the next dev redeploy turns off the SAS that the dev namespace depends on. One line.

## The schedule risk is outside this card

The Kafka OAUTHBEARER seam (Conflict 1) is what decides Monday, not the Bicep. Without it, nothing on Azure talks to Event Hubs and the move flow stops at SENT_TO_BILLING. No service pom has a spring-cloud-azure dependency yet. I checked the alternative, per-hub SAS. It cannot express "Send on my DLTs" for a consumer of two hubs without a namespace-wide Send right, which never-exempt 2/4 rules out. So managed identity is the only way, and the plan is right. **File the seam card today, not "proposed"**: Services, about S (a dependency plus yml in four modules), with a line on a Data card for the processor. Its deadline is Monday noon. If it slips, the 6 PM decision falls back to the tunnel.

## Smallest right version, and size

Build as planned, minus these, each with its cost of doing nothing:
- **Deployer-IP firewall rule:** NIS-34 adds it when it needs it. If we do nothing: NIS-34 adds one 5-line rule.
- **Key Vault slots or env for client secrets** (`CIS_CLIENT_SECRET`, `ACCOUNT_INTERNAL_CLIENT_SECRET`): these are NIS-26's, and the token source is still open there. If we do nothing: they stay empty params until NIS-26, as the plan already does for JWT_*.
- **Env names not yet on main** (mock-cis Kafka and account-service settings from NIS-17; all of notification-worker's from NIS-18): do not invent them. Hold each app's env in one array, so the card that creates a name adds one line. If we do nothing: those apps fail fast on Azure until the name is wired, which NIS-30 catches.
- **Postgres password auth:** keep it (it is the smallest), but write it down as this card's decision and tell NIS-34 and Services, since NIS-34 still has the question open. Not a deferral. A silent overlap is what we avoid.
- **Ingress:** one question to John covering *both* mock-cis and account-service. Option (a) is external ingress with JWT audience checks. account-service has the same "internal only" record (NIS-17 AC #5, NIS-27). The same APIM Consumption fact forces the same answer, so one decision, recorded once, updates both notes.

Do **not** trim: the test-arm.sh guards (no secret output, per-hub Send matching topics.json, Key Vault access per secret, no Owner/Contributor) and the delete-the-guard proofs. These are never-exempt 1/2/4. Run the down/re-provision cycle **once**, as soon as the first provision is green and before NIS-26/27 attach to it. It is the only rehearsal for the Key Vault name collision, so it is worth about 40 minutes.

**Size.** "Bicep about 600-800" is low. The container-apps module (four workloads, their env and Key Vault references) is about 250-350 lines alone. The topics.json derivation in Bicep (nested lambdas, guid names) is about 80-120. test-arm.sh is about 150-250. My honest estimate is about 900-1,300 code lines in total, so the top of L, perhaps a little over. The re-plan trigger at about 2,000 is consistent with the 2x gate; keep it. Where it grows: env wiring churn while NIS-17/18 rename things. If the derivation passes about 60 lines, type the 15 or so assignments by hand and let the test check them against topics.json. The test is the guard, not the derivation.

**Calendar.** Building this on Sunday for a Monday card is right, and it should be provisioned by Monday morning so NIS-34/26/27 run before 6 PM. Leave time for provider registration: seven providers are NotRegistered, and doing it up front avoids a slow first failure. azd is already installed, so drop the prerequisite line.

## Slope verdict

The breadth is acceptable: every resource has a consumer. The slope to watch is the card absorbing decisions owned elsewhere (NIS-26's token source, NIS-34's login method, NIS-17/18's env names). Pull those back to their owners.

## Recommendation (ranked, at most three)

1. Rename the azd env from `dev`, pass `false` in dev-servicebus, and re-ask John with the PAYG fact, a cost guess and a teardown date, all before any `azd provision`.
2. File the Kafka OAUTHBEARER seam card today, due Monday noon.
3. Hand back what other cards own: no client-secret slots, no invented env names, no deployer-IP rule. Record password auth as decided here. Ask one ingress question covering both apps.

**What would change my mind:** if John's credit balance turns out to cover it (Cost Management shows credits), item 2 of the premise fixes shrinks to a note. If Services says OAUTHBEARER is more than an S, I would raise it with John now rather than at 6 PM Monday.
