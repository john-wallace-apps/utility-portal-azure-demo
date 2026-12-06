# Lanes, seams, the roster and handoff

The one home of how parallel agents share this repo. The shared pattern for handing a lane between
sessions is `docs/process/shared/lane-handoff.md`; this page holds the local half.

## The lanes

| Lane | Assignee | Owns (paths) | Typical cards |
|---|---|---|---|
| **UI** | `ui` | `apps/portal/` | portal shell, customer screens, ops console |
| **Services** | `services` | `services/account-service/`, `services/mock-cis/`, `services/notification-worker/`, `contracts/account-api.openapi.yaml`, `contracts/cis-internal.openapi.yaml`, `contracts/account-internal.openapi.yaml`, `contracts/redocly.yaml`, `contracts/events/` (incl. `topics.json`), `services/contracts-java/`, `services/service-security/` (shared JWT validation), `services/test-support/` (shared test fixtures), `services/messaging/` (shared Kafka plumbing, from NIS-14); shared: `services/pom.xml` and `services/Dockerfile` (any lane adds its own module/COPY line), `services/mvnw`, `services/.mvn/` and `services/.dockerignore` | APIs, event producers and consumers, the CIS work queue |
| **Data** | `data` | `services/payment-processor/`, `services/db-schema-tests/`, Flyway migrations under every service, `local/sample-files/`, seed data | schema, migrations, payment-file pipeline |
| **Platform** | `platform` | `docker-compose.yml`, `local/` (except sample files), `.github/` (except the deploy workflow), `tools/`, `.claude/`, `docs/process/` | scaffold, CI, CodeQL, local gateway and Keycloak, observability, tunnel fallback, demo script, final docs |
| **Deploy** | `deploy` | `infra/`, `azure.yaml`, the deploy workflow under `.github/workflows/` (NIS-28) | Bicep and azd, Entra, Azure Postgres grants, APIM, deploy pipeline, Azure end to end |

Deploy was split off Platform on John's word (2026-12-05, NIS-51) so the Azure chain runs beside Platform's local work.

A path owned by another lane is edited only through a seam card or with that lane's agreement on the
card. Shared files (`README.md`, `docs/journal.md`, `docs/knowledge-base.md`) are appended to, never
rewritten.

## Taking work

1. `tools/board/ready.sh <Lane>`: the lane's cards with every dependency Done, in queue order.
2. Recommend the top card to John and take it on his answer, unless he has already named it.
3. Move it to In Progress (under `card-lock`), then commit and push it with `tools/board/board-commit.sh`
   (`/nis-implement` step 1).
4. Build it per `.claude/CLAUDE.md` (worktree, plan, counsel if triggered, tests, review, PR).

## Seams

A **seam** is one thing with halves in two lanes that must agree on a contract (the account API, the
events, the database schema, the payment file). A seam gets **one card, in the lane that acts last**,
and that card holds the contract. Each other lane carries its half as a line on a card already in its
own queue.

**Agree the contract on the card before either side builds, and the other side RESTATES it in its own
words.** Any difference between the two restatements is the design question. Check the other lane's
half too, not only your own.

**Adjacent work** (independent pieces in another lane's domain, no shared contract) is split into a
card in that lane; the parent lists its children and cannot close while one is open.

**Never let a cross-lane obligation rest on a message.** The board is what survives a session ending.

## The roster

`tools/lanes/claude-lane <Lane>` (ported from Stocker by NIS-1) records which session holds which lane,
in `~/.claude-data/utility-portal-azure-demo/lanes.json`; `tools/lanes/claude-lane` alone prints the
roster; `tools/lanes/claude-lane --holder <Lane>` names the holder; `tools/lanes/resume-lane <lane>`
brings a lane back after a crash. They are not installed on PATH (`~/.local/bin/claude-lane` belongs
to Stocker): run them by path from the root checkout. The roster name defaults to
`utility-portal-azure-demo` in the wrappers and in `.claude/settings.json`, because the checkout's
folder is still named `NiSource-interview`.

After a compaction, the `compact-reorient` SessionStart hook (`.claude/settings.json`) tells the
session which lane it holds, its In Progress card and queue top, and any rule file changed since it
started. Stocker's collision holds are not ported: each lane runs its own stack on its own port block.

## Handoff

At a card's end, or at the context ceiling, wrap up per `docs/process/shared/lane-handoff.md`
(`/nis-wrapup` and `/nis-pickup`): write the handoff doc to `docs/handoffs/`, keep the lane
until the successor claims it, and put every open promise on a card.

## Concurrency hazards (from Stocker and Shoebox)

- **Never run `backlog cleanup` (or the board's "clean up done") before the demo:** `tools/board/ready.sh`
  reads only `backlog/tasks/`, so a Done card moved to `completed/` or `archive/` reads as missing and
  holds back every card that depends on it (NIS-1 review round 1, F3).
- Never work in the shared root checkout; it serves every session's skills and this file.
- Never `git checkout -- <file>`, `git restore` or `git stash` a file you did not modify.
- Never `git add -A` or a directory; stage explicit paths.
- Each lane runs its own copy of the stack on its own port block (NIS-2 defines the blocks) so lanes
  do not share a database or cookies.
- **One debug Chrome serves every lane**: `tools/dev/chrome-debug.command` (port 9515, its own
  profile). Attach with the `chrome-devtools` MCP at `http://127.0.0.1:9515` and open your pages
  with `new_page(url, isolatedContext: "<lane>")` so each lane keeps its own cookies. Never close
  another lane's window.
