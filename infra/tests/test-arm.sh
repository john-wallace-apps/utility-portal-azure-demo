#!/usr/bin/env bash
# test-arm.sh (NIS-25): the Azure environment's guards, read from the COMPILED template (az bicep build), so
# what is checked is what ARM receives. Needs az (with Bicep) and jq; no Azure sign-in. Exit 0 = all pass.
#   1. secrets: no secret-shaped output; no list-keys style function; secure params have no default;
#      every PASSWORD/SECRET/KEY env var is a Key Vault-backed secretRef, never a value; every container
#      secret is a keyVaultUrl; no key-shaped value anywhere
#   2. Entra only: Event Hubs and Service Bus local auth off in Azure (and ON for the dev namespace, which
#      the tunnel fallback needs); Storage shared key off; ACR admin off; Key Vault RBAC
#   3. least privilege: only the role ids in modules/roles.bicep; Event Hubs Send only producer->hub and
#      consumer->hub.dlt, every grant scoped to one hub; the hubs come from contracts/events/topics.json
#   4. blast radius and cost: resource group rg-upd-app-<env> (never rg-upd-dev); caps on replicas,
#      throughput units, log ingest, Key Vault retention; both budgets, with a required email
# Each guard was proven by deleting it and watching this fail (NIS-25 card).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
fail=0; bad() { echo "FAIL: $*"; fail=1; }
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT

az bicep build --file "$ROOT/infra/main.bicep" --outfile "$T/main.json" >/dev/null 2>"$T/build.err" \
  || { cat "$T/build.err"; echo "FAIL: main.bicep does not compile"; exit 1; }
az bicep build --file "$ROOT/infra/dev-servicebus.bicep" --outfile "$T/dev.json" >/dev/null 2>&1 \
  || { echo "FAIL: dev-servicebus.bicep does not compile"; exit 1; }
M="$T/main.json"
q() { jq -e "$@" "$M" >/dev/null; }                      # true when the jq expression is truthy
nested() { echo ".. | objects | select(.type? == \"Microsoft.Resources/deployments\" and .name? == \"$1\") | .properties.template"; }
res() { echo "[.. | objects | select(.type? == \"$1\" and has(\"apiVersion\"))]"; }

# --- 1. secrets
q '[.. | objects | select(has("outputs")) | .outputs | keys[]] | map(select(test("(?i)password|secret|key$|keys|connection"))) | length == 0' \
  || bad "1: an output is named like a secret"
fn="list""Keys|list""Secrets|list""ConnectionStrings|listCredentials"   # split: CI check 1a greps infra/ for the bare word
grep -Eq "($fn)\(" "$M" && bad "1: the template calls a list-keys style function"
q '[.. | objects | select(has("parameters")) | .parameters | to_entries[] | select(.value.type? == "securestring" and (.value | has("defaultValue")))] | length == 0' \
  || bad "1: a secure parameter has a default"
# Env entries: the Bicep builds them with concat(), which the compiled template keeps as an expression, so
# these read the SOURCE. Convention (apps.bicep): one entry per line, `{ name: 'X', value: ... }` or
# `{ name: 'X', secretRef: ... }`.
APPS="$ROOT/infra/modules/apps.bicep"
envlines=$(grep -E "name: '[A-Z][A-Z0-9_]*'" "$APPS" || true)
[ "$(grep -c . <<<"$envlines")" -gt 10 ] || bad "1: found no env entries in apps.bicep (the shape changed: fix this test)"
grep -vE "\{ name: '[A-Z][A-Z0-9_]*', (value|secretRef): [^}]*\}" <<<"$envlines" | grep . \
  && bad "1: an env entry is not one line { name: 'X', value|secretRef: ... } (a multi-line entry escapes these checks)"
grep -E "name: '[A-Z0-9_]*(PASSWORD|SECRET|KEY)[A-Z0-9_]*'" <<<"$envlines" | grep -v "secretRef: " | grep . \
  && bad "1: a PASSWORD/SECRET/KEY env var is a plain value, not a Key Vault-backed secretRef"
