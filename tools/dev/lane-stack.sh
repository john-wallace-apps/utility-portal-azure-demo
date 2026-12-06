#!/usr/bin/env bash
#
# lane-stack.sh — run a PRIVATE copy of the local stack for one lane (NIS-2; Shoebox lane-app.sh shape).
#
# Each stack gets its own compose project (upd-<stack>: its own containers, network and volumes, so
# its own database and topics), its own port block (tools/dev/ports.sh) and its own hostname,
# http://<lane>.localhost:<port>. Cookies are scoped by HOST, not port (RFC 6265), so a hostname per
# lane is what stops two lanes signing each other out; Chrome resolves *.localhost to loopback.
# Each lane starts only what its profile needs: ui nothing (MSW) · data postgres, kafka, azurite,
# sftp, keycloak, mock-cis, payment-watcher (posts a dropped payment file; NIS-59) · services postgres, kafka, keycloak · platform and main everything.
#
# Run it from the lane's OWN bootstrapped worktree (tools/dev/bootstrap-worktree.sh): it builds and
# serves the code of the checkout it lives in.
#
# Usage:
#   lane-stack.sh up <stack>              start it; refuses if any port of its block is taken
#   lane-stack.sh down <stack> [--wipe]   stop it; --wipe also deletes its volumes (database, topics)
#   lane-stack.sh status <stack>          ports, listeners, containers
#   lane-stack.sh env <stack>             print the stack's env (source it to run a service on the host)
# Stacks: main ui services data platform.
# In market hours run one full stack at most (README "Running alongside live trading").
#
# Exit: 0 ok · 1 refused or failed (the line says why) · 2 usage.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)"
. "$ROOT/tools/dev/ports.sh"
STATE_BASE="${LANE_STACK_STATE_DIR:-$HOME/.utility-portal/stacks}"

die()   { echo "lane-stack: $*" >&2; exit 1; }
usage() { echo "lane-stack: $*" >&2; echo "usage: lane-stack.sh up|down|status|env <stack> · down <stack> --wipe   (stacks: $(known_stacks))" >&2; exit 2; }

# Validate FIRST: the project name, state dir and ports are all built from the stack name.
need_stack() {
  [ -n "${1:-}" ] || usage "no stack given"
  stack_index "$1" >/dev/null || usage "unknown stack '$1'"
}

project()  { echo "upd-$1"; }
profile()  { case "$1" in main|platform) echo all;; *) echo "$1";; esac; }
has_containers() { [ "$1" != ui ]; }

env_file() {  # <stack> → writes and prints the path of the stack's env file (ports win over .env)
  local s="$1" f="$STATE_BASE/$1/stack.env" host gw kc
  mkdir -p "$STATE_BASE/$s"
  host=$(stack_host "$s"); gw=$(stack_env "$s" | sed -n 's/^GATEWAY_PORT=//p'); kc=$(stack_env "$s" | sed -n 's/^KEYCLOAK_PORT=//p')
  { stack_env "$s"; echo "COMPOSE_PROFILES=$(profile "$s")"; echo "COMPOSE_PROJECT_NAME=$(project "$s")"
    echo "VITE_API_BASE_URL=http://$host:$gw"; echo "VITE_OIDC_AUTHORITY=http://$host:$kc/realms/demo-utility"; } >"$f"
  echo "$f"
}

compose() {  # <stack> <args...>
  local s="$1"; shift
  # Shell-exported values beat --env-file in compose, so drop every stack variable first (a sourced
  # `env <other stack>` would otherwise bind another block's ports).
  local v; for v in $(stack_env "$s" | cut -d= -f1) COMPOSE_PROFILES COMPOSE_PROJECT_NAME VITE_API_BASE_URL VITE_OIDC_AUTHORITY; do unset "$v"; done
  docker compose -p "$(project "$s")" -f "$ROOT/docker-compose.yml" \
    --env-file "$ROOT/.env" --env-file "$(env_file "$s")" "$@"
}

need_lsof() { command -v lsof >/dev/null 2>&1 || die "lsof not found: cannot tell a free port from one it cannot see"; }
listener() {  # <port> → "pid command" of whatever LISTENS on it
  local pid
  pid=$(lsof -nP -iTCP:"$1" -sTCP:LISTEN -t 2>/dev/null | head -1) || true
  [ -n "$pid" ] && echo "$pid $(ps -o command= -p "$pid" 2>/dev/null | cut -c1-80)"
  return 0
}

# A pid file is trusted only if that pid still runs from this checkout's portal, so a recycled pid
# is never killed.
ours() {
  local cwd
  kill -0 "$1" 2>/dev/null || return 1
  cwd=$(lsof -a -p "$1" -d cwd -Fn 2>/dev/null | sed -n 's/^n//p' | head -1)
  [ "$cwd" = "$ROOT/apps/portal" ]
}

docker_memory_note() {
  local mem
  mem=$(docker info --format '{{.MemTotal}}' 2>/dev/null) || die "Docker is not running"
  [ "$mem" -ge 7500000000 ] || echo "lane-stack: note: Docker has $((mem / 1048576)) MB; the stack is capped for 8 GB (README)" >&2
}

