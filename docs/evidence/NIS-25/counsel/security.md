# NIS-25 counsel: Compliance and security (plan at 9931083; 2026-12-06 00:20 EST)

## My read

The identity design is sound and better than most demo infra. Event Hubs and Service Bus are Entra-only,
Send rights are per hub and come from `topics.json`, Key Vault access is per secret, ACR admin is off, shared
key is off on Storage, and no output holds a secret. I agree that per-hub Send forces managed identity for
Kafka. A Kafka client sends one SASL credential per connection, so the SAS route would need a namespace-wide
key, which is the hole NIS-14 closed (never-exempt 2/4). Three things in the plan are not yet right for my
seat. One will break CI as written. One is a decision about exposure that has to be written down honestly.
One is about how evidence is handled.

## Findings, ranked (at most three changes)

1. **Exposure: record what option (a) really exposes, and settle the conflicting record (Investigator row 25).**
   With external ingress on account-service and on mock-cis, `/internal/**` on both apps can be reached from
   the internet, and `/api/**` can be reached without going through APIM. The guard is then each service's
   own JWT check on issuer, audience and role. APIM's `validate-jwt` is a second layer that can be bypassed.
   That is acceptable. Architecture §5 already makes each service validate the token itself, actuator
   exposes only `health` (no details), and a blank JWT setting stops startup. It is not a never-exempt hole.
   But NIS-27:44 and NIS-17 AC #5 both say "internal ingress only", so the plan contradicts two cards without
   saying so. **Change:** take (a) for both apps, as one decision put to John in plain words ("internal
   endpoints are internet-reachable, guarded by token audience and role"), and leave a note on NIS-27 and
   NIS-17. Ask NIS-26 to set "assignment required" on the internal audiences' Entra apps, so that a token
   carrying `cis.internal` or `account.internal` can be issued only to the assigned managed identities.
   Size: wording only, no Bicep. If we do nothing: review finds the contradiction later, or someone trusts
   APIM as the only gate.

2. **The Container Apps environment and `listKeys` (my knowledge, to verify at build time).** The usual
   `appLogsConfiguration` with `destination: 'log-analytics'` needs the workspace's shared key, which means
   `listKeys()`. CI already runs `tools/dev/test-servicebus.sh` 1a, which fails on any `listKeys` anywhere
   under `infra/` (ci.yml:77). The plan's own test also forbids it. **Change:** use
   `destination: 'azure-monitor'` with a diagnostic setting to the workspace, so that no key exists at all.
   This is better than carving an exception out of the grep (it removes a mechanism rather than adding one).
   About 15 lines. If we do nothing: CI goes red on the first push, or someone weakens 1a to make it pass.

3. **Secrets in the test and in the evidence, not only in the ARM JSON.**
   - (a) In `test-arm.sh`, add a rule by **name** as well as by shape: every container env whose name
     matches `*PASSWORD*|*SECRET*|*KEY*` (bar `AZURE_CLIENT_ID`) must be a `secretRef` backed by a
     `keyVaultUrl`, never a `value`. The Investigator's row 17 shows that the list of secrets will grow:
     `CIS_CLIENT_SECRET`, `ACCOUNT_INTERNAL_CLIENT_SECRET`. A shape check misses an empty or new one. NIS-25
     should create no client-secret slots. That token path belongs to NIS-26, and if NIS-26 chooses secrets
     over managed identity, they follow this same per-secret pattern.
   - (b) In "For the implementer", add: never commit to `docs/evidence/`, the journal or the card the output
     of `az keyvault secret show`, `az containerapp secret list --show-values`, `cat .azure/*/config.json`
     (azd keeps generated passwords there in plaintext), or any `--debug` run. `--debug` logs request
     bodies, secure parameter values included.

   Size: about 20 test lines and two lines of plan. If we do nothing: a secret goes into git history through
   an evidence paste, which is never-exempt 1 and the likeliest way this card leaks one.

## Smaller points (no change to scope)

- **Postgres AllowAzureServices** lets traffic from any Azure tenant reach 5432. The guards are the generated
  password and TLS. That is acceptable for sample data, provided the passwords are generated long (at least
  24 characters), the admin login is not a default name, the admin password is never a secret on any
  Container App, and the deployer-IP rule defaults to empty and is removed after NIS-34. The choice between
  Entra and password login stays with NIS-34. The plan should not settle it by default.
- **Deployer roles from `principalId`.** When NIS-28's pipeline runs provision, the CI identity inherits
  Secrets Officer on the vault and Blob Contributor on the inbox. It also needs the right to write role
  assignments. The plan's "no Owner/UAA" test covers the app identities only. Leave a note on NIS-28 so the
  CI identity is scoped there and does not get Owner.
- **The `disableLocalAuth` split.** `dev-servicebus.bicep` must pass `false` explicitly in the same PR, or
  its next deploy turns SAS off and breaks the tunnel fallback (Investigator row 14). The Azure template must
  pass `true`, and `test-arm.sh` asserts it. That assertion also stops a "temporary" switch to local auth
  while the Kafka seam card is pending, which is the slope I would watch.
- **App Insights connection string.** If it is set as an env var, it is an ingestion key, not an auth secret.
  Name it as exempt in the test, so the "no connection string" rule stays strict for everything else.
- **Budget email.** It is John's own address, held in the azd env and in ARM. It is not customer data and is
  never an output. Fine.

## Smallest right version, slope, recommendation

The plan as written plus the three changes, about 35 more lines. Slope: **clean**. RBAC is derived from one
home, and change 2 deletes a key rather than adding an exception. Recommend: proceed once John has decided
change 1 (ingress), and record the decision on NIS-27 and NIS-17.

**What would change my mind.** On 1: if Entra cannot restrict the internal app roles to assigned identities,
then I would prefer option (c), routing through account-service. On 2: if the Container Apps environment
genuinely requires the workspace key with no key-free destination, then a narrowly scoped exception in 1a,
with its reason, is acceptable. On 3a: none.