grep -E "value: '[^']*(AccountKey=|SharedAccessKey|[Pp]assword=)" <<<"$envlines" | grep . && bad "1: an env value holds a key or a password"
# Container secrets ({name, keyVaultUrl, identity}) are literal: every one is a Key Vault reference.
# Container secret names are lower-case (dbSecret or 'x-y'); env names are upper-case. A secret with a value,
# written on one line or several, fails here (review F2).
perl -0ne "exit 1 if /name:\s*(dbSecret|'[a-z][a-z0-9-]*')\s*,?\s*value:/" "$APPS" || bad "1: a container secret has a value, not a keyVaultUrl"
SECRETS='[.. | objects | select(has("identity") and has("name") and (has("keyVaultUrl") or has("value")))]'
# Every element of every literal secrets array, whatever its key order (review r2 F2).
q '[.. | objects | select((.secrets | type) == "array") | .secrets[]] | length >= 3 and all(has("keyVaultUrl") and (has("value") | not))' \
  || bad "1: a container secret in a secrets array is not a Key Vault reference"
q "$SECRETS | length >= 3 and all(has(\"keyVaultUrl\") and (has(\"value\") | not))" \
  || bad "1: a container secret is not a Key Vault reference (or fewer than three found)"
grep -Eq 'SharedAccessKey=[A-Za-z0-9+/]{43}=|AccountKey=[A-Za-z0-9+/]{86}==' "$M" && bad "1: a key value in the template"

# --- 2. Entra only
q "$(res Microsoft.EventHub/namespaces) | length == 1 and all(.properties.disableLocalAuth == true)" \
  || bad "2: Event Hubs local (SAS) auth is not off"
q "$(nested resources) | .resources[]? // .resources | objects | select(.name? == \"servicebus\") | .properties.parameters.disableLocalAuth.value == true" \
  || bad "2: the Azure Service Bus does not pass disableLocalAuth true"
jq -e '.. | objects | select(.type? == "Microsoft.Resources/deployments") | .properties.parameters.disableLocalAuth.value == false' "$T/dev.json" >/dev/null \
  || bad "2: dev-servicebus.bicep does not pass disableLocalAuth false (the tunnel fallback uses its SAS strings)"
for f in "$M" "$T/dev.json"; do   # SAS rules with local auth off can never be used (review F9)
  jq -e '[.. | objects | select(.type? == "Microsoft.Resources/deployments") | .properties.parameters? // {} | select((.queueRules.value // []) | length > 0)] | all(.disableLocalAuth.value == false)' "$f" >/dev/null \
    || bad "2: a Service Bus with queue rules does not pass disableLocalAuth false"
done
q "$(res Microsoft.Storage/storageAccounts) | all(.properties.allowSharedKeyAccess == false and .properties.allowBlobPublicAccess == false and .properties.isHnsEnabled == true)" \
  || bad "2: storage shared key or public access is on, or HNS is off"
q "$(res Microsoft.ContainerRegistry/registries) | all(.properties.adminUserEnabled == false)" || bad "2: ACR admin user is on"
q "$(res Microsoft.KeyVault/vaults) | all(.properties.enableRbacAuthorization == true)" || bad "2: Key Vault is not in RBAC mode"

# --- 3. least privilege
allowed=$(sed -n "s/^ *[a-zA-Z]*: '\([0-9a-f-]\{36\}\)'.*/\1/p" "$ROOT/infra/modules/roles.bicep" | sort -u)
[ "$(echo "$allowed" | wc -l | tr -d ' ')" -ge 8 ] || bad "3: could not read the role ids from roles.bicep"
for g in $(grep -oE '[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}' "$M" | sort -u); do
  echo "$allowed" | grep -qx "$g" || bad "3: role or id $g is not in modules/roles.bicep"
done
# Broad roles never, even if someone adds them to roles.bicep: Owner, Contributor, User Access Administrator,
# RBAC Administrator, and the data-plane Owner/Administrator roles.
for g in 8e3af657-a8ff-443c-a75c-2fe8c4bcb635 b24988ac-6180-42e0-ab88-20f7382d2482 18d7d88d-d35e-4fb5-a5c3-7773c4a72832 \
         f58310d9-a9f6-439a-9e8d-f62e7b41a168 f526a384-b230-433a-b45c-95f59c4a2dec 090c5cfd-751d-490a-894a-3ce6f1109419 \
         00482a5a-887f-4fb3-b363-3b7fe8e74483 b7e6dc6d-f1e8-4753-8033-0f276bb0955b; do
  grep -q "$g" "$M" && bad "3: a broad role ($g) is assigned"
