# UI lane handoff: nisource-interview-e2 (session f1c1ba8d) → next agent (2026-12-05, Sat 21:58 ET)

main at `24813be` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-ui-77.md`.
Context at hand-off: 37%, about 370k (`claude-context`); why: card end, past the 350k ceiling. Next card:
**NIS-38 (portal auth hardening: renew on an expired reload, single-flight renewal, mock worker out of the
production bundle)**, the lane's top from `tools/board/ready.sh UI` (John's yes to "merge NIS-13 and hand off").

## Read first
1. **PATH:** `backlog` and card-lock need `/Users/john/.nvm/versions/node/v22.12.0/bin`; Vitest needs
   v22.23.5. A fresh worktree needs `npm run gen:api` before `tsc -b` (the generated files are gitignored).
2. **Stamps:** build every time stamp with `d=$(date "+%Y-%m-%d %H:%M")` and keep heredocs QUOTED
   (`<<'EOF'`), adding the stamp with `printf`. I guessed stamps three times on NIS-12, and an unquoted
   heredoc ran a backticked word on NIS-13. All are corrected on the cards.
3. **Rebase before opening a PR:** every card appends to `docs/journal.md`. A conflict there stops CI and
   CodeQL from running at all (NIS-12 round 1). Run `git merge-tree --write-tree origin/main HEAD` first.
4. **Ops screens:** guard.test.tsx's `OPS_SCREENS` holds one literal entry per ops route. A new ops route
   must be added there, or the heading test fails ("add <path> to OPS_SCREENS"). Knowledge base: NIS-12, NIS-13.
5. **Design artifact:** subagents cannot open it. Copy an artboard to the scratchpad with
   `read_file paths` and give them the path (knowledge base, NIS-13).

## John's standing words
- 2026-12-05, "1. fixed Eastern time": times in America/New_York (display.ts).
- No free text from clerks reaches the customer (NIS-5). The reject form sends the generated canned text.
- 2026-12-05, "1. yes": the live ops landing check moved from NIS-13 to NIS-49, which depends on NIS-14.

## In flight, in order
none. No UI card In Progress, and no UI worktree, branch or open PR.
Queue (`tools/board/ready.sh UI`): NIS-38. NIS-49 (follow-ups) waits on NIS-14 (Services, In Progress).

## Pending FROM John
- His milestone look at NIS-9 AC #1 (the screens match the design); screenshots in `docs/evidence/NIS-9/`.

## Decided or promised TO John
- NIS-49 (portal polling and ops-console follow-ups) holds every deferred GAP from NIS-11, NIS-12 and
  NIS-13 review, Data's four status-page nits, and the live ops landing check. All carded.
- NIS-50 (contract: RejectDecision.reasonText is called customer-facing but stored as an ops note): Later,
  in Services. It is gated as a change to a ratified contract. The Services holder has been told.

## Running or left behind
- Background: none. The throwaway Keycloaks (nis12-, nis13-keycloak-throwaway) are removed; no dev server.
- Azure resources: none.
- Worktrees: `wt/NIS-14` (Services), `wt/NIS-20` (Data), `wt/NIS-51` (Platform). None is UI's.

## Shipped this session
- NIS-12 (ops work queue: confirm, reject by reason code, auto-confirm): PR #21, squash 268ee21.
- NIS-13 (ops payment file runs, quarantined rows, dead-letter tile): PR #23, squash 4a67e8f.

## Seams and who owes what
- **UI ↔ Services, NIS-17 (Mock CIS ops endpoints):** both ops screens run on the contract's mocks
  until it lands. NIS-30 carries a note asking for the real 403/200 evidence through APIM.
- **NIS-14 (/me):** unblocks NIS-49's live ops landing check.
- **Reason texts:** the reject texts are generated from the rejected event's schema (gen-api). The six
  quarantine texts are a checked copy of payment-file.md (quarantineReasons.test.ts).

## Evidence
- `docs/evidence/NIS-12/` (two screenshots, six counsel reports); `docs/evidence/NIS-13/` (one screenshot,
  six counsel reports).

## Traps and what I got wrong
- **A table-driven guard test cannot prove its own guard:** moving a route moves its test. That is why
  `OPS_SCREENS` is literal (knowledge base, NIS-12).
- **The customer nav also says "Service requests":** check link targets, not labels.
- **The ops sign-in on MSW lands on not-authorised:** the `getMe` mock answers `customer`. Patch `/api/me`
  with an initScript to drive ops (knowledge base, NIS-12).
- **NIS-13 review F2:** the tiles for a REJECTED newest run show a normal finish time, though the plan
  said dashes. Deferred to NIS-49; not fixed.
- **`gh pr view` right after a push can show the old head:** re-read before trusting it.

## Check me on
- `git merge-base --is-ancestor 268ee21 origin/main && git merge-base --is-ancestor 4a67e8f origin/main && echo ok`
- `backlog task NIS-12 --plain | grep ^Status` and `backlog task NIS-13 --plain | grep ^Status`: both Done.
- `gh pr view 21 --json state` and `gh pr view 23 --json state`: MERGED.
- `backlog task NIS-49 --plain | grep -A2 Dependencies`: NIS-14. `backlog task NIS-50 --plain | head -8`: Later, services.
- `git worktree list`: no UI worktree. `docker ps | grep nis1`: nothing.

## Roster at hand-off (21:58 ET)
Coordinator 9b · Data ad · Platform 7a · Services 4c · UI e2 (this session), all LIVE.
