# NIS-25 counsel: Operator (plan mode, 2026-12-06)

Material: NIS-25's plan at 9931083, with the Investigator's corrections taken as fact (subscription is
Pay-As-You-Go with spending limit Off; `rg-upd-dev` holds the tunnel fallback's Service Bus until
2026-12-09; seven providers unregistered; azd 1.40.1 is installed). Prices below are my list-price
memory for eastus2, **not checked against the pricing pages this session**: treat them as +/-30%.

## My read

The Bicep shape is sound and the RBAC derivation from `topics.json` is the right home. The operating
problem is money and blast radius, not design: John's "ok" was given to "free trial credit", and the
subscription is pay-as-you-go with no spending limit. Every dollar past any remaining credit goes to
the card, and a $25 budget only emails, late.

**What it costs while up (estimate, per day):**

| Item | $/day | Billed idle? |
|---|---|---|
| Container Apps, 3 apps x 0.5 vCPU/1 Gi at min 1 | ~3.9 if "active", ~1.2 if "idle" rate | yes. JVM + Kafka polling + App Insights agent will rarely sit under the 0.01 vCPU idle threshold, so expect the active rate. Free grant (180k vCPU-s/month) covers about 2 app-days. |
| Event Hubs Standard, 1 TU | ~0.73 | yes |
| Postgres B1ms + 32 GB | ~0.53 (storage ~0.12 even when stopped) | yes |
| Service Bus Standard | ~0.33 | yes |
| ACR Basic | ~0.17 | yes |
| Log Analytics / App Insights | 0 to 0.5+ (5 GB/month free, then ~$2.30/GB) | ingest-driven; crash loops make it spike |
| Key Vault, Storage (no SFTP), SWA Free, budget, job (manual) | cents | no |

**Total: about $6/day with apps at min 1 (~$180/month); about $2/day with apps at min 0.** The $25
budget is crossed in about four days at full run. Provisioning Sunday and taking it down Tuesday night
is roughly $10-15, inside $25, only if the apps are not burning at min 1 on placeholder images.

## The smallest version that is right (ranked changes, about +40 Bicep lines and one question)

1. **Re-ask the gated step with the corrected premise** before any `azd provision`: "pay-as-you-go,
   card-billed, spending limit off; about $2/day until real images, about $6/day after; down Tuesday
   night." And add a **subscription-scope** $25 budget (one small separate deployment, kept after
   `azd down`), not only the RG one: the RG budget cannot see the `AccountSystem` VM (another RG,
   power state unknown, possibly already spending) or anything left behind after a partial down. Keep
   the RG budget too if wanted; it is free. If we do nothing: the gate is passed on a false premise.
2. **Protect the fallback.** The azd env must not be named `dev` (it would produce `rg-upd-dev`, and
   `azd down` deletes the whole RG, taking the tunnel fallback's namespace two days before it may be
   needed). Name it `demo`, and have `main.bicep` fail on `environmentName == 'dev'` (a `fail()` or an
   assertion in `test-arm.sh`). Same blast radius: when `disableLocalAuth` becomes its own param
   (default true), `infra/dev-servicebus.bicep` must pass `false` in the same PR, or its next deploy
   turns SAS off and breaks local dev and the fallback.
3. **Cost and capacity params, all in one place in `main.bicep`:** `appMinReplicas` default **0**
   (placeholders need nothing running; NIS-30 sets 1 with the real images); `maxReplicas: 1` (caps
   spend, and keeps Postgres B1ms connections at 5+5+4 Hikari plus Flyway and admin, well under its
   ~50); Event Hubs `capacity: 1`, `isAutoInflateEnabled: false`; Log Analytics
   `workspaceCapping.dailyQuotaGb` about 1 (services crash-loop on purpose until NIS-26/34, and a
   crash-looping JVM logs); Key Vault `softDeleteRetentionInDays: 7` stated (default is 90). Add these
   to `test-arm.sh` asserts.

## Evidence: what the placeholder deploy proves, and what it does not

