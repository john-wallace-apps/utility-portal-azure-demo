#!/usr/bin/env bash
# test-ports.sh — the port map's guards (NIS-2). Exit 0 = all pass.
#   1. .env.example's port lines are exactly `stack_env main` (it is a copy; this keeps it honest).
#   2. No two stacks share a port, and no port is one the other projects on this machine use.
#   3. No compose service has a fixed container_name (each stack's project name gives the names).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
. "$ROOT/tools/dev/ports.sh"
fail=0; bad() { echo "FAIL: $*"; fail=1; }

want=$(stack_env main)
while IFS= read -r line; do
  grep -qxF "$line" "$ROOT/.env.example" || bad ".env.example is missing '$line' (copy of ports.sh)"
done <<<"$want"
VITE=$(grep '^VITE_API_BASE_URL=' "$ROOT/.env.example" | cut -d= -f2)
GW=$(echo "$want" | sed -n 's/^GATEWAY_PORT=//p')
[ "$VITE" = "http://localhost:$GW" ] || bad "VITE_API_BASE_URL ($VITE) is not the main gateway :$GW"
AUTH=$(grep '^VITE_OIDC_AUTHORITY=' "$ROOT/.env.example" | cut -d= -f2)
KC=$(echo "$want" | sed -n 's/^KEYCLOAK_PORT=//p')
[ "$AUTH" = "http://localhost:$KC/realms/demo-utility" ] || bad "VITE_OIDC_AUTHORITY ($AUTH) is not the main Keycloak :$KC realm"

TAKEN=" 3000 3100 4000 5000 5173 5174 5175 5433 7000 9501 9502 9503 9504 9505 9510 9511 9512 9513 9515 "
all=""
for s in $(known_stacks); do
  for p in $(stack_env "$s" | grep '_PORT=' | cut -d= -f2); do
    case "$all" in *" $p "*) bad "port $p used twice (stack $s)";; esac
    case "$TAKEN" in *" $p "*) bad "port $p ($s) belongs to another project";; esac
    { [ "$p" -ge 6100 ] && [ "$p" -le 6189 ]; } && bad "port $p ($s) is in Shoebox's lane blocks"
    { [ "$p" -ge 9000 ] && [ "$p" -le 9801 ]; } && bad "port $p ($s) is in Stocker's 9000-9801"
    all="$all $p "
  done
done
[ "$(stack_env main | sed -n 's/^PORTAL_PORT=//p')" = 5183 ] || bad "main portal is not 5183"

grep -nE '^[[:space:]]*container_name:' "$ROOT/docker-compose.yml" && bad "fixed container_name in docker-compose.yml"

[ $fail = 0 ] && echo "test-ports: all pass"
exit $fail
