#!/usr/bin/env bash
#
# ports.sh — THE port map: the one home of every host port a stack uses (NIS-2).
#
# A CONTRACT, not a default: lanes, tools/dev/chrome-debug.command (:5183), Keycloak redirect URIs
# (NIS-21) and the tunnel (NIS-24) depend on it. Never renumber a stack; a new stack goes on the END.
# .env.example and the README show the main block as copies of this file, and say so.
#
# Stack index N: main 0 · ui 1 · services 2 · data 3 · platform 4.
#   portal  5183+N      (main 5183, as chrome-debug.command opens)
#   others  17000 + N*100 + offset (main 17000-17027 … platform 17400-17427)
# Clear of Stocker (5173, 5175, 9000-9801, 9502, 9512), Shoebox (3000, 3100, 4000, 5174, 5433,
# 6100-6189, 9501, 9511), this project's board 9505 and debug Chrome 9515, and macOS AirPlay
# (5000, 7000).
#
# Source it, then: stack_index <stack> · stack_env <stack> (prints KEY=value lines for compose).

STACKS="main:0 ui:1 services:2 data:3 platform:4"

# name:offset, in the 17N00 block. Offset 13 is RESERVED, never reused: it was PAYMENT_PROCESSOR_PORT
# until NIS-48 (the processor is a run-once job, no web server).
PORT_OFFSETS="GATEWAY_PORT:0 KEYCLOAK_PORT:1 MAILPIT_UI_PORT:2 JAEGER_UI_PORT:3
ACCOUNT_SERVICE_PORT:10 MOCK_CIS_PORT:11 NOTIFICATION_WORKER_PORT:12
POSTGRES_PORT:20 KAFKA_PORT:21 AZURITE_BLOB_PORT:22 SFTP_PORT:23 MAILPIT_SMTP_PORT:24
SERVICEBUS_EMULATOR_PORT:25 OTLP_GRPC_PORT:26 OTLP_HTTP_PORT:27"

stack_index() {  # <stack> → its index, or nothing (exit 1)
  local pair
  for pair in $STACKS; do [ "${pair%%:*}" = "$1" ] && { echo "${pair##*:}"; return 0; }; done
  return 1
}

known_stacks() { local p out=""; for p in $STACKS; do out="$out ${p%%:*}"; done; echo "${out# }"; }

stack_host() { if [ "$1" = main ]; then echo localhost; else echo "$1.localhost"; fi; }

stack_env() {  # <stack> → the stack's port and host lines
  local n pair
  n=$(stack_index "$1") || return 1
  echo "STACK_HOST=$(stack_host "$1")"
  echo "PORTAL_PORT=$((5183 + n))"
  for pair in $PORT_OFFSETS; do echo "${pair%%:*}=$((17000 + n * 100 + ${pair##*:}))"; done
}
