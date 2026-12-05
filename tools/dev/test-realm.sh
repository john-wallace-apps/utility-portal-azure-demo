#!/usr/bin/env bash
# test-realm.sh — the Keycloak realm's guards (NIS-21). Exit 0 = all pass. Needs Docker and python3.
#
#   1. Static: local/keycloak/demo-utility-realm.json holds no key, hash or secret (class 1).
#   2. `docker compose up --wait keycloak` imports the realm on its own (AC #3), in a PRIVATE compose
#      project (upd-nis21-test, never upd-main) on port $REALM_TEST_PORT; values from .env.
#   3. Live checks (tools/dev/test_realm.py): PKCE logins, token claims, client scoping, account_id
#      admin-only, plus the iss of a token fetched INSIDE the network.
#   --keep  leave the container running afterwards (for guard proofs); default: removed.
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
. "$ROOT/tools/dev/ports.sh"
PROJECT=upd-nis21-test
PORT="${REALM_TEST_PORT:-17498}"
KEEP="${1:-}"
[ -f "$ROOT/.env" ] || { echo "test-realm: no .env (copy .env.example)"; exit 1; }

python3 -I "$ROOT/tools/dev/test_realm.py" --static "$ROOT/local/keycloak/demo-utility-realm.json"

TMP="$(mktemp -d)"
# The main block's values, with Keycloak moved to the test port; only keycloak is started.
{ stack_env main | sed "s/^KEYCLOAK_PORT=.*/KEYCLOAK_PORT=$PORT/"; echo "COMPOSE_PROFILES=all"; } >"$TMP/test.env"
compose() { docker compose -p "$PROJECT" -f "$ROOT/docker-compose.yml" --env-file "$ROOT/.env" --env-file "$TMP/test.env" "$@"; }
cleanup() { [ "$KEEP" = --keep ] || compose down -v >/dev/null 2>&1 || true; rm -rf "$TMP"; }
trap cleanup EXIT

compose down -v >/dev/null 2>&1 || true   # a fresh import every run
echo "test-realm: starting keycloak ($PROJECT, :$PORT)"
compose up -d --wait keycloak >/dev/null

set -a; . "$ROOT/.env"; set +a
export KC_URL="http://127.0.0.1:$PORT" KC_ISSUER="http://localhost:$PORT/realms/demo-utility" PORTAL_ORIGIN="http://localhost:5183"

# A client-credentials token fetched inside the network, as a service container would.
IMAGE=$(sed -n '/^  gateway:/,/image:/s/^ *image: *//p' "$ROOT/docker-compose.yml")
INTERNAL_ISSUER=$(docker run --rm --network "${PROJECT}_default" "$IMAGE" wget -qO- \
    --post-data "grant_type=client_credentials&client_id=mock-cis&client_secret=$MOCK_CIS_CLIENT_SECRET" \
    http://keycloak:8080/realms/demo-utility/protocol/openid-connect/token \
  | python3 -I -c 'import sys,json,base64; t=json.load(sys.stdin)["access_token"].split(".")[1]; t+="="*(-len(t)%4); print(json.loads(base64.urlsafe_b64decode(t))["iss"])') \
  || INTERNAL_ISSUER="(no token inside the network)"
export INTERNAL_ISSUER

rc=0; python3 -I "$ROOT/tools/dev/test_realm.py" --live || rc=1

# Class 4: the live checks typed j.rivera@example.com into the login form and failed logins; no
# email, given or family name may reach Keycloak's log.
# Capture first, then grep: under pipefail, `logs | grep -q` reads a match as failure (SIGPIPE, 141).
KC_LOG=$(compose logs keycloak 2>&1)
if grep -qiE 'example\.com|Rivera|Patel' <<<"$KC_LOG"; then
  echo "FAIL Keycloak's log holds a sample email or name:"; grep -iE 'example\.com|Rivera|Patel' <<<"$KC_LOG" | head -3 | cut -c1-200; rc=1
else echo "ok   Keycloak's log holds no sample email or name after the logins"; fi
exit $rc