done
EH="$(nested eventhubs)"
jq -e "$EH | .variables[\"\$fxv#0\"]" "$M" >"$T/topics-in-template.json" || bad "3: the Event Hubs module does not load topics.json"
jq -S . "$ROOT/contracts/events/topics.json" >"$T/a"; jq -S . "$T/topics-in-template.json" >"$T/b"
cmp -s "$T/a" "$T/b" || bad "3: the Event Hubs module's topics differ from contracts/events/topics.json"
grants=$(jq -r "$EH | .variables.grants" "$M")
[ "$(grep -o "'eventHubsDataSender'" <<<"$grants" | wc -l | tr -d ' ')" = 2 ] || bad "3: Event Hubs Send granted other than twice (producer, DLT)"
grep -qF "'hub', lambdaVariables('t').name, 'workload', lambdaVariables('t').producer, 'role', 'eventHubsDataSender'" <<<"$grants" \
  || bad "3: Send on a source hub is not the topic's producer"
grep -qF "'hub', format('{0}{1}', lambdaVariables('t').name, variables('dlt')), 'workload', lambdaVariables('c'), 'role', 'eventHubsDataSender'" <<<"$grants" \
  || bad "3: a consumer's Send is not on the topic's DLT"
q "[$EH | .resources | (if type == \"object\" then to_entries | map(.value) else . end)[] | select(.type == \"Microsoft.Authorization/roleAssignments\")] | length > 0 and all(.scope | test(\"Microsoft.EventHub/namespaces/eventhubs\"))" \
  || bad "3: an Event Hubs role assignment is not scoped to one hub"
# Every grant on its narrowest resource (review F1): a secret, a container, the queue. Only AcrPull (the
# registry) and the deployer's Secrets Officer (the vault) sit on a whole resource.
RA='[.. | objects | select(.type? == "Microsoft.Authorization/roleAssignments" and (.properties | type) == "object")]'
scoped() { # role-id expression fragment, scope fragment, message
  q "$RA | map(select(.properties.roleDefinitionId | contains(\"$1\"))) | length > 0 and all(.scope | contains(\"$2\"))" || bad "3: $3"
}
scoped "roleIds').keyVaultSecretsUser" "Microsoft.KeyVault/vaults/secrets'" "a Key Vault Secrets User grant is not on one secret"
scoped "roleIds').storageBlobDataContributor" "blobServices/containers'" "a Blob Data Contributor grant is not on one container"
scoped "variables('sbGrants')" "Microsoft.ServiceBus/namespaces/queues'" "a Service Bus grant is not on the queue"
q "$RA | map(select(.scope | test(\"Microsoft.ContainerRegistry/registries'|Microsoft.KeyVault/vaults'\"))) | all(.properties.roleDefinitionId | test(\"acrPull|keyVaultSecretsOfficer\"))" \
  || bad "3: a grant other than AcrPull or the deployer's Secrets Officer on a whole registry or vault"
q "[.. | objects | select(.type? == \"Microsoft.Authorization/roleAssignments\") | .scope? // \"\"] | map(select(test(\"Microsoft.EventHub/namespaces'\"))) | length == 0" \
  || bad "3: a role assignment at Event Hubs namespace scope"

# --- 4. blast radius and cost
q "$(res Microsoft.Resources/resourceGroups) | length == 1 and (.[0].name | test(\"^\\\\[format\\\\('rg-upd-app-\\\\{0\\\\}'\"))" \
  || bad "4: the resource group is not rg-upd-app-<env> (rg-upd-dev holds the fallback's Service Bus)"
q "$(res Microsoft.App/jobs) | all(.properties.template.containers[0].image | contains(\"paymentProcessorImage\"))" \
  || bad "4: the job's image is not the PAYMENT_PROCESSOR_IMAGE param (a placeholder job exits 0 and posts nothing)"
q "$(res Microsoft.App/containerApps) | all(.properties.template.scale.maxReplicas == 1)" || bad "4: an app may scale past one replica"
q '.parameters.appMinReplicas.maxValue == 1 and .parameters.appMinReplicas.defaultValue == 0' || bad "4: min replicas not 0 by default and capped at 1"
q "$(res Microsoft.EventHub/namespaces) | all(.sku.capacity == 1 and .properties.isAutoInflateEnabled == false)" || bad "4: Event Hubs not capped at 1 TU"
q "$(res Microsoft.OperationalInsights/workspaces) | all(.properties.workspaceCapping.dailyQuotaGb == 1)" || bad "4: no 1 GB/day log cap"
q "$(res Microsoft.KeyVault/vaults) | all(.properties.softDeleteRetentionInDays == 7)" || bad "4: Key Vault retention not 7 days"
q "$(res Microsoft.Consumption/budgets) | length == 2" || bad "4: not both budgets (subscription and resource group)"
q '.parameters.budgetEmail.minLength >= 3' || bad "4: an empty budget email is allowed"

[ "$fail" = 0 ] && echo "test-arm: all pass"
exit "$fail"
