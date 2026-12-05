#!/usr/bin/env bash
# A: live card-lock holder. B: waiter that read a dead pid, then meets A's fresh lock at its rename,
# and puts it back through a slow ln. C: a plain waiter. Two holders at once = C runs while A runs.
set -u
LOCKCMD="$1"; S="$(cd "$(dirname "$0")" && pwd)"; t="$(mktemp -d)"
export CARD_LOCK_FILE="$t/card.lock"; L="$CARD_LOCK_FILE"
"$LOCKCMD" sh -c "touch '$t/A.start'; sleep 4; touch '$t/A.end'" & a=$!
sleep 0.5
sh -c 'exit 0' & d=$!; wait $d
cp "$L" "$t/fresh"; echo $d > "$L"
PATH="$S/bin:$PATH" CARD_LOCK_WAIT=3 CARD_LOCK_TEST_RACE="cp '$t/fresh' '$L'" "$LOCKCMD" true 2>/dev/null & b=$!
sleep 0.05
CARD_LOCK_WAIT=8 "$LOCKCMD" sh -c "[ -e '$t/A.end' ] && echo C-after-A || echo C-WHILE-A-HELD" & c=$!
wait $a $b $c 2>/dev/null
rm -rf "$t"
