# Platform lane handoff: nisource-interview-7a (session 2031acba) → next agent (2026-12-06, Sun 00:07 ET)

main at `f8ea0d9` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-platform-6a.md`.
Context at hand-off: 21%, about 210k (`claude-context`); why: card end, past the 200k start limit. Next card:
NIS-48 (payment processor is a job: drop its gateway health route, direct port and README lines). John's word,
2026-12-06: "1. yes" to "Wrap up now? The fresh agent takes NIS-48 …".

## Read first
1. `backlog` is not on PATH: `export PATH=/Users/john/.nvm/versions/node/v22.12.0/bin:$PATH` (1.46.1) before
   `tools/board/card-lock backlog …`.
2. **Deploy is now its own lane** (NIS-51, PR #24). It owns `infra/`, `azure.yaml` and the deploy workflow;
   NIS-25, 26, 28, 34, 27, 30 moved there. Platform keeps CI, compose, `local/`, `tools/`, `.claude/`,
   `docs/process/`. Azure questions go to the Deploy holder (none yet; John starts one with `/nis-pickup Deploy`).
3. Read the time with `date` and interpolate it (`d=$(date …)`); typing a time, even beside `date`, ran ahead
   twice this session (memory: read-clock-before-stamping).
4. A journal merge conflict stops CI and CodeQL from running at all: merge main before asking for review.
5. CI's `tools` job is macOS bash 3.2: test shell scripts with `/bin/bash`.

## John's standing words
- 2026-12-06 "1. yes": wrap up; the fresh agent takes NIS-48.
- 2026-12-06 "2. ok": NIS-20 (Data) may swap atmoz/sftp for rclone serving SFTP onto Azurite (relayed to Data).
- 2026-12-05 "yes" (via the Coordinator): split Deploy off Platform (done, NIS-51).
- From earlier handoffs, still live: never `gh pr merge --admin`; Dependabot PR #5 waits until after the demo;
  review rounds past 3 need his word; one full stack in market hours, Docker 8 GB; deleting rg-upd-dev is
  gated and not before 2026-12-09.

## In flight, in order
None: no Platform branch, worktree or open Platform PR. Queue (`tools/board/ready.sh Platform`): NIS-48,
NIS-22 (observability), NIS-24 (tunnel fallback), NIS-46 (one-guard deletion-proof rule).

## Pending FROM John
None.

## Decided or promised TO John
- NIS-48 next (above). The sequencing with Data's NIS-20 and Services' NIS-14 compose edits is on NIS-48's notes.

## Running or left behind
- Background: none. No lane stack running.
- Azure: rg-upd-dev / sb-upd-dev-xouse22rctjw4 (Service Bus Basic, $0/h idle), unchanged from 6a's handoff.
  It sits under infra/, which is Deploy's now; the delete after 2026-12-09 is gated (John's word).
- Worktrees: only the root. Branches: none of ours.

## Shipped this session
- NIS-45 | PR #22 | lanes.md: owners for every module under services/ (+ architecture §8 points at lanes.md).
- NIS-51 | PR #24 | Deploy lane split: config, lanes.md, CLAUDE.md, nis-pickup new-lane path, six cards moved.

## Seams and who owes what
- Data NIS-20 (local payment-file ingress) edits docker-compose.yml, tools/dev/drop-file.sh, README with
  Platform's agreement (on NIS-20). Asks: drop-file.sh tested with /bin/bash; payment-watcher off the gateway.
- Services NIS-14 adds KAFKA_BOOTSTRAP_SERVERS and SEED=true to the account-service compose block (agreed, on NIS-14).
  Compose still creates no Kafka topics (routed to Platform by NIS-19; check whether a card holds it).
- Deploy NIS-28 (deploy pipeline) may edit codeql.yml and the ruleset check name (Platform's agreement on NIS-28);
  when its workflow file lands, Platform adds the path to lanes.md's Deploy row.
- Services was asked to change NIS-17's "ask Platform" (infra/dev-servicebus.bicep) to "ask Deploy".

## Evidence
`docs/evidence/NIS-45/counsel/`, `docs/evidence/NIS-51/counsel/`.

## Traps and what I got wrong
- My first fix for NIS-51's new-lane pickup started a card before John's answer; review round 2 caught it.
  Any rule text that says "take the top card" must route through "recommend to John, take on his answer".
- Full counsel (five agents) on a two-line S rules change is heavy; counsel.md lines 38 and 45 disagree on S cards.
  Recorded on NIS-45; NIS-46 is the next S rules card to test it.

## Check me on
- NIS-45 and NIS-51 Done: `backlog task NIS-51 --plain | head -8`; `git merge-base --is-ancestor 0bbef4c origin/main`.
- Queue: `tools/board/ready.sh Platform`; Deploy: `tools/board/ready.sh Deploy` → NIS-25.
- No Platform PR open: `gh pr list --state open` (only #5, Dependabot).
- Kafka topics in compose: whether a card holds it (`grep -il "topics" backlog/tasks/*.md`); UNCHECKED by me.

## Roster at hand-off (Sun 00:07)
Coordinator nisource-interview-9b, Data nisource-interview-ad, Platform nisource-interview-7a (me),
Services nisource-interview-4c, UI nisource-interview-e2: all LIVE. Deploy: vacant.
