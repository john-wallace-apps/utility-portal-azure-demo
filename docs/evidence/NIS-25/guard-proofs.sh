#!/usr/bin/env bash
# Prove each test-arm.sh guard: apply one deletion to a scratch copy, expect the named FAIL.
set -u
WT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../../.." && pwd)"
run() { # name file perl-substitution expected-fail-substring
  local name=$1 file=$2 sub=$3 want=$4 C; C=$(mktemp -d)
  mkdir -p "$C/infra" "$C/contracts"; cp -R "$WT/infra/." "$C/infra/"; cp -R "$WT/contracts/." "$C/contracts/"
  perl -0pi -e "$sub" "$C/$file"
  if cmp -s "$WT/$file" "$C/$file"; then echo "NOCHANGE $name"; rm -rf "$C"; return; fi
  out=$(bash "$C/infra/tests/test-arm.sh" 2>&1); rc=$?
  if [ $rc -ne 0 ] && grep -qF "$want" <<<"$out"; then echo "PROVEN  $name -> $(grep -F "$want" <<<"$out" | head -1)"; else echo "MISSED  $name (rc=$rc): $out" | head -3; fi
  rm -rf "$C"
}
run eh-local-auth      infra/modules/eventhubs.bicep "s/disableLocalAuth: true/disableLocalAuth: false/" "Event Hubs local"
run sb-local-auth      infra/resources.bicep "s/disableLocalAuth: true/disableLocalAuth: false/" "Azure Service Bus"
run dev-sb-sas         infra/dev-servicebus.bicep "s/\n    disableLocalAuth: false//" "dev-servicebus.bicep"
run storage-sharedkey  infra/modules/storage.bicep "s/allowSharedKeyAccess: false/allowSharedKeyAccess: true/" "storage shared key"
run acr-admin          infra/resources.bicep "s/adminUserEnabled: false/adminUserEnabled: true/" "ACR admin"
run kv-rbac            infra/resources.bicep "s/enableRbacAuthorization: true/enableRbacAuthorization: false/" "RBAC mode"
run env-plain-password infra/modules/apps.bicep "s/name: 'ACCOUNT_DB_PASSWORD', secretRef: dbSecret/name: 'ACCOUNT_DB_PASSWORD', value: 'x'/" "plain value"
run secret-not-kv      infra/modules/apps.bicep "s/keyVaultUrl: dbPasswordSecretUris\['mock-cis'\]/value: 'x'/" "not a Key Vault reference"
run output-secret      infra/main.bicep "s/(output AZURE_LOCATION)/output POSTGRES_PASSWORD string = location\n\$1/" "outputs-should-not-contain-secrets"   # the linter (bicepconfig error) stops the build first
run list-keys          infra/resources.bicep "s/(output registryName string = )registry.name/\${1}registry.listCredentials().username/" "outputs-should-not-contain-secrets"   # likewise
run broad-role         infra/modules/roles.bicep "s/acrPull: '7f951dda-4ed3-4680-a7ca-43fe172d538d'/acrPull: 'b24988ac-6180-42e0-ab88-20f7382d2482'/" "broad role"
run foreign-role       infra/resources.bicep "s/roleIds.acrPull\)\n/'acdd72a7-3385-48ef-bd42-f606fba81ae7')\n/" "not in modules/roles.bicep"
run consumer-sends-src infra/modules/eventhubs.bicep "s/hub: '\\\$\{t.name\}\\\$\{dlt\}', workload: c, role: 'eventHubsDataSender'/hub: t.name, workload: c, role: 'eventHubsDataSender'/" "DLT"
run extra-sender       infra/modules/eventhubs.bicep "s/workload: c, role: 'eventHubsDataReceiver'/workload: c, role: 'eventHubsDataSender'/" "other than twice"
run grant-ns-scope     infra/modules/eventhubs.bicep "s/scope: hub\[indexOf\(hubNames, g.hub\)\]/scope: namespace/" "scoped to one hub"
run rg-collision       infra/main.bicep "s/rg-upd-app-/rg-upd-/g" "rg-upd-app"
run max-replicas       infra/modules/apps.bicep "s/maxReplicas: 1/maxReplicas: 3/" "past one replica"
run min-replicas       infra/main.bicep "s/param appMinReplicas int = 0/param appMinReplicas int = 1/" "min replicas"
run eh-autoinflate     infra/modules/eventhubs.bicep "s/isAutoInflateEnabled: false/isAutoInflateEnabled: true/" "1 TU"
run log-cap            infra/resources.bicep "s/dailyQuotaGb: 1/dailyQuotaGb: 10/" "log cap"
run kv-retention       infra/resources.bicep "s/softDeleteRetentionInDays: 7/softDeleteRetentionInDays: 90/" "retention"
run budget-email       infra/main.bicep "s/\@minLength\(3\)\n(\@description\('Budget)/\$1/" "budget email"
run topics-not-loaded  infra/modules/eventhubs.bicep "s/loadJsonContent\('..\/..\/contracts\/events\/topics.json'\)/json(loadTextContent('..\/..\/contracts\/events\/topics.json'))/" "topics"
# Round 1 review: F1 (grant scopes), F2 (secret shapes), F4 (job image kept), F9 (SAS rules need local auth)
run kv-secret-scope    infra/resources.bicep "s/scope: secret\[i\]/scope: vault/" "not on one secret"
run blob-scope         infra/modules/storage.bicep "s/scope: containers\[i\]/scope: account/" "not on one container"
run sb-scope           infra/resources.bicep "s/scope: sbQueue/scope: sbNamespace/" "not on the queue"
run secret-with-value  infra/modules/apps.bicep "s/    secrets: \[\]\n/    secrets: [{ name: 'cis-client-secret', value: 'x' }]\n/" "container secret has a value"
run env-multiline      infra/modules/apps.bicep "s/      \{ name: 'CIS_DB_USER', value: 'cis_svc' \}/      {\n        name: 'CIS_CLIENT_SECRET'\n        value: 'abc123'\n      }/" "not one line"
run job-image-reset    infra/modules/apps.bicep "s/image: paymentProcessorExists \? deployedJob!.properties.template.containers\[0\].image : placeholderJobImage/image: placeholderJobImage/" "job's image"
run sas-rules-no-auth  infra/dev-servicebus.bicep "s/\n    disableLocalAuth: false//" "queue rules does not pass"
# Round 2 review: F2 (a value-first secret)
run secret-value-first infra/modules/apps.bicep "s/    secrets: \[\]\n/    secrets: [{ value: 'hunter2', name: 'cis-client-secret' }]\n/" "secrets array is not a Key Vault"
