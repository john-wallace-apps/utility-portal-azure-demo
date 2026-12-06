#!/usr/bin/env bash
# test-gateway.sh — the local gateway's guards (NIS-21). Exit 0 = all pass. Needs Docker.
#
# Runs the REAL template (local/nginx/templates) in nginx's image on a private network, with two stub
# upstreams under the names account-service and mock-cis that answer "<name> <raw request uri>". So it
# proves where each request lands, and that a refused one reaches no upstream at all.
#   GATEWAY_TEST_IMAGE   nginx image (default: the one docker-compose.yml uses)
#   GATEWAY_TEMPLATES    templates dir (default: local/nginx/templates; another one for guard proofs)
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
IMAGE="${GATEWAY_TEST_IMAGE:-$(sed -n '/^  gateway:/,/image:/s/^ *image: *//p' "$ROOT/docker-compose.yml")}"
ORIGIN="http://localhost:5183"
NAME="nis21-gwtest-$$"
NET="$NAME-net"
TMP="$(mktemp -d)"
fail=0
bad() { echo "FAIL: $*"; fail=1; }
ok()  { echo "ok   $*"; }

cleanup() { docker rm -f "$NAME-gw" "$NAME-acct" "$NAME-cis" >/dev/null 2>&1 || true; docker network rm "$NET" >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

for svc in account-service mock-cis; do
  printf 'server { listen 8080; location / { default_type text/plain; add_header Access-Control-Allow-Origin "*"; return 200 "%s $request_uri\\n"; } }\n' "$svc" >"$TMP/$svc.conf"
done
docker network create "$NET" >/dev/null
docker run -d --name "$NAME-acct" --network "$NET" --network-alias account-service -v "$TMP/account-service.conf:/etc/nginx/conf.d/default.conf:ro" "$IMAGE" >/dev/null
docker run -d --name "$NAME-cis" --network "$NET" --network-alias mock-cis -v "$TMP/mock-cis.conf:/etc/nginx/conf.d/default.conf:ro" "$IMAGE" >/dev/null
docker run -d --name "$NAME-gw" --network "$NET" -p 127.0.0.1::80 -e PORTAL_ORIGIN="$ORIGIN" \
  -v "${GATEWAY_TEMPLATES:-$ROOT/local/nginx/templates}:/etc/nginx/templates:ro" "$IMAGE" >/dev/null
PORT=$(docker port "$NAME-gw" 80/tcp | head -1 | sed 's/.*://')
GW="http://127.0.0.1:$PORT"
for _ in $(seq 1 30); do curl -fs -o /dev/null "$GW/healthz" && break; sleep 1; done
curl -fs -o /dev/null "$GW/healthz" || { docker logs "$NAME-gw" | tail -20; echo "FAIL: gateway did not start"; exit 1; }

# get <path> [curl args...] → "<status> <body first line>"; --path-as-is keeps dot segments raw
get() { local p="$1"; shift; curl -s --path-as-is -o "$TMP/body" -w '%{http_code}' "$@" "$GW$p" | tr -d '\n'; printf ' %s' "$(head -1 "$TMP/body")"; }
expect() {  # <what> <want status> <want body prefix or -> <path> [curl args...]
  local what="$1" st="$2" body="$3" got; shift 3
  got=$(get "$@")
  if [ "${got%% *}" = "$st" ] && { [ "$body" = - ] || [ "${got#* }" = "$body" ] || [[ "${got#* }" == "$body"* ]]; }; then ok "$what"; else bad "$what: got '$got', want $st ${body}"; fi
}
reaches_no_upstream() {  # <what> <path>
  local got; got=$(get "$2")
  case "${got#* }" in account-service*|mock-cis*) bad "$1: reached an upstream: '$got'";; *) ok "$1 (${got%% *})";; esac
}

