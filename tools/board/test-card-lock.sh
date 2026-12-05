#!/usr/bin/env bash
# Tests for tools/board/card-lock (Stocker TASK-889; ported by NIS-1, case 13 added). Hermetic: a temp lock file (CARD_LOCK_FILE) and a temp
# "card". The edit under test is a deliberately slow read-modify-write, the shape of
# `backlog task edit --append-notes`, so the control case loses appends without the lock.
#   bash tools/board/test-card-lock.sh
set -u
here="$(cd "$(dirname "$0")" && pwd)"
LOCKCMD="$here/card-lock"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
export CARD_LOCK_FILE="$tmp/card.lock"; L="$CARD_LOCK_FILE"
fails=0
ok()   { echo "  ok   $1"; }
fail() { echo "  FAIL $1"; fails=$((fails + 1)); }

# read, pause, write back plus one line: what backlog's append does to the whole file
cat > "$tmp/rmw.sh" <<'EOF'
#!/usr/bin/env bash
content="$(cat "$1")"; sleep 0.3; printf '%s\n%s\n' "$content" "$2" > "$1"
EOF
chmod +x "$tmp/rmw.sh"
N=6

echo "card-lock (bash ${BASH_VERSION})"

# 1. CONTROL: without the lock, concurrent read-modify-writes lose notes (the 2026-10-10 TASK-588 loss).
echo "card" > "$tmp/c1"
for i in $(seq 1 $N); do "$tmp/rmw.sh" "$tmp/c1" "note-$i" & done; wait
got=$(grep -c '^note-' "$tmp/c1")
if [ "$got" -lt $N ]; then ok "control: without the lock $got of $N notes survive (the race is real)"; else fail "control: all $N survived; the test cannot show the race"; fi

# 2. With card-lock, every note survives.
echo "card" > "$tmp/c2"
for i in $(seq 1 $N); do "$LOCKCMD" "$tmp/rmw.sh" "$tmp/c2" "note-$i" & done; wait
got=$(grep -c '^note-' "$tmp/c2")
if [ "$got" -eq $N ]; then ok "with card-lock all $N of $N notes survive"; else fail "with card-lock only $got of $N survive"; fi
[ ! -e "$L" ] && ok "the lock is released after the last edit" || fail "lock left behind"

# 3. The command's exit status passes through, and a failing command still releases the lock.
"$LOCKCMD" sh -c 'exit 7'; rc=$?
[ $rc -eq 7 ] && ok "exit status passes through (7)" || fail "exit status $rc, wanted 7"
[ ! -e "$L" ] && ok "a failing command releases the lock" || fail "lock left after a failing command"

# 4. A stale lock (its pid is not running) is reclaimed, and the command runs.
sh -c 'exit 0' & dead=$!; wait $dead; echo $dead > "$L"
out=$("$LOCKCMD" echo ran 2>&1); rc=$?
[ $rc -eq 0 ] && echo "$out" | grep -q '^ran$' && echo "$out" | grep -q 'reclaimed a stale lock' \
  && ok "a dead holder's lock is reclaimed" || fail "stale lock not reclaimed: rc=$rc out=$out"

# 5. A reused pid (alive, but not card-lock) is stale too.
# The stand-in outlives the wait, so only the "not card-lock" check can reclaim it.
sleep 30 & other=$!; echo $other > "$L"
out=$(CARD_LOCK_WAIT=2 "$LOCKCMD" echo ran 2>&1); rc=$?; kill $other 2>/dev/null; wait $other 2>/dev/null
[ $rc -eq 0 ] && echo "$out" | grep -q '^ran$' && ok "a live pid that is not card-lock is reclaimed" || fail "reused pid not reclaimed: rc=$rc out=$out"

# 6. A LIVE holder is waited on, then refused with 75 and the command NOT run.
"$LOCKCMD" sleep 4 & holder=$!; sleep 0.5
out=$(CARD_LOCK_WAIT=1 "$LOCKCMD" sh -c "touch '$tmp/should-not-exist'" 2>&1); rc=$?
[ $rc -eq 75 ] && [ ! -e "$tmp/should-not-exist" ] && echo "$out" | grep -q 'BUSY' \
  && ok "a live holder past the wait refuses (75), nothing run" || fail "busy: rc=$rc out=$out"
wait $holder

# 7. A live holder that finishes inside the wait: the second command runs after it.
"$LOCKCMD" sleep 1 & holder=$!; sleep 0.3
CARD_LOCK_WAIT=10 "$LOCKCMD" true; rc=$?
wait $holder
[ $rc -eq 0 ] && ok "a waiter runs once the holder finishes" || fail "waiter rc=$rc"

