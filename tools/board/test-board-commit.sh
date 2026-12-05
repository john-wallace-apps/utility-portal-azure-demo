#!/usr/bin/env bash
# Tests for tools/board/board-commit.sh (NIS-1 round 4). Hermetic: a temporary bare "origin", a
# "root" clone (the shared checkout) and a "peer" clone (another machine pushing to origin). The
# script and card-lock are copied into root, as on the real board.
#   bash tools/board/test-board-commit.sh
set -u
here="$(cd "$(dirname "$0")" && pwd)"
tmp="$(mktemp -d)"; trap 'rm -rf "$tmp"' EXIT
unset CARD_LOCK_FILE
fails=0
ok()   { echo "  ok   $1"; }
fail() { echo "  FAIL $1"; fails=$((fails + 1)); }
G() { git -c user.email=t@t -c user.name=t "$@"; }

setup() {   # fresh origin, root, peer; root has the script
  rm -rf "$tmp/o.git" "$tmp/root" "$tmp/peer"
  git init -q --bare "$tmp/o.git"
  git clone -q "$tmp/o.git" "$tmp/root" 2>/dev/null
  cd "$tmp/root"; git checkout -q -b main
  mkdir -p backlog/tasks tools/board
  printf 'id: NIS-1\nstatus: Platform\n' > "backlog/tasks/nis-1 - a.md"
  printf 'id: NIS-2\nstatus: UI\n' > "backlog/tasks/nis-2 - b.md"
  printf 'id: NIS-3\nstatus: Data\n' > "backlog/tasks/nis-3 - c.md"
  G add . && G commit -qm init && git push -q origin main
  cp "$here/board-commit.sh" "$here/card-lock" tools/board/
  git clone -q -b main "$tmp/o.git" "$tmp/peer"
  cd "$tmp/root"
}
run() { out="$(cd "$tmp/root" && GIT_AUTHOR_NAME=t GIT_AUTHOR_EMAIL=t@t GIT_COMMITTER_NAME=t GIT_COMMITTER_EMAIL=t@t \
         CARD_LOCK_WAIT="${WAIT:-30}" tools/board/board-commit.sh "$@" 2>&1)"; rc=$?; }
origin_has() { git -C "$tmp/root" fetch -q origin main && git -C "$tmp/root" show "origin/main:$1" | grep -qx "$2"; }
A="backlog/tasks/nis-1 - a.md"; B="backlog/tasks/nis-2 - b.md"; C="backlog/tasks/nis-3 - c.md"

echo "board-commit (bash ${BASH_VERSION})"

# 1. Happy path: one card, committed alone, verified on origin.
setup; sed -i '' 's/Platform/In Progress/' "$A"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 0 ] && echo "$out" | grep -q '^PUSHED' && origin_has "$A" 'status: In Progress' \
  && ok "commits one card and reports PUSHED only once origin has it" || fail "happy: rc=$rc $out"

# 2. Other lanes' staged and dirty files stay out of the commit and survive it.
setup; sed -i '' 's/Platform/In Progress/' "$A"; sed -i '' 's/UI/In Progress/' "$B"; git add "$B"; echo 'note' >> "$C"
run "NIS-1: board – In Progress" "$A"
files="$(git -C "$tmp/root" show --name-only --format= HEAD)"
[ $rc -eq 0 ] && [ "$files" = "$A" ] && git -C "$tmp/root" diff --cached --quiet -- "$B"; staged_b=$?
[ $rc -eq 0 ] && [ "$files" = "$A" ] && [ $staged_b -ne 0 ] && grep -q note "$tmp/root/$C" \
  && ok "only the named card is committed; another lane's staged and dirty files survive" || fail "isolation: rc=$rc files=$files $out"

# 3. Rejected, then retried: a peer pushed first; it rebases (autostash, with a dirty peer file) and pushes.
setup; (cd "$tmp/peer" && sed -i '' 's/Data/Done/' "$C" && G commit -qam peer && git push -q origin main)
sed -i '' 's/Platform/In Progress/' "$A"; echo 'dirty' >> "$B"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 0 ] && echo "$out" | grep -q 'rejected' && echo "$out" | grep -q '^PUSHED' \
  && origin_has "$A" 'status: In Progress' && origin_has "$C" 'status: Done' && grep -q dirty "$tmp/root/$B" \
  && ok "a rejected push rebases and retries; both commits on origin; the dirty file survives" || fail "retry: rc=$rc $out"

# 4. Mistyped path: stops, nothing committed, no PUSHED.
setup; before="$(git rev-parse HEAD)"
run "NIS-1: board – x" "backlog/tasks/nis-01 - a.md"
[ $rc -eq 1 ] && ! echo "$out" | grep -q PUSHED && echo "$out" | grep -q "no file" && [ "$(git rev-parse HEAD)" = "$before" ] \
  && ok "a mistyped path stops (1), nothing committed, never PUSHED" || fail "typo: rc=$rc $out"

# 5. Nothing to commit (the edit never ran): stops, never PUSHED.
setup
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 1 ] && ! echo "$out" | grep -q PUSHED && echo "$out" | grep -q 'the edit did not run' \
  && ok "no change and no unpushed commit stops (1), never PUSHED" || fail "nothing: rc=$rc $out"

# 6. card-lock busy: a live holder past the wait; exit 75, nothing run, never PUSHED.
setup; sed -i '' 's/Platform/In Progress/' "$A"
"$tmp/root/tools/board/card-lock" sleep 4 & holder=$!; sleep 0.5
WAIT=1 run "NIS-1: board – In Progress" "$A"
wait $holder
[ $rc -eq 75 ] && ! echo "$out" | grep -q PUSHED && [ -n "$(git -C "$tmp/root" status --porcelain -- "$A")" ] \
  && ok "a busy board lock refuses (75), nothing committed, never PUSHED" || fail "busy: rc=$rc $out"

