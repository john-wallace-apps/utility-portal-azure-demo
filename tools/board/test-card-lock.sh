#!/usr/bin/env bash
# Tests for tools/board/card-lock (Stocker TASK-889; ported by NIS-1, case 13 added; NIS-36 moved it to a
# kernel flock and retired the pid-file cases). Hermetic: a temp lock file (CARD_LOCK_FILE) and a temp
# "card". The edit under test is a deliberately slow read-modify-write, the shape of
# `backlog task edit --append-notes`, so the control case loses appends without the lock. It also
# records any OVERLAP (a second edit inside while one runs), so two holders are caught directly, not
# only through lost notes.
#   bash tools/board/test-card-lock.sh
set -u
here="$(cd "$(dirname "$0")" && pwd)"
LOCKCMD="$here/card-lock"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
export CARD_LOCK_FILE="$tmp/card.lock"; L="$CARD_LOCK_FILE"
fails=0
ok()   { echo "  ok   $1"; }
fail() { echo "  FAIL $1"; fails=$((fails + 1)); }

# read, pause, write back plus one line: what backlog's append does to the whole file.
# mkdir is atomic: a second edit inside at once records an overlap in <card>.overlap.
cat > "$tmp/rmw.sh" <<'EOF'
#!/usr/bin/env bash
mkdir "$1.inside" 2>/dev/null || echo overlap >> "$1.overlap"
content="$(cat "$1")"; sleep 0.3; printf '%s\n%s\n' "$content" "$2" > "$1"
rmdir "$1.inside" 2>/dev/null
EOF
chmod +x "$tmp/rmw.sh"
N=6
# Is the lock free right now? Probe in lockf's fd form, which never deletes the file (the file form
# without -k would, and a deleted lock file splits the lock).
lock_free() { ( exec 8>>"$1"; lockf -s -t 0 8 ); }
inode() { stat -f %i "$1" 2>/dev/null; }

echo "card-lock (bash ${BASH_VERSION})"

# 1. CONTROL: without the lock, concurrent read-modify-writes lose notes (the 2026-10-10 TASK-588 loss).
echo "card" > "$tmp/c1"
for i in $(seq 1 $N); do "$tmp/rmw.sh" "$tmp/c1" "note-$i" & done; wait
got=$(grep -c '^note-' "$tmp/c1")
if [ "$got" -lt $N ]; then ok "control: without the lock $got of $N notes survive (the race is real)"; else fail "control: all $N survived; the test cannot show the race"; fi

# 2. With card-lock, every note survives, no edit overlaps another, and the lock is free afterwards.
#    The lock FILE stays (NIS-36: deleting it would split the lock).
echo "card" > "$tmp/c2"
for i in $(seq 1 $N); do "$LOCKCMD" "$tmp/rmw.sh" "$tmp/c2" "note-$i" & done; wait
got=$(grep -c '^note-' "$tmp/c2")
if [ "$got" -eq $N ] && [ ! -e "$tmp/c2.overlap" ]; then ok "with card-lock all $N of $N notes survive, no overlap"; else fail "with card-lock only $got of $N survive; overlaps: $(cat "$tmp/c2.overlap" 2>/dev/null | wc -l)"; fi
lock_free "$L" && ok "the lock is free after the last edit" || fail "lock still held after the last edit"
[ -f "$L" ] && ok "the lock file stays after release (never deleted)" || fail "the lock file was deleted on release"

# 3. The command's exit status passes through, and a failing command still releases the lock.
"$LOCKCMD" sh -c 'exit 7'; rc=$?
[ $rc -eq 7 ] && ok "exit status passes through (7)" || fail "exit status $rc, wanted 7"
lock_free "$L" && ok "a failing command releases the lock" || fail "lock held after a failing command"

# 4. A holder killed with SIGKILL mid-edit (the real stale lock) does not block the next editor.
#    (Replaces the pid-file cases: a dead pid, a reused pid. There are no pid files now.)
"$LOCKCMD" sleep 3 & holder=$!; sleep 0.5
kill -9 $holder; wait $holder 2>/dev/null
out=$(CARD_LOCK_WAIT=1 "$LOCKCMD" echo ran 2>&1); rc=$?
[ $rc -eq 0 ] && echo "$out" | grep -q '^ran$' && ok "a SIGKILLed holder frees the lock; the next editor runs" || fail "after a killed holder: rc=$rc out=$out"

