#!/bin/bash
# install-board-agent.sh — run this repo's Backlog.md board as a macOS LaunchAgent, the way Stocker,
# Shoebox, Userbase and the backup project run theirs (com.<project>.backlog-browser). Idempotent.
#
#   tools/board/install-board-agent.sh              install or re-install, then check it is listening
#   tools/board/install-board-agent.sh --uninstall  stop it and remove the plist
#
# The port is backlog/config.yml's default_port (9505: 9501-9504 are the other projects' boards).
# node and the backlog CLI are resolved NOW, from this shell, and written into the plist as absolute
# paths (launchd has no nvm), exactly as Stocker's plist does. Re-run this after switching node
# versions or upgrading backlog.md.
#
# Not adopted from Stocker: its hourly memory guard (board-restart-guard.sh). Stocker's board leaked
# to 30 GB over 11 days; this board lives four days. If its footprint grows past ~2 GB, restart it:
#   launchctl kickstart -k gui/$(id -u)/com.utility-portal.backlog-browser
set -eu
LABEL=com.utility-portal.backlog-browser
ROOT=$(cd "$(dirname "$0")/../.." && pwd -P)
PLIST=$HOME/Library/LaunchAgents/$LABEL.plist
LOG=$HOME/Library/Logs/backlog-browser-utility-portal.log
DOMAIN=gui/$(id -u)

case "$ROOT" in */wt/*|*/.claude/worktrees/*)
  echo "REFUSED: install from the main checkout, not a worktree ($ROOT)" >&2; exit 1 ;; esac

if [ "${1:-}" = "--uninstall" ]; then
  launchctl bootout "$DOMAIN/$LABEL" 2>/dev/null || true
  rm -f "$PLIST"
  echo "removed $LABEL"
  exit 0
fi

PORT=$(sed -n 's/^default_port:[[:space:]]*\([0-9][0-9]*\).*/\1/p' "$ROOT/backlog/config.yml")
[ -n "$PORT" ] || { echo "REFUSED: no default_port in backlog/config.yml" >&2; exit 1; }
NODE=$(command -v node) || { echo "REFUSED: node not on PATH" >&2; exit 1; }
CLI="$(npm root -g)/backlog.md/cli.js"
[ -f "$CLI" ] || { echo "REFUSED: $CLI not found (npm i -g backlog.md)" >&2; exit 1; }

# Another process on the port (not our own agent) means a clash: refuse rather than fight it.
holder=$(lsof -nP -t -iTCP:"$PORT" -sTCP:LISTEN 2>/dev/null | head -1 || true)
ours=$(launchctl list "$LABEL" 2>/dev/null | awk -F'= ' '/"PID"/ { gsub(/[^0-9]/, "", $2); print $2 }' || true)
if [ -n "$holder" ] && [ "$holder" != "$ours" ] && [ "$(ps -o ppid= -p "$holder" | tr -d ' ')" != "$ours" ]; then
  echo "REFUSED: port $PORT is held by pid $holder ($(ps -o comm= -p "$holder")); pick another default_port" >&2
  exit 1
fi

mkdir -p "$(dirname "$PLIST")" "$(dirname "$LOG")"
cat > "$PLIST.new" <<EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
	<key>EnvironmentVariables</key>
	<dict>
		<key>PATH</key>
		<string>$(dirname "$NODE"):/usr/bin:/bin:/usr/local/bin</string>
	</dict>
	<key>KeepAlive</key>
	<true/>
	<key>Label</key>
	<string>$LABEL</string>
	<key>ProgramArguments</key>
	<array>
		<string>$NODE</string>
		<string>$CLI</string>
		<string>browser</string>
		<string>--port</string>
		<string>$PORT</string>
		<string>--no-open</string>
	</array>
	<key>RunAtLoad</key>
	<true/>
	<key>StandardErrorPath</key>
	<string>$LOG</string>
	<key>StandardOutPath</key>
	<string>$LOG</string>
	<key>WorkingDirectory</key>
	<string>$ROOT</string>
</dict>
</plist>
EOF
plutil -lint "$PLIST.new" >/dev/null
mv -f "$PLIST.new" "$PLIST"

# bootout is asynchronous: bootstrapping while the old copy is still being torn down fails with
# "Bootstrap failed: 5: Input/output error". Wait for it to be gone, then bootstrap with retries.
launchctl bootout "$DOMAIN/$LABEL" 2>/dev/null || true
for _ in $(seq 1 20); do launchctl print "$DOMAIN/$LABEL" >/dev/null 2>&1 || break; sleep 0.5; done
for try in 1 2 3; do
  launchctl bootstrap "$DOMAIN" "$PLIST" 2>/dev/null && break
  [ "$try" = 3 ] && { echo "FAILED: launchctl bootstrap $DOMAIN $PLIST (3 tries)" >&2; exit 1; }
  sleep 2
done

# Read it back: the board must be LISTENING on its port (Stocker TASK-1212: a board can come up on
# the next free port instead and look fine).
for _ in $(seq 1 20); do
  if lsof -nP -iTCP:"$PORT" -sTCP:LISTEN >/dev/null 2>&1 && launchctl list "$LABEL" >/dev/null 2>&1; then
    echo "OK: $LABEL listening on http://localhost:$PORT (log: $LOG)"
    exit 0
  fi
  sleep 1
done
echo "FAILED: $LABEL is not listening on :$PORT after 20 s; see $LOG" >&2
exit 1
