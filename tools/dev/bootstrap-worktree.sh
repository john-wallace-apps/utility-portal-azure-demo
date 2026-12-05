#!/usr/bin/env bash
#
# bootstrap-worktree.sh — make a fresh worktree ready to build and run (NIS-2).
#   git worktree add ../wt/NIS-N -b NIS-N-<slug> main && cd ../wt/NIS-N && tools/dev/bootstrap-worktree.sh
# Copies .env from .env.example if missing (never overwrites one), installs the portal's packages,
# and warms the Maven cache on JDK 21 (skipped with a note if JDK 21 is not installed).
set -euo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$ROOT"

if [ -f .env ]; then echo "bootstrap: .env exists, kept"; else cp .env.example .env; echo "bootstrap: .env created from .env.example"; fi
echo "bootstrap: portal packages"
( cd apps/portal && npm ci --no-audit --no-fund --loglevel=error )
echo "bootstrap: Maven dependencies (JDK 21)"
tools/dev/mvn -q -B dependency:go-offline || echo "bootstrap: Maven step skipped (see the line above); the portal is ready"
echo "bootstrap: done. Run a lane's stack: tools/dev/lane-stack.sh up <lane>"