# 5. A LIVE holder is waited on, then refused with 75 and the command NOT run.
"$LOCKCMD" sleep 4 & holder=$!; sleep 0.5
out=$(CARD_LOCK_WAIT=1 "$LOCKCMD" sh -c "touch '$tmp/should-not-exist'" 2>&1); rc=$?
[ $rc -eq 75 ] && [ ! -e "$tmp/should-not-exist" ] && echo "$out" | grep -q 'BUSY' \
  && ok "a live holder past the wait refuses (75), nothing run" || fail "busy: rc=$rc out=$out"
wait $holder

# 6. A live holder that finishes inside the wait: the second command runs after it.
"$LOCKCMD" sleep 1 & holder=$!; sleep 0.3
CARD_LOCK_WAIT=10 "$LOCKCMD" true; rc=$?
wait $holder
[ $rc -eq 0 ] && ok "a waiter runs once the holder finishes" || fail "waiter rc=$rc"

# 7. NIS-36's deterministic two-holder scenario (black box; fails on the pid-file card-lock, 3 of 3).
#    A holds the lock. B has read a stale lock and meets A's lock at its rename: the old design put it
#    back with `ln`, here slowed by a PATH shim. C waits. C must never run while A holds. The race
#    hook and the shim mean nothing to the flock design; the property they attack still holds.
mkdir -p "$tmp/slowbin"
printf '#!/bin/sh\nsleep 0.6; exec /bin/ln "$@"\n' > "$tmp/slowbin/ln"; chmod +x "$tmp/slowbin/ln"
rm -f "$tmp/A.end"
"$LOCKCMD" sh -c "sleep 4; touch '$tmp/A.end'" & a=$!
sleep 0.5
sh -c 'exit 0' & dead=$!; wait $dead
# B reads a dead pid from the lock file; its race hook then restores A's content before B's rename.
# (Rewriting the content in place keeps the inode, so the flock design does not notice.)
cp "$L" "$tmp/fresh" 2>/dev/null; echo $dead > "$L"
PATH="$tmp/slowbin:$PATH" CARD_LOCK_WAIT=3 CARD_LOCK_TEST_RACE="cp '$tmp/fresh' '$L'" "$LOCKCMD" true 2>/dev/null & b=$!
sleep 0.05
c_out=$(CARD_LOCK_WAIT=8 "$LOCKCMD" sh -c "[ -e '$tmp/A.end' ] && echo after || echo WHILE" 2>/dev/null)
wait $a $b 2>/dev/null
[ "$c_out" = "after" ] && ok "a waiter never enters while a live holder holds (put-back race)" || fail "two holders: C ran '$c_out' A held"

# 10. N waiters racing after ONE stale lock (a SIGKILLed holder): every note survives, no overlap.
"$LOCKCMD" sleep 3 & holder=$!; sleep 0.5; kill -9 $holder; wait $holder 2>/dev/null
echo "card" > "$tmp/c3"
for i in $(seq 1 $N); do "$LOCKCMD" "$tmp/rmw.sh" "$tmp/c3" "note-$i" 2>/dev/null & done; wait
got=$(grep -c '^note-' "$tmp/c3")
[ "$got" -eq $N ] && [ ! -e "$tmp/c3.overlap" ] && ok "$N waiters racing after a killed holder: all $N notes survive, no overlap" || fail "stale race: only $got of $N survive; overlaps: $(cat "$tmp/c3.overlap" 2>/dev/null | wc -l)"

# 11. The lock file is never deleted or replaced: same inode after a release and after a killed holder.
#     (Replaces "release is pid-checked": the way to release another's lock now is to delete the file.)
before=$(inode "$L")
"$LOCKCMD" true
"$LOCKCMD" sleep 3 & holder=$!; sleep 0.5; kill -9 $holder; wait $holder 2>/dev/null
"$LOCKCMD" true
[ -n "$before" ] && [ "$(inode "$L")" = "$before" ] && ok "the lock file keeps its inode across releases and a killed holder" || fail "lock file replaced: inode $before -> $(inode "$L")"