# 7. Rebase stop: the peer changed the SAME card; the rebase conflicts, is aborted, and it stops.
setup; (cd "$tmp/peer" && sed -i '' 's/Platform/Later/' "$A" && G commit -qam peer && git push -q origin main)
sed -i '' 's/Platform/In Progress/' "$A"
run "NIS-1: board – In Progress" "$A"
common="$(git -C "$tmp/root" rev-parse --absolute-git-dir)"
[ $rc -eq 1 ] && ! echo "$out" | grep -q PUSHED && echo "$out" | grep -q 'rebase onto origin/main stopped' \
  && [ ! -d "$common/rebase-merge" ] && [ ! -d "$common/rebase-apply" ] && [ "$(git -C "$tmp/root" symbolic-ref --short HEAD)" = main ] \
  && origin_has "$A" 'status: Later' \
  && ok "a rebase that stops is aborted (root not mid-rebase, still on main), stops (1), never PUSHED" || fail "rebase stop: rc=$rc $out"

# 8. Re-run after a failed push: the unpushed commit is pushed and verified.
setup; sed -i '' 's/Platform/In Progress/' "$A"; G commit -qm "local only" -- "$A"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 0 ] && echo "$out" | grep -q 'pushing the unpushed commit' && echo "$out" | grep -q '^PUSHED' && origin_has "$A" 'status: In Progress' \
  && ok "a re-run pushes the earlier unpushed commit and verifies it" || fail "rerun: rc=$rc $out"

# 9. A push error that is not a rejection (origin unreachable) stops; never PUSHED.
setup; sed -i '' 's/Platform/In Progress/' "$A"; git -C "$tmp/root" remote set-url --push origin "$tmp/nowhere.git"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 1 ] && ! echo "$out" | grep -q PUSHED && echo "$out" | grep -q 'not a rejection' \
  && ok "a push error that is not a rejection stops (1), never PUSHED" || fail "push error: rc=$rc $out"

# 10. Not on main: stops before committing.
setup; git -C "$tmp/root" checkout -q -b other; sed -i '' 's/Platform/In Progress/' "$A"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 1 ] && echo "$out" | grep -q "not main" && ok "a checkout not on main stops (1)" || fail "branch: rc=$rc $out"

# 12. F1 (round 4): an autostash conflict leaves another lane's card unmerged (UU, with markers). Every
#     later board-commit refuses, so the markers are never pushed, whichever card it names.
setup; echo 'drag in progress' >> "$B"                                     # another lane's uncommitted edit
(cd "$tmp/peer" && sed -i '' 's/UI/Later/' "$B" && G commit -qam peer && git push -q origin main)
sed -i '' 's/Platform/In Progress/' "$A"
run "NIS-1: board – In Progress" "$A"
first="$out"
[ -n "$(git -C "$tmp/root" diff --name-only --diff-filter=U)" ] && grep -q '^<<<<<<<' "$tmp/root/$B"; setup_ok=$?
run "NIS-2: board – x" "$B"
b_out="$out"; b_rc=$rc
sed -i '' 's/In Progress/Done/' "$C"; run "NIS-3: board – x" "$C"; c_rc=$rc
if git -C "$tmp/root" fetch -q origin main && git -C "$tmp/root" show "origin/main:$B" | grep -q '^<<<<<<<'; then markers=yes; else markers=no; fi
[ $setup_ok -eq 0 ] && echo "$first" | grep -q 'conflicts in' && [ $b_rc -eq 1 ] && echo "$b_out" | grep -q 'unresolved conflicts' \
  && ! echo "$b_out" | grep -q PUSHED && [ $c_rc -eq 1 ] && [ "$markers" = no ] \
  && ok "an unmerged card in the root refuses every board-commit (1); conflict markers never reach origin" \
  || fail "unmerged: setup=$setup_ok b_rc=$b_rc c_rc=$c_rc markers=$markers first=$first b=$b_out"

# 13. F2: a stopped rebase names the conflicted file and the commits still local.
setup; (cd "$tmp/peer" && sed -i '' 's/Platform/Later/' "$A" && G commit -qam peer && git push -q origin main)
sed -i '' 's/Platform/In Progress/' "$A"
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 1 ] && echo "$out" | grep -q "conflicted: $A" && echo "$out" | grep -q 'NIS-1: board – In Progress' \
  && ok "a stopped rebase names the conflicted file and the local commits" || fail "F2 message: rc=$rc $out"

# 14. F3: the commit already went out with another push; the re-run says so but still refuses.
setup; sed -i '' 's/Platform/In Progress/' "$A"; G commit -qm "local" -- "$A"; git -C "$tmp/root" push -q origin HEAD:main
run "NIS-1: board – In Progress" "$A"
[ $rc -eq 1 ] && ! echo "$out" | grep -q PUSHED && echo "$out" | grep -q 'an earlier push already carried it' \
  && ok "already on origin: says so, still refuses (never PUSHED: indistinguishable from an edit that never ran)" || fail "F3: rc=$rc $out"

# 11. Usage.
cd "$tmp"; "$here/board-commit.sh" only-one >/dev/null 2>&1; rc=$?
[ $rc -eq 2 ] && ok "usage error (2)" || fail "usage rc=$rc"

if [ $fails -eq 0 ]; then echo "PASS"; else echo "FAILED ($fails)"; exit 1; fi
