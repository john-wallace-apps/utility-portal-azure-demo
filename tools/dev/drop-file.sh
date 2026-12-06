#!/bin/bash
# Drop a bank payment file into the local pipeline over SFTP, the way the bank would (NIS-20), and wait
# for the watcher to say what happened to it.
#
#   tools/dev/drop-file.sh [--stack <stack>] <file>      stack: main (default), data, platform, ...
#
# The put goes to the stack's sftp service (rclone serving SFTP onto Azurite's payments-inbox). It
# uploads as `.NAME.part` and renames when complete: the watcher only takes PAY-YYYYMMDD.csv names, so a
# half-written file is never read. Then it waits up to DROP_WAIT seconds (60) for payment-watcher's
# outcome line and prints one of:
#   ARCHIVED <name>                 the run finished (or was a duplicate run); the file is in payments-archive
#   LEFT IN INBOX <name> (exit=1)   work left undone (e.g. the CIS refused); the watcher retries it
#   NO OUTCOME after <n>s           is payment-watcher running? (`docker compose ps`)
# Exit: 0 archived · 1 refused, failed or left in the inbox · 2 usage.
# bash 3.2 (macOS) compatible. Needs /usr/bin/expect (macOS has it): sftp reads its password from the
# terminal only. The host key check is skipped because the target is always 127.0.0.1 and rclone makes a
# new key each time the container is recreated.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd -P)"
usage() { echo "usage: drop-file.sh [--stack <stack>] <file>" >&2; exit 2; }

stack=main
if [ "${1:-}" = --stack ]; then [ $# -ge 2 ] || usage; stack="$2"; shift 2; fi
[ $# -eq 1 ] || usage
file="$1"
[ -f "$file" ] || { echo "drop-file: no such file: $file" >&2; exit 1; }
name="$(basename "$file")"
if ! printf '%s' "$name" | grep -Eq '^PAY-[0-9]{8}\.csv$'; then
  echo "drop-file: refused: the bank's files are named PAY-YYYYMMDD.csv (docs/contracts/payment-file.md), not '$name'" >&2
  exit 1
fi
command -v expect >/dev/null || { echo "drop-file: needs expect (/usr/bin/expect on macOS)" >&2; exit 1; }

envval() {  # <key>: the shell's value, else the stack's env, else .env, else .env.example
  local v="${!1:-}"
  if [ -z "$v" ] && [ "$stack" != main ]; then v=$("$ROOT/tools/dev/lane-stack.sh" env "$stack" | sed -n "s/^$1=//p" | tail -1); fi
  if [ -z "$v" ] && [ -f "$ROOT/.env" ]; then v=$(sed -n "s/^$1=//p" "$ROOT/.env" | tail -1); fi
  if [ -z "$v" ]; then v=$(sed -n "s/^$1=//p" "$ROOT/.env.example" | tail -1); fi
  printf '%s' "$v"
}
port=$(envval SFTP_PORT); pass=$(envval SFTP_PASSWORD)
if [ "$stack" = main ]; then project=$(envval COMPOSE_PROJECT_NAME); else project="upd-$stack"; fi
[ -n "$port" ] && [ -n "$pass" ] || { echo "drop-file: SFTP_PORT or SFTP_PASSWORD is not set" >&2; exit 1; }

watcher=$(docker ps -q --filter "label=com.docker.compose.project=$project" \
  --filter "label=com.docker.compose.service=payment-watcher" | head -1)
since=$(date -u +%Y-%m-%dT%H:%M:%SZ)

# The password goes to expect through the environment, never on a command line.
DROP_FILE="$file" DROP_NAME="$name" DROP_PORT="$port" DROP_PASS="$pass" /usr/bin/expect -f - <<'EXP' || { echo "drop-file: the sftp put failed" >&2; exit 1; }
set timeout 60
log_user 0
# Every expect below is a multi-line block: a one-line braced block is read as ONE literal pattern.
proc step {pattern} {
  expect {
    -re {(?n)^(Couldn't|remote |Permission denied|[^\r\n]*: (Failure|No such file))} { exit 1 }
    -re $pattern {}
    timeout { exit 1 }
    eof { exit 1 }
  }
}
spawn sftp -q -o StrictHostKeyChecking=no -o UserKnownHostsFile=/dev/null -o LogLevel=ERROR -P $env(DROP_PORT) demo@127.0.0.1
step "(?i)password:"
send -- "$env(DROP_PASS)\r"
step "sftp> $"
send -- "put \"$env(DROP_FILE)\" \".$env(DROP_NAME).part\"\r"
step "sftp> $"
send -- "rename \".$env(DROP_NAME).part\" \"$env(DROP_NAME)\"\r"
step "sftp> $"
send -- "bye\r"
expect {
  eof {}
  timeout { exit 1 }
}
EXP
echo "drop-file: put $name to $project's sftp (port $port)"

if [ -z "$watcher" ]; then echo "NO OUTCOME: no payment-watcher running in $project"; exit 1; fi
wait="${DROP_WAIT:-60}"; i=0
while [ "$i" -lt "$wait" ]; do
  line=$(docker logs --since "$since" "$watcher" 2>&1 | grep "watcher: file=$name " | tail -1 || true)
  case "$line" in
    *outcome=ARCHIVED*) echo "ARCHIVED $name"; exit 0 ;;
    *outcome=LEFT_IN_INBOX*) echo "LEFT IN INBOX $name (exit=1): the watcher retries it; see its log"; exit 1 ;;
  esac
  sleep 1; i=$((i + 1))
done
echo "NO OUTCOME after ${wait}s (is payment-watcher running? docker compose -p $project ps)"
exit 1
