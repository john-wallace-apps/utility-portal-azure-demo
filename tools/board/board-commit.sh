#!/usr/bin/env bash
# board-commit.sh: commit ONE board file on main and prove it reached origin (NIS-1 round 4; John's
# design, 2026-12-05).
#
#   tools/board/board-commit.sh "NIS-12: board – In Progress" "backlog/tasks/nis-12 - ….md"
#
# Every step stops the script on failure (set -euo pipefail); nothing after a failed step runs. The
# whole thing runs under tools/board/card-lock, so no card edit (which also takes the lock) can land
# while it commits, rebases or pushes.
#
# What it does, in order, in the MAIN checkout (the one the board lives in, whichever checkout this
# copy is in):
#   1. refuses unless that checkout is on `main`, not mid-rebase, has no file with unresolved conflicts
#      (else a commit could push conflict markers), and <file> is an existing file in it;
#   2. commits ONLY <file> (`git commit -- <file>`; other lanes' staged or dirty files stay out). If
#      <file> has no change, it refuses, unless an unpushed commit on main already touches <file>
#      (the re-run after a failed push), which it pushes. A refusal where origin already has the same
#      copy says so, but stays a refusal: "the edit never ran" and "an earlier push carried it" look
#      the same to git, and only the first must never read as pushed;
#   3. pushes HEAD to origin/main; on a rejection, `git pull --rebase --autostash` and pushes again (3
#      tries). A rebase that stops is aborted (the shared checkout is never left mid-rebase) and the
#      script stops, naming the conflicted files and every commit still local; any other push error
#      stops it;
#   4. fetches, then VERIFIES both: `git merge-base --is-ancestor HEAD origin/main` (the commit is on
#      origin) AND `git diff --quiet origin/main -- <file>` (origin's copy is exactly the checkout's).
# Only then it prints `PUSHED: …`. Anything else ends in `board-commit: STOPPED: …` and a non-zero exit.
#
# Exit: 0 pushed and verified; 1 stopped (the message says why and what is left); 2 usage; 75 the
# board lock was busy (card-lock's own message; nothing was run).
# Not covered: an edit made without the lock (a bare `backlog task edit`, John's drag on the web
# board) can still be autostashed mid-edit; that is why every card edit runs under card-lock.
set -euo pipefail

here="$(cd "$(dirname "$0")" && pwd)"
if [ "${1:-}" != "--locked" ]; then
  [ $# -eq 2 ] && [ -n "$1" ] && [ -n "$2" ] || {
    echo 'board-commit: usage: board-commit.sh "<message>" <board-file>   (path from the root checkout)' >&2; exit 2; }
  exec "$here/card-lock" "$here/board-commit.sh" --locked "$@"
fi
shift
msg="$1"; file="$2"

stop() { echo "board-commit: STOPPED: $*" >&2; exit 1; }
trap 'echo "board-commit: STOPPED: a step failed (line $LINENO; git said why above); check whether anything was committed" >&2' ERR

common="$(git -C "$here" rev-parse --path-format=absolute --git-common-dir)"
root="$(dirname "$common")"
cd "$root"

# 1. Preconditions.
branch="$(git symbolic-ref --short -q HEAD || true)"
[ "$branch" = "main" ] || stop "$root is on '${branch:-a detached HEAD}', not main; nothing was committed"
[ ! -d "$common/rebase-merge" ] && [ ! -d "$common/rebase-apply" ] \
  || stop "$root is mid-rebase; nothing was committed. Tell John: someone must finish or abort it"
unmerged="$(git diff --name-only --diff-filter=U)"
[ -z "$unmerged" ] || stop "$root has files with unresolved conflicts: $(echo $unmerged). Committing now could push conflict markers; nothing was committed. Tell John (another lane's edit is in 'git stash list')"
[ -f "$file" ] || stop "no file '$file' in $root (give the path from the root checkout); nothing was committed"

# 2. Commit only this path.
if [ -n "$(git status --porcelain -- "$file")" ]; then
  git add -- "$file"
  git commit -q -m "$msg" -- "$file"
elif [ -n "$(git log --format=%h "origin/main..HEAD" -- "$file")" ]; then
  echo "board-commit: no new change to $file; pushing the unpushed commit that touches it" >&2
else
  git fetch -q origin main
  if git diff --quiet origin/main -- "$file"; then
    stop "'$file' has no change to commit, and origin/main already has this exact copy: either the edit did not run, or an earlier push already carried it. Check the card (git show origin/main:'$file'); this run pushed nothing"
  fi
  stop "'$file' has no change to commit and no unpushed commit touches it, yet differs from origin/main: did the edit run? This run pushed nothing"
fi

# 3. Push, rebasing on a rejection.
pushed=""
for i in 1 2 3; do
  if out="$(git push origin HEAD:main 2>&1)"; then
    printf '%s\n' "$out" >&2; pushed=yes; break
  fi
  printf '%s\n' "$out" >&2
  case "$out" in
    *rejected*) ;;
    *) stop "push failed (not a rejection); the commit is local only" ;;
  esac
  if ! git pull -q --rebase --autostash origin main; then
    conflicted="$(git diff --name-only --diff-filter=U)"
    git rebase --abort 2>/dev/null || true
    stop "the rebase onto origin/main stopped and was aborted; conflicted: $(echo ${conflicted:-unknown}). Commits still local only (not necessarily yours; an earlier stuck one blocks every later push): $(git log --format='%h %s' origin/main..HEAD | tr '\n' ';'). Tell John"
  fi
  conflicted="$(git diff --name-only --diff-filter=U)"
  [ -z "$conflicted" ] || stop "the autostash put back other lanes' edits with conflicts in: $conflicted. Their edits are safe in 'git stash list'; never resolve another lane's file. The commit is local only. Tell John and that lane"
done
[ -n "$pushed" ] || stop "push still rejected after 3 tries; the commit is local only. Run it again"

# 4. Verify on origin.
git fetch -q origin main
git merge-base --is-ancestor HEAD origin/main || stop "after the push, HEAD $(git rev-parse --short HEAD) is not on origin/main"
git diff --quiet origin/main -- "$file" || stop "after the push, origin/main's '$file' differs from $root's copy"
echo "PUSHED: '$file' at $(git rev-parse --short HEAD) is on origin/main, and origin's copy matches"
