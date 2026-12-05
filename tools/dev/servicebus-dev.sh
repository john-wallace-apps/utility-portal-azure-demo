#!/usr/bin/env bash
# servicebus-dev.sh (NIS-33): the DEV Service Bus namespace for local runs (infra/dev-servicebus.bicep).
#   up             create rg-upd-dev and deploy the namespace (GATED: John's word first; it costs pennies)
#   env [file]     write the queue rules' connection strings into a gitignored .env (default: this checkout's)
#   show           read back what Azure built: sku, TLS, queue settings, rule names (no keys)
#   down           delete rg-upd-dev (GATED; after 2026-12-09) and wait until it is gone
# Runs only against AZURE_SUBSCRIPTION_ID from this checkout's .env, and prints that subscription first.
#
# Secrets: this script never prints a key. Never run it with `bash -x`, never `cat` or `grep` a .env
# into a log or a transcript (`grep -c` to check a line is there), never `az ... keys list` without
# --query. A leaked key: rotate first (README "Service Bus"), then rerun `env`.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
RG=rg-upd-dev
TAG=upd-dev-delete-after-2026-12-09
LOCATION=eastus2
DEPLOYMENT=dev-servicebus
QUEUE=email-outbound
die() { echo "servicebus-dev: $*" >&2; exit 1; }

sub=$(sed -n 's/^AZURE_SUBSCRIPTION_ID=//p' "$ROOT/.env" 2>/dev/null | tail -1)
[ -n "$sub" ] || die "set AZURE_SUBSCRIPTION_ID in $ROOT/.env (az account list -o table)"
echo "servicebus-dev: subscription $(az account show --subscription "$sub" --query name -o tsv) ($sub)"
AZ() { az "$@" --subscription "$sub"; }
namespace() { AZ deployment group show -g "$RG" -n "$DEPLOYMENT" --query properties.outputs.namespaceName.value -o tsv; }

cmd_up() {
  AZ group create -n "$RG" -l "$LOCATION" --tags "purpose=$TAG" --query properties.provisioningState -o tsv
  AZ deployment group create -g "$RG" -n "$DEPLOYMENT" --template-file "$ROOT/infra/dev-servicebus.bicep" \
    --query properties.outputs -o json
}

cmd_env() {
  local target="${1:-$ROOT/.env}" dir ns send listen line
  [ -f "$target" ] || die "$target does not exist"
  dir=$(cd "$(dirname "$target")" && pwd)
  git -C "$dir" check-ignore -q "$dir/$(basename "$target")" || die "refused: git does not ignore $target"
  ns=$(namespace)
  send=$(AZ servicebus queue authorization-rule keys list -g "$RG" --namespace-name "$ns" --queue-name "$QUEUE" -n send --query primaryConnectionString -o tsv)
  listen=$(AZ servicebus queue authorization-rule keys list -g "$RG" --namespace-name "$ns" --queue-name "$QUEUE" -n listen --query primaryConnectionString -o tsv)
  case "$send$listen" in Endpoint=sb://*Endpoint=sb://*) ;; *) die "no connection strings came back (values not shown)";; esac
  tmp=$(mktemp "$dir/.env.tmp.XXXXXX")
  trap 'rm -f "${tmp:-}"' EXIT
  while IFS= read -r line || [ -n "$line" ]; do
    case "$line" in
      SERVICEBUS_SEND_CONNECTION=*) printf 'SERVICEBUS_SEND_CONNECTION=%s\n' "$send" ;;
      SERVICEBUS_LISTEN_CONNECTION=*) printf 'SERVICEBUS_LISTEN_CONNECTION=%s\n' "$listen" ;;
      *) printf '%s\n' "$line" ;;
    esac
  done <"$target" >"$tmp"
  grep -q '^SERVICEBUS_SEND_CONNECTION=' "$tmp" || printf 'SERVICEBUS_SEND_CONNECTION=%s\n' "$send" >>"$tmp"
  grep -q '^SERVICEBUS_LISTEN_CONNECTION=' "$tmp" || printf 'SERVICEBUS_LISTEN_CONNECTION=%s\n' "$listen" >>"$tmp"
  chmod 600 "$tmp" && mv "$tmp" "$target"
  echo "servicebus-dev: wrote SERVICEBUS_SEND_CONNECTION and SERVICEBUS_LISTEN_CONNECTION to $target (values not shown)"
}

cmd_show() {
  local ns; ns=$(namespace)
  AZ servicebus namespace show -g "$RG" -n "$ns" -o json \
    --query '{name:name, sku:sku.name, minimumTlsVersion:minimumTlsVersion, disableLocalAuth:disableLocalAuth, tags:tags}'
  AZ servicebus queue show -g "$RG" --namespace-name "$ns" -n "$QUEUE" -o json \
    --query '{maxDeliveryCount:maxDeliveryCount, deadLetteringOnMessageExpiration:deadLetteringOnMessageExpiration, lockDuration:lockDuration, defaultMessageTimeToLive:defaultMessageTimeToLive, activeMessages:countDetails.activeMessageCount, deadLetters:countDetails.deadLetterMessageCount}'
  AZ servicebus queue authorization-rule list -g "$RG" --namespace-name "$ns" --queue-name "$QUEUE" -o json --query '[].{name:name, rights:rights}'
}

cmd_down() {
  [ "$(AZ group show -n "$RG" --query tags.purpose -o tsv)" = "$TAG" ] || die "refused: $RG lacks tag purpose=$TAG"
  AZ group delete -n "$RG" --yes
  echo "servicebus-dev: $RG exists: $(AZ group exists -n "$RG")"
}

case "${1:-}" in
  up) cmd_up ;; env) cmd_env "${2:-}" ;; show) cmd_show ;; down) cmd_down ;;
  *) die "usage: servicebus-dev.sh up | env [file] | show | down" ;;
esac