# 9. The double-reclaim race (review r1 F1): a waiter that read a STALE holder finds, at its rename,
#    a FRESH live lock taken in between. It must put that lock back and keep waiting, never steal it.
"$LOCKCMD" sleep 6 & fresh=$!                              # a live card-lock, holding the real lock
sleep 0.5
sh -c 'exit 0' & dead=$!; wait $dead
echo $dead > "$L.dead"
# Make the waiter read the dead pid, then hand the lock back to $fresh just before its rename.
cp "$L" "$L.fresh"; cp "$L.dead" "$L"
out=$(CARD_LOCK_WAIT=1 CARD_LOCK_TEST_RACE="cp '$L.fresh' '$L'" "$LOCKCMD" sh -c "touch '$tmp/stolen'" 2>&1); rc=$?
[ $rc -eq 75 ] && [ ! -e "$tmp/stolen" ] && [ "$(cat "$L" 2>/dev/null)" = "$fresh" ] \
  && ok "a fresh lock met at the rename is put back, never stolen" || fail "race: rc=$rc lock=$(cat "$L" 2>/dev/null) fresh=$fresh out=$out"
wait $fresh; rm -f "$L.dead" "$L.fresh"

# 10. N waiters racing for ONE stale lock: every note survives (one reclaim, then turns).
sh -c 'exit 0' & dead=$!; wait $dead; echo $dead > "$L"
echo "card" > "$tmp/c3"
for i in $(seq 1 $N); do "$LOCKCMD" "$tmp/rmw.sh" "$tmp/c3" "note-$i" 2>/dev/null & done; wait
got=$(grep -c '^note-' "$tmp/c3")
[ "$got" -eq $N ] && ok "$N waiters racing for a stale lock: all $N notes survive" || fail "stale race: only $got of $N survive"

# 11. Release is pid-checked: a holder whose lock now names another pid leaves it alone.
"$LOCKCMD" sh -c "echo 4242424 > '$L'"
[ "$(cat "$L" 2>/dev/null)" = "4242424" ] && ok "release removes only the holder's own lock" || fail "release removed another's lock"
rm -f "$L"

# 12. An unusable lock path (a directory where the file should be) refuses at the deadline instead of
#     spinning (review r1 F4). An EMPTY file is not this case: shlock treats it as invalid and takes it.
mkdir "$L"
out=$(CARD_LOCK_WAIT=1 "$LOCKCMD" true 2>&1); rc=$?
[ $rc -eq 75 ] && ok "an unusable lock refuses at the deadline (75), never spins" || fail "unusable lock: rc=$rc out=$out"
rmdir "$L"
: > "$L"
"$LOCKCMD" true; rc=$?
[ $rc -eq 0 ] && ok "an empty lock file is taken (shlock: invalid lock)" || fail "empty lock: rc=$rc"
rm -f "$L"

# 13. NIS-1 addition (b): with no CARD_LOCK_FILE, main's checkout and a worktree take ONE lock, in the
#     git common dir. Two copies of card-lock (one per checkout, as on the real board) race edits of one card.
(
  unset CARD_LOCK_FILE
  repo="$tmp/repo"; wt="$tmp/wt"
  git init -q "$repo" && git -C "$repo" -c user.email=t@t -c user.name=t commit -q --allow-empty -m x
  git -C "$repo" worktree add -q "$wt" 2>/dev/null
  for d in "$repo" "$wt"; do mkdir -p "$d/tools/board"; cp "$LOCKCMD" "$d/tools/board/card-lock"; done
  common="$(cd "$repo" && cd "$(git rev-parse --git-common-dir)" && pwd)"
  echo "card" > "$tmp/c4"
  for i in $(seq 1 $N); do
    if [ $((i % 2)) -eq 0 ]; then d="$repo"; else d="$wt"; fi
    "$d/tools/board/card-lock" "$tmp/rmw.sh" "$tmp/c4" "note-$i" &
  done
  # While a worktree edit holds it, the lock file sits in the common dir, named for this repo.
  "$wt/tools/board/card-lock" sleep 1 & h=$!; sleep 0.3
  [ -s "$common/nis-card.lock" ] && echo "SEEN" > "$tmp/c4.seen"
  wait
  got=$(grep -c '^note-' "$tmp/c4")
  [ "$got" -eq $N ] && echo "$got" > "$tmp/c4.ok"
)
[ -s "$tmp/c4.seen" ] && ok "a worktree's lock lives in the git common dir (nis-card.lock)" || fail "worktree lock not in the common dir"
[ -s "$tmp/c4.ok" ] && ok "main and a worktree share one lock: all $N notes survive" || fail "main and worktree: notes lost ($(grep -c '^note-' "$tmp/c4") of $N)"

# 8. Usage.
"$LOCKCMD" 2>/dev/null; rc=$?
[ $rc -eq 2 ] && ok "no command is a usage error (2)" || fail "usage rc=$rc"

if [ $fails -eq 0 ]; then echo "PASS"; else echo "FAILED ($fails)"; exit 1; fi