cmd_up() {
  need_stack "${1:-}"; need_lsof; local s="$1" p held portal f
  [ -f "$ROOT/.env" ] && [ -d "$ROOT/apps/portal/node_modules" ] \
    || die "$ROOT is not bootstrapped (no .env or portal node_modules): run tools/dev/bootstrap-worktree.sh"
  for p in $(stack_env "$s" | grep '_PORT=' | cut -d= -f2); do
    held=$(listener "$p")
    [ -z "$held" ] || die "port $p ($s's block) is taken by: $held. Run 'lane-stack.sh status $s', or 'down $s'"
  done
  f=$(env_file "$s")
  if has_containers "$s"; then
    docker_memory_note
    echo "lane-stack: $s: containers (project $(project "$s"), profile $(profile "$s"))"
    compose "$s" up -d --build --wait || die "compose up failed: see 'lane-stack.sh status $s'; 'down $s' cleans up"
  fi
  portal=$(sed -n 's/^PORTAL_PORT=//p' "$f")
  echo "lane-stack: $s: portal :$portal"
  set -a; . "$f"; set +a
  set -m
  ( cd "$ROOT/apps/portal" && exec nohup npx vite --port "$portal" --strictPort ) >"$STATE_BASE/$s/portal.log" 2>&1 &
  echo $! >"$STATE_BASE/$s/portal.pid"
  set +m
  local i; for i in $(seq 1 60); do curl -fsS -o /dev/null "http://127.0.0.1:$portal/" 2>/dev/null && break; sleep 1; done
  curl -fsS -o /dev/null "http://127.0.0.1:$portal/" || { tail -20 "$STATE_BASE/$s/portal.log" >&2; die "portal did not answer on :$portal"; }
  urls "$s"
}

urls() {
  local s="$1" h; h=$(stack_host "$s")
  set -a; . "$STATE_BASE/$s/stack.env"; set +a
  echo; echo "lane-stack: $s is up"
  echo "  portal    http://$h:$PORTAL_PORT/"
  if has_containers "$s"; then
    [ "$(profile "$s")" = all ] && echo "  gateway   http://$h:$GATEWAY_PORT/  (health: /account-service/actuator/health)"
    [ "$s" != data ] && echo "  keycloak  http://$h:$KEYCLOAK_PORT/"
    [ "$(profile "$s")" = all ] && echo "  mailpit   http://$h:$MAILPIT_UI_PORT/   jaeger http://$h:$JAEGER_UI_PORT/"
    echo "  postgres  127.0.0.1:$POSTGRES_PORT   kafka 127.0.0.1:$KAFKA_PORT"
  fi
  echo "  browser   chrome-devtools new_page(url, isolatedContext: \"$s\")"
  echo "  stop      tools/dev/lane-stack.sh down $s"
}

cmd_down() {
  need_stack "${1:-}"; local s="$1" wipe="${2:-}" pid pf="$STATE_BASE/$1/portal.pid"
  [ -z "$wipe" ] || [ "$wipe" = --wipe ] || usage "unknown option '$wipe'"
  if [ -f "$pf" ]; then
    pid=$(cat "$pf")
    if ours "$pid"; then kill -- "-$pid" 2>/dev/null || kill "$pid" 2>/dev/null || true; echo "lane-stack: $s: portal stopped"; fi
    rm -f "$pf"
  fi
  # The portal port is this stack's by contract, so a Vite left on it from ANOTHER checkout (worktrees
  # are per card) is stopped too. Anything that is not a Vite is never killed: it is named instead.
  need_lsof; local port lpid
  port=$(stack_env "$s" | sed -n 's/^PORTAL_PORT=//p')
  lpid=$(lsof -nP -iTCP:"$port" -sTCP:LISTEN -t 2>/dev/null | head -1) || true
  if [ -n "$lpid" ]; then
    if ps -o command= -p "$lpid" | grep -q 'vite'; then
      kill -- "-$(ps -o pgid= -p "$lpid" | tr -d ' ')" 2>/dev/null || kill "$lpid" 2>/dev/null || true
      echo "lane-stack: $s: portal on :$port stopped (pid $lpid)"
    else
      echo "lane-stack: $s: port $port is held by something that is not a Vite, left running: $(listener "$port")" >&2
    fi
  fi
  if has_containers "$s"; then
    if [ "$wipe" = --wipe ]; then compose "$s" --profile all --profile servicebus-emulator down -v; else compose "$s" --profile all --profile servicebus-emulator down; fi
  fi
  echo "lane-stack: $s is down"
}

cmd_status() {
  need_stack "${1:-}"; need_lsof; local s="$1" line name p held
  echo "lane-stack: $s (project $(project "$s"), host $(stack_host "$s"), profile $(profile "$s"))"
  while IFS= read -r line; do
    name=${line%%=*}; p=${line#*=}
    case "$name" in *_PORT) held=$(listener "$p"); printf '  %-26s %-6s %s\n' "$name" "$p" "${held:-free}";; esac
  done < <(stack_env "$s")
  has_containers "$s" && compose "$s" ps
  return 0
}

case "${1:-}" in
  up)     shift; cmd_up "$@";;
  down)   shift; cmd_down "$@";;
  status) shift; cmd_status "$@";;
  env)    shift; need_stack "${1:-}"; cat "$(env_file "$1")";;
  *)      usage "unknown command '${1:-}'";;
esac
