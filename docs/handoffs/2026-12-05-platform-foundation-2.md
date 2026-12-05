# Handoff: Platform (temporary second session, foundation only), 2026-12-05 01:58

A temporary second Platform session that took one card, NIS-2 (repo scaffold), while NIS-1 ported
the lane tooling. It held no lane on a roster. Nothing is in flight. NIS-3 (CI and governance) goes to
the Platform lane's main session (John, 2026-12-05).

## Read first
1. `backlog/tasks/nis-2 - …md`: the plan (v1 and John's v2), both review rounds, size.
2. `README.md` "Run it locally" and "Running alongside live trading".
3. `tools/dev/ports.sh`: the port map, a contract (new stacks go on the end).
4. `docs/knowledge-base.md` "Local stack (NIS-2)": measured memory and image gotchas.

## The owner's standing words (verbatim)
- "Docker Desktop to 8 GB, not 16 … We raise the limit only on evidence (an out-of-memory kill or swapping)."
- "Don't change my global default; pin 21 for this repo only."
- "During market hours run one full stack at most, prefer Testcontainers tests, and stop extra lane stacks."
- "No CI exists yet; local suites plus review is the rule until NIS-3."

## In flight
None.

## Pending FROM the owner
None.

## Decided or promised TO the owner
- The `down` gap is a note on NIS-21 (gateway routes and Keycloak realm): check the listener is a Vite before killing its group, refuse otherwise.

## Seams and who owes what
- NIS-3 (CI): build with `tools/dev/mvn verify` (or setup-java 21 + `services/mvnw`), `npm ci && npm test && npm run build` in `apps/portal`, `tools/dev/test-ports.sh`. CodeQL default setup is a gated repo setting.
- NIS-21: fills `local/keycloak/` (realm import dir) and `local/nginx/default.conf` (`/api/**`, CORS, `/internal/**` block); Keycloak's issuer is `KC_HOSTNAME=http://<stack host>:<keycloak port>`.
- NIS-33: fills `SERVICEBUS_SEND_CONNECTION` / `SERVICEBUS_LISTEN_CONNECTION` in `.env` (empty placeholders in `.env.example`).
- NIS-6 / lanes: modules have web + actuator only; add JDBC, Flyway, Kafka per card (Boot manages the versions).

## Running or left behind
- Nothing running. The main stack (`upd-main`) is stopped with its volumes kept.
- Worktrees `../wt/NIS-2` (merged branch) and `../wt/board-p2` (detached, board edits) can be removed.

## Shipped
- PR #2 squash-merged as 41fbd9b.

## Evidence
On the card (review rounds 1 and 2) and in the PR's Testing Performed.

## Traps and what I got wrong
- `brew install --cask temurin@21` needs sudo (John ran it), and moved the global Java default to 21; John's `~/.zshrc` now sets `JAVA_HOME` to 11.
- MSW 3: `onUnhandledFrame`, not `onUnhandledRequest`.
- A bare `docker compose` in a worktree drives `upd-main`; use `tools/dev/lane-stack.sh` there.

## Check me on
- `gh pr view 2 --json state,mergeCommit` reads MERGED 41fbd9b.

## Previous handoff
None.
