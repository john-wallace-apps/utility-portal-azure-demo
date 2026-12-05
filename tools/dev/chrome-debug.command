#!/bin/bash
#
# chrome-debug.command — per-project debug Chrome for utility-portal-azure-demo
# ----------------------------------------------------------------------------
# Launches a dedicated Chrome with the DevTools remote-debugging port open on :9515 (this
# project's debug port, sibling of its 9505 backlog board; 9501-9504 and 9510-9513 are other projects' boards and tools), so
# this project's Claude Code agents (via the chrome-devtools MCP) can attach to read the console,
# inspect network frames, and drive the portal.
#
# Uses a SEPARATE profile folder (~/.chrome-debug-utility-portal) so it runs alongside your
# normal Chrome and the other projects' debug Chromes with no conflict. Log in once in this
# window (Keycloak locally, Entra on Azure); the login persists in this profile.
#
# Pairs with the local-scope `chrome-devtools` MCP server, added once from the repo root:
#   claude mcp add chrome-devtools --scope local -- npx chrome-devtools-mcp@latest --browser-url=http://127.0.0.1:9515
# Keep it 127.0.0.1, never `localhost`: `localhost` resolves to ::1 first, and another process on
# this machine may answer there (Shoebox learned this with :9511).
#
# ONE debug Chrome serves every lane (Shoebox TASK-800 pattern). Each lane opens its pages in its
# own window and cookie context — chrome-devtools MCP `new_page(url, isolatedContext: "<lane>")` —
# on its own host and port block (tools/dev/lane-stack.sh, NIS-2). The three --disable-* flags keep
# a window that is not in front drawing and its timers running at full speed; without them a
# background lane's page reads `hidden` and polls at ~1% speed. A Chrome already running keeps the
# flags it started with, so quit it and relaunch once to pick them up.
#
# Double-click (chmod +x) to launch. Opens the portal at PORTAL_URL (default: the main stack's
# portal on :5183, NIS-2's base port block). The stack must already be running.
# macOS: a .command file runs in Terminal; Chrome backgrounds and you can close the Terminal window.

PORT=9515
PROFILE="$HOME/.chrome-debug-utility-portal"
URL="${PORTAL_URL:-http://localhost:5183/}"

"/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
  --user-data-dir="$PROFILE" \
  --remote-debugging-port="$PORT" \
  --disable-backgrounding-occluded-windows \
  --disable-renderer-backgrounding \
  --disable-background-timer-throttling \
  "$URL" \
  >/dev/null 2>&1 &

exit 0