- **Proves**, if the placeholder apps carry their real configuration: each user-assigned identity can
  read its own Key Vault secret (a Key Vault secret reference that cannot resolve fails the revision),
  and the resources exist with the role assignments listed. Read: revision `provisioningState`,
  `runningState` and **replica restart count** (a crash-looping app at min 1 still reads "Running" in
  `az resource list`; that is the absent signal that reads as fine), and `az role assignment list
  --assignee <each principalId>`.
- **Does not prove**: AcrPull (the placeholder comes from MCR), Event Hubs, Service Bus or Blob RBAC,
  JWT, or consumer-group lag. Say so on the card; those are NIS-30's evidence. Role assignments take up
  to about 10 minutes to propagate, so the first real run may 403 once; add `dependsOn` from each app
  to its Key Vault role assignment and accept one re-run of `azd provision`.
- **Who is told on failure:** only the budget email, and actual-cost data lags 8-24 hours, so a 50%
  alert may arrive a day after it is true. The 100% forecast alert is the earlier signal; keep it.
  Make `BUDGET_EMAIL` `@minLength(3)` so an empty value fails the deploy instead of creating a budget
  that emails no one. No app or job alerting: if we do nothing, a failure is seen only when someone
  looks, which is acceptable for a two-day demo.

## Gotchas for the implementer (facts and guesses, labelled)

- **azd env state lives in the worktree's `.azure/`** (env name, subscription, generated passwords).
  `git worktree remove` deletes it. A fresh session on Monday (NIS-30, another worktree) creating the
  env again gets **new generated passwords**: Bicep then overwrites the Key Vault secrets while the
  database roles from NIS-34 keep the old ones, and every service fails its DB login. Smallest fix: Key
  Vault is the one home of the service passwords, and NIS-34's bootstrap sets each role's password
  from Key Vault on every run (idempotent `ALTER ROLE`). A seam line to NIS-34, not code here. Until
  then, run azd from one stable checkout and record which.
- **Register the seven providers first** (`az provider register`, free). Whether ARM auto-registers
  on deployment is unchecked; a mid-deploy failure costs a 20-minute retry.
- **Rehearse `azd down --purge` then provision again on Sunday, not Monday.** Expect provision about
  15-25 minutes (Postgres the longest) and down about 10-20 (guess). Same `uniqueString` names come
  back, so the Key Vault must be purged and Event Hubs/Service Bus namespace names may be held briefly
  after delete (guess). After down, check `az consumption budget list` and `az group list`: I am not
  sure an RG-scope budget is removed with the RG.
- **Budget `startDate`** must be the first of the current month (a `utcNow('yyyy-MM-01')` param
  default). A redeploy in January may reject a changed start date (guess); irrelevant before 12-08.
- **Event Hubs Standard allows 10 hubs per namespace** (from memory): six fits; a seventh topic plus
  its DLT would not.
- **Postgres stop** (architecture section 4 says "stopped when idle"): the plan omits it. Stopping saves
  only about $0.40/day and makes the min-1 apps crash-loop into Log Analytics; stop it only when the
  apps are at 0, or not at all before Tuesday.
- **Rollback** is re-provisioning the previous commit; only Postgres seed data is lost on down, which
  is fine. The same image locally and in Azure holds if compose builds `services/Dockerfile` with the
  same `MODULE` arg (Platform's to confirm).

## Slope verdict

Clean on structure; the slope is cost, and it is linear in hours up. The three changes add no
mechanism beyond params and two asserts, and change 1 replaces a premise rather than adding a rule.

## Recommendation

Proceed with the plan as designed, with changes 1-3, and the gated question to John restated with the
real billing premise and the per-day figures before the first `azd provision`.

## What would change my mind

- John confirms remaining credit in Cost Management > Credits that covers about $50: then change 1
  shrinks to the restated question, and the subscription budget becomes optional.
- A measured Container Apps bill at the idle rate (Kafka consumers under the threshold) would make
  min 1 from day one cheap enough to drop the min-0 param.
- The fallback no longer needing `rg-upd-dev` (NIS-33's namespace deleted early) removes the
  name guard's reason, though not the `disableLocalAuth: false` pass-through.