# 12. An unusable lock path (a directory where the file should be) refuses with 2, nothing run
#     (NIS-36: was 75 at the deadline; it is not "busy", so it fails closed at once).
rm -f "$L"; mkdir "$L"
out=$(CARD_LOCK_WAIT=1 "$LOCKCMD" sh -c "touch '$tmp/dir-ran'" 2>&1); rc=$?
[ $rc -eq 2 ] && [ ! -e "$tmp/dir-ran" ] && ok "an unusable lock path refuses (2), nothing run" || fail "unusable lock: rc=$rc out=$out"
rmdir "$L"

# 14. Fail closed: any lockf failure other than busy refuses (2) and runs nothing, never runs unlocked.
mkdir -p "$tmp/badbin"; printf '#!/bin/sh\nexit 64\n' > "$tmp/badbin/lockf"; chmod +x "$tmp/badbin/lockf"
out=$(PATH="$tmp/badbin:$PATH" "$LOCKCMD" sh -c "touch '$tmp/unlocked-ran'" 2>&1); rc=$?
[ $rc -eq 2 ] && [ ! -e "$tmp/unlocked-ran" ] && ok "an unexpected lockf failure refuses (2), nothing run" || fail "fail-open: rc=$rc out=$out"

# 15. A background child of the command does not keep the lock after card-lock exits (9>&-).
"$LOCKCMD" sh -c 'sleep 3 & exit 0'; sleep 0.2
lock_free "$L" && ok "a background child does not keep the board lock" || fail "a background child kept the lock"

# 16. A SIGTERM to card-lock alone (a tool timeout, a `kill <pid>`) does not free the lock while its
#     edit still runs: card-lock waits for the command, then exits (NIS-36 review r1 F2).
rm -f "$tmp/order"
"$LOCKCMD" sh -c "sleep 1.5; echo first-done >> '$tmp/order'" & holder=$!; sleep 0.4
kill -TERM $holder; sleep 0.1
CARD_LOCK_WAIT=5 "$LOCKCMD" sh -c "echo second-ran >> '$tmp/order'" 2>/dev/null
wait $holder 2>/dev/null; rc=$?
[ "$(head -1 "$tmp/order" 2>/dev/null)" = "first-done" ] && [ $rc -ne 0 ] \
  && ok "a TERMed card-lock keeps the lock until its edit ends (exit $rc)" || fail "TERM freed the lock mid-edit: order=$(tr '\n' ' ' < "$tmp/order") rc=$rc"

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
  # While a worktree edit holds it, the common dir's nis-card.flock is held (an fd-form probe is refused).
  "$wt/tools/board/card-lock" sleep 1 & h=$!; sleep 0.3
  [ -f "$common/nis-card.flock" ] && ! lock_free "$common/nis-card.flock" && echo "SEEN" > "$tmp/c4.seen"
  wait
  got=$(grep -c '^note-' "$tmp/c4")
  [ "$got" -eq $N ] && [ ! -e "$tmp/c4.overlap" ] && echo "$got" > "$tmp/c4.ok"
)
[ -s "$tmp/c4.seen" ] && ok "a worktree's lock lives in the git common dir (nis-card.flock)" || fail "worktree lock not in the common dir"
[ -s "$tmp/c4.ok" ] && ok "main and a worktree share one lock: all $N notes survive, no overlap" || fail "main and worktree: notes lost ($(grep -c '^note-' "$tmp/c4") of $N) or overlap"

# 8. Usage.
"$LOCKCMD" 2>/dev/null; rc=$?
[ $rc -eq 2 ] && ok "no command is a usage error (2)" || fail "usage rc=$rc"

# Retired by NIS-36 (John, 2026-12-05: "2. yes"): case 9 (a fresh lock met at the rename is put back)
# tested the rename-and-put-back reclaim, which no longer exists; case 7 above attacks the same race
# from outside. Case 11's pid-checked release became the inode check above.

if [ $fails -eq 0 ]; then echo "PASS"; else echo "FAILED ($fails)"; exit 1; fi