# Routing (the contract: customer paths to the Account Service, /api/ops/** to the Mock CIS)
expect "/api/account/summary reaches account-service, path unchanged" 200 "account-service /api/account/summary" /api/account/summary
expect "/api/me reaches account-service" 200 "account-service /api/me" /api/me
expect "/api/ops/work-queue reaches mock-cis" 200 "mock-cis /api/ops/work-queue" /api/ops/work-queue
expect "/api/ops/payment-runs/x/quarantine reaches mock-cis" 200 "mock-cis /api/ops/payment-runs/x/quarantine" /api/ops/payment-runs/x/quarantine
expect "query string passes through raw" 200 "account-service /api/account/activity?limit=5" "/api/account/activity?limit=5"

# /internal/** is never routed (AC #1), however it is spelt
expect "/internal/payments:batch is 404" 404 - /internal/payments:batch
expect "/internal/accounts/0000-1234-56/contact is 404" 404 - /internal/accounts/0000-1234-56/contact
reaches_no_upstream "/api/ops/..;/..;/internal/payments:batch is refused" "/api/ops/..;/..;/internal/payments:batch"
reaches_no_upstream "/api/../internal/x is refused" "/api/../internal/x"
reaches_no_upstream "/api/%2e%2e/internal/x is refused" "/api/%2e%2e/internal/x"
reaches_no_upstream "/api/%2E%2E/internal/x is refused" "/api/%2E%2E/internal/x"
reaches_no_upstream "/api/..%2finternal/x is refused" "/api/..%2finternal/x"
reaches_no_upstream "/api/ops/%5c..%5cinternal/x is refused" "/api/ops/%5c..%5cinternal/x"
reaches_no_upstream "/api/account;jsessionid=x is refused" "/api/account;jsessionid=x"
reaches_no_upstream "/api/x\\internal (a raw backslash, no dots) is refused" '/api/x\internal'
expect "/actuator/env is 404" 404 - /actuator/env
expect "/account-service/actuator/env is 404" 404 - /account-service/actuator/env
expect "/ is 404" 404 - /

# CORS: the stack's portal origin only, exact match
hdr() { curl -s -D - -o /dev/null "$@" | tr -d '\r'; }
h=$(hdr -H "Origin: $ORIGIN" "$GW/api/me")
grep -qx "Access-Control-Allow-Origin: $ORIGIN" <<<"$h" && ok "portal origin is echoed" || bad "portal origin not echoed: $h"
[ "$(grep -ci '^Access-Control-Allow-Origin:' <<<"$h")" = 1 ] && ok "one ACAO header (the upstream's is hidden)" || bad "ACAO count wrong: $h"
grep -qi '^Access-Control-Expose-Headers:.*traceparent' <<<"$h" && ok "traceparent is exposed" || bad "traceparent not exposed"
grep -qi '^Access-Control-Allow-Credentials' <<<"$h" && bad "Allow-Credentials sent (bearer only)" || ok "no Allow-Credentials"
for evil in "http://evil.test" "http://localhost:5183.evil.test" "http://localhost:5184" "null"; do
  h=$(hdr -H "Origin: $evil" "$GW/api/me")
  grep -qi '^Access-Control-Allow-Origin' <<<"$h" && bad "origin $evil got ACAO" || ok "origin $evil gets no ACAO"
done
h=$(hdr -X OPTIONS -H "Origin: $ORIGIN" -H "Access-Control-Request-Method: POST" \
      -H "Access-Control-Request-Headers: authorization, content-type, idempotency-key" "$GW/api/service-requests")
grep -q '^HTTP/[0-9.]* 204' <<<"$h" && ok "preflight is 204 at the gateway" || bad "preflight: $h"
grep -qi '^Access-Control-Allow-Headers:.*Idempotency-Key' <<<"$h" && ok "preflight allows Idempotency-Key" || bad "preflight headers: $h"
grep -qi '^Access-Control-Allow-Methods:.*PUT' <<<"$h" && ok "preflight allows PUT" || bad "preflight methods: $h"

# NIS-2's health routes still work
expect "/account-service/actuator/health is proxied" 200 "account-service /actuator/health" /account-service/actuator/health
# NIS-48: the payment processor is a job with no web server; no health route to it
expect "/payment-processor/actuator/health is 404" 404 - /payment-processor/actuator/health

[ "$fail" = 0 ] && echo "test-gateway: all passed" || { echo "test-gateway: FAILED"; exit 1; }
