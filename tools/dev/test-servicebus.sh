#!/usr/bin/env bash
# test-servicebus.sh (NIS-33): the dev Service Bus guards. Exit 0 = all pass. No Azure and no az needed:
# part 1 reads the Bicep source, part 2 runs servicebus-dev.sh against a stub `az`.
#   1a. no listKeys() in infra/ (deployment history keeps outputs)
#   1b. only queue-scoped rules, rights Send or Listen, never Manage, no namespace-level rule
#   1c. the queue keeps max delivery 5 and dead-lettering on expiry
#   1d. no tracked file holds a Service Bus key's VALUE (the key's shape, not the policy's name)
#   2a. `env` never prints a key, writes both lines, leaves .env mode 600 and every other line unchanged
#   2b. `env` refuses a file git does not ignore, and leaves it unchanged
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
fail=0; bad() { echo "FAIL: $*"; fail=1; }
MOD="$ROOT/infra/modules/servicebus.bicep"

# --- part 1: the Bicep source
grep -rq 'listKeys' "$ROOT/infra" && bad "1a: listKeys in infra/"
grep -rq "'Manage'" "$ROOT/infra" && bad "1b: Manage in infra/"
grep -rq "namespaces/authorizationRules@" "$ROOT/infra" && bad "1b: a namespace-level authorization rule"
grep -q "namespaces/queues/authorizationRules@" "$MOD" || bad "1b: the module has no queue-scoped rule resource"
grep -rhoE "rights: \[[^]]*\]" "$ROOT/infra" | grep -vxE "rights: \[('(Send|Listen)')\]|rights: rule.rights" \
  && bad "1b: a rule with rights other than one of Send or Listen"
grep -qE "^\s*maxDeliveryCount: 5\b" "$MOD" || bad "1c: maxDeliveryCount is not 5"
grep -qE "^\s*deadLetteringOnMessageExpiration: true\b" "$MOD" || bad "1c: dead-lettering on expiry is not on"
KEY_SHAPE='SharedAccessKey=[A-Za-z0-9+/]{43}='
leaks=$(cd "$ROOT" && git ls-files -z | xargs -0 grep -lE "$KEY_SHAPE" 2>/dev/null || true)
[ -z "$leaks" ] || bad "1d: a Service Bus key value in tracked files: $leaks"

# --- part 2: servicebus-dev.sh env, against a stub az in a throwaway repo
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
FAKE_KEY="AbCdEfGhIjKlMnOpQrStUvWxYz0123456789+/AbCdE="
mkdir -p "$T/bin" "$T/repo/tools/dev"
cat >"$T/bin/az" <<EOF
#!/usr/bin/env bash
case "\$*" in
  *"account show"*) echo "Stub Subscription" ;;
  *"deployment group show"*) echo "sb-upd-dev-stub" ;;
  *"keys list"*"-n send "*) echo "Endpoint=sb://sb-upd-dev-stub.servicebus.windows.net/;SharedAccessKeyName=send;SharedAccessKey=$FAKE_KEY;EntityPath=email-outbound" ;;
  *"keys list"*"-n listen "*) echo "Endpoint=sb://sb-upd-dev-stub.servicebus.windows.net/;SharedAccessKeyName=listen;SharedAccessKey=$FAKE_KEY;EntityPath=email-outbound" ;;
  *) echo "stub az: unexpected: \$*" >&2; exit 2 ;;
esac
EOF
chmod +x "$T/bin/az"
cp "$ROOT/tools/dev/servicebus-dev.sh" "$T/repo/tools/dev/"
( cd "$T/repo" && git init -q && printf '.env\n' >.gitignore )
printf 'AZURE_SUBSCRIPTION_ID=00000000-0000-0000-0000-000000000000\nKEEP_ME=a b=c\nSERVICEBUS_SEND_CONNECTION=\n# a comment\nSERVICEBUS_LISTEN_CONNECTION=old\nLAST=no-newline' >"$T/repo/.env"
chmod 644 "$T/repo/.env"
out=$(PATH="$T/bin:$PATH" bash "$T/repo/tools/dev/servicebus-dev.sh" env 2>&1) || bad "2a: env failed: $out"
case "$out" in *"$FAKE_KEY"*|*SharedAccessKey=*) bad "2a: env printed a key";; esac
grep -qx "SERVICEBUS_SEND_CONNECTION=Endpoint=sb://.*SharedAccessKeyName=send;SharedAccessKey=$FAKE_KEY;EntityPath=email-outbound" "$T/repo/.env" \
  || bad "2a: send line not written"
grep -qx "SERVICEBUS_LISTEN_CONNECTION=Endpoint=sb://.*SharedAccessKeyName=listen;.*" "$T/repo/.env" || bad "2a: listen line not written"
[ "$(stat -f %Lp "$T/repo/.env" 2>/dev/null || stat -c %a "$T/repo/.env")" = 600 ] || bad "2a: .env is not mode 600"
for l in 'AZURE_SUBSCRIPTION_ID=00000000-0000-0000-0000-000000000000' 'KEEP_ME=a b=c' '# a comment' 'LAST=no-newline'; do
  grep -qxF "$l" "$T/repo/.env" || bad "2a: line changed or lost: $l"
done
[ "$(grep -c '^SERVICEBUS_' "$T/repo/.env")" = 2 ] || bad "2a: Service Bus lines duplicated"
ls -a "$T/repo" | grep -q '^\.env\.tmp' && bad "2a: temp file left behind"

printf 'SERVICEBUS_SEND_CONNECTION=\n' >"$T/repo/tracked.env"
cp "$T/repo/tracked.env" "$T/before"
if PATH="$T/bin:$PATH" bash "$T/repo/tools/dev/servicebus-dev.sh" env "$T/repo/tracked.env" >/dev/null 2>&1; then
  bad "2b: env wrote to a file git does not ignore"
fi
cmp -s "$T/before" "$T/repo/tracked.env" || bad "2b: the refused file was changed"

[ "$fail" = 0 ] && echo "test-servicebus: all pass"
exit "$fail"
