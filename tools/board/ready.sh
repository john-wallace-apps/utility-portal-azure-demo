#!/usr/bin/env bash
# ready.sh: a lane's cards that can be taken now, in QUEUE order (ordinal ascending; top = next), NIS-1.
# A card is ready when its status is the lane and every id in its `dependencies:` is a card in Done.
# A dependency with no card file holds the card back and is named on stderr.
#   tools/board/ready.sh Platform        # UI | Services | Data | Platform | Deploy
#   tools/board/ready.sh Services 1      # the top one only
# Reads main's checkout's board when run from a worktree (the board John drags lives there).
set -euo pipefail
lane="${1:?usage: ready.sh <UI|Services|Data|Platform|Deploy> [N]}"; limit="${2:-0}"
here="$(cd "$(dirname "$0")" && pwd)"
common="$(git -C "$here" rev-parse --path-format=absolute --git-common-dir)"
board="${READY_BOARD_DIR:-$(dirname "$common")/backlog/tasks}"
python3 "$here/frontmatter.py" ready "$board" "$lane" "$limit"
