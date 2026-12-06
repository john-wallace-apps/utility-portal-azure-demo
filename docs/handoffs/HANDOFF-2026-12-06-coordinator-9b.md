# Handoff: Coordinator (nisource-interview-9b), 2026-12-06 01:26

John spun the Coordinator down; he restarts it when he needs coordination. The Coordinator is
read-mostly: it sees across lanes, orders the board (ordinals only, under card-lock with
board-commit.sh, never another lane's In Progress card), watches memory, and recommends. It never
writes code or takes a card.

## Read first
1. John's brief for this lane: keep the critical paths moving, check seam restatements, watch memory,
   order the board, and answer "what's next" per lane with `tools/board/ready.sh <Lane>`.
2. `docs/process/lanes.md` (five lanes since NIS-51), `.claude/CLAUDE.md`.
3. Recalled memory: `coordinator-messages-lanes`, `shoebox-ci-shares-mac`.

## The owner's standing words (verbatim)
- "you are the coordinator and it is fine for you to make recommendations to the other lanes." The
  Coordinator sends recommendations itself with SendMessage (roster names from
  `tools/lanes/claude-lane`) and tells John what it sent. Gated steps still go to John first.
- "Shoebox is also urgent. We have a project that also needs done. Unless things start falling over,
  we'll keep running as we are." Colima `ci` (Shoebox CI, 10 CPUs, 12 GiB) stays up.
- "I don't want to raise the memory if I don't need to." He then raised Docker to 4 CPUs and 6 GB
  himself (2026-12-06 00:43). Relieve pressure by asking lanes to stop idle stacks, not by resizing.
- Platform order: "We should reorder cards in the platform lane by implementation order rather than
  card number." NIS-23: "move it to UI". NIS-24: "it's fine where it is". Deploy lane: "yes".

## Critical paths (state at 01:26 Sun)
- **Move flow locally (Sunday milestone):** NIS-14 Done → **NIS-17 (Mock CIS work queue) In
  Progress, Services** → NIS-23 (Playwright end-to-end, moved to UI, UI ordinal 1000, taken as soon
  as NIS-17 is Done; its CI part needs Platform's agreement on the card). Risk: NIS-17 still open by
  mid-afternoon Sunday.
- **Azure (Monday 6 PM decision):** **NIS-25 (Bicep and azd) In Progress, Deploy** → NIS-26 (Entra)
  → NIS-27 (APIM) → NIS-30 (Azure end-to-end). Also NIS-28 (deploy pipeline) and NIS-34 (Azure
  Postgres grants) in Deploy, and NIS-29 (Logic App, Data) after NIS-25. `azd up` and Azure spend are
  gated.

## Board order decided
- Platform by implementation order (13 board commits, 2026-12-05 21:3x): NIS-48, 25, 23, 22, 26,
  24, 28, 34, 27, 30, 31, 32, 46. Then NIS-51 moved 25/26/28/34/27/30 to Deploy (order kept) and
  NIS-23 went to UI. Platform now: NIS-59 In Progress (its own pick), then NIS-22, NIS-24, NIS-46,
  NIS-62; NIS-31 and NIS-32 for Tuesday.
- Earlier: NIS-21 above NIS-33; NIS-10 above NIS-9 (both Done since).

## Memory and CPU
- Docker Desktop: 4 CPUs, 5.8 GiB (raised from 2 CPUs and 3.8 GiB). A full stack measured about
  1.06 GB idle; three lane stacks at once reached 3.0 of 3.9 GiB on the old size.
- Colima `ci` for Shoebox CI: up to ~7 cores and 12 GiB; a fixed load (John).
- Spotlight now ignores `~/Desktop/Developer` and the stock data (it was ~2 cores constant).
- All NIS lane stacks were down at handoff. **Monday from market open: one full stack at most.**
- A Docker restart kills Testcontainers suites: warn every lane, wait for "clear" from each, then
  check `docker ps` yourself (a reviewer subagent started a test after its lane said clear).
  `data-stocker-postgres` comes back on its own after a restart; `shoebox-task8522-pg` does not.

## Open with others
- NIS-59 (compose: a lane stack that can post a payment file) came from Data hitting the `data`
  profile gap; Platform has it In Progress. Platform also raised a payment-watcher `--wait`
  healthcheck failure with John (noted on NIS-59).
- `docker-compose.yml`'s header comment says "Docker Desktop has 8 GB": wrong (now 6 GB); a one-line
  fix for Platform's next card in that file.
- Every PR conflicts on `docs/journal.md` and `docs/knowledge-base.md` at merge; a `merge=union`
  `.gitattributes` card was proposed to John and never answered.

## Check me on
- `tools/board/ready.sh <Lane>` for each of the five lanes; `grep -l "^status: In Progress"
  backlog/tasks/*.md`.
- `docker info --format '{{.NCPU}} {{.MemTotal}}'` reads 4 and about 6.2e9.
