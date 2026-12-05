---
id: NIS-2
title: >-
  Repo scaffold: Maven multi-module services, Vite + React + MUI portal,
  docker-compose stack, per-lane port blocks
status: Done
assignee:
  - platform
created_date: '2026-12-05T05:34:46Z'
updated_date: '2026-12-05 06:56'
labels:
  - sat
  - foundation
dependencies: []
priority: medium
ordinal: 2000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-3, NIS-6, NIS-8, NIS-18, NIS-20, NIS-21, NIS-22, NIS-25.
Lane: Platform. Risk flag: unflagged. Counsel: yes. Plan on this card before code.

The empty but running skeleton every lane builds into.

- `services/pom.xml`: Maven parent (Java 21, Spring Boot 3.x, Spring Kafka, Flyway, Testcontainers BOM) and four modules (`account-service`, `mock-cis`, `notification-worker`, `payment-processor`), each a hello-world with `/actuator/health`.
- `apps/portal`: Vite + React 18 + TypeScript + MUI + TanStack Query + React Router + Vitest + MSW, one placeholder page.
- `docker-compose.yml` with profiles: Postgres 16, Kafka (KRaft), Azurite, an SFTP container, the Service Bus emulator (+ its SQL container, in a `servicebus` profile because of its memory), Keycloak, Mailpit, Jaeger, an nginx gateway, and the four services.
- **Per-lane port blocks** so each lane runs its own stack without sharing a database or cookies (Shoebox `lane-app.sh` pattern: `tools/dev/lane-stack.sh up|down|status <lane>`, hostnames `<lane>.localhost`).
- `.env.example`, `tools/dev/bootstrap-worktree.sh`, README "Run it locally".
- **Ports:** the main stack's portal is on **:5183** (`tools/dev/chrome-debug.command` opens it). Keep every block clear of the other projects on this machine: Stocker 5173, 5175, 9000-9801, 9502, 9512; Shoebox 3000, 3100, 4000, 5174, 5433, 6100, 9501, 9511; this project's board 9503 and debug Chrome 9513.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 mvn -f services/pom.xml verify passes with one trivial test per module
- [x] #2 npm test and npm run build pass in apps/portal
- [x] #3 docker compose up brings up every container healthy; each service answers /actuator/health through the gateway
- [x] #4 tools/dev/lane-stack.sh up <lane> runs a second stack on its own port block alongside the first
- [x] #5 README explains setup, the profiles and the memory the Service Bus emulator needs
- [x] #6 The main stack's portal answers on :5183 and each lane's block avoids the ports listed above; README covers tools/dev/chrome-debug.command and the chrome-devtools MCP setup
- [x] #7 No fixed container_name; each lane stack runs under its own compose project name
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan v1, 2026-12-05 (Platform, second session for the foundation).

**Scope.** The empty but running skeleton every lane builds into: four Spring Boot modules that start and answer `/actuator/health`, a portal that builds and tests with one placeholder page, a compose stack whose every container comes up healthy, and a script that runs a lane's private copy of that stack on its own port block and hostname. Done = AC #1-#6 checked, one PR merged. Nothing in it holds domain logic: no schema, no topics, no routes beyond health, no realm.

**Goal it serves.** "Contracts first, then parallel lanes": eight cards (NIS-3, 6, 8, 18, 20, 21, 22, 25) build into this skeleton, and four lanes need to run the stack at once without sharing a database or cookies.

**Approach.** Built in `../wt/NIS-2`, branch `NIS-2-scaffold`.
- `services/pom.xml`: parent on `spring-boot-starter-parent` 3.5.x, Java 21; `dependencyManagement` imports the Testcontainers BOM and pins Spring Kafka/Flyway through Boot's own management, so lanes add dependencies without versions. Four modules (`account-service`, `mock-cis`, `notification-worker`, `payment-processor`), each: `Application.java`, `application.yml` (port 8080, actuator exposes `health` only, liveness/readiness groups on), one `@SpringBootTest` that GETs `/actuator/health` and sees UP. Web + actuator only: no JDBC, Kafka or Flyway on a classpath yet, so nothing needs a database to start (the lanes add them with their cards). Maven wrapper (`services/mvnw`) committed so nobody installs Maven.
- `services/Dockerfile`: one multi-stage file for all four (`--build-arg MODULE=…`), Temurin 21 build stage with a BuildKit cache for `~/.m2`, Temurin 21 JRE runtime, non-root user, `curl` for the health check, `-XX:MaxRAMPercentage=75` with a compose `mem_limit` of 384 MB per service.
- `apps/portal`: Vite + React 18 + TypeScript + MUI + TanStack Query + React Router + Vitest + RTL + MSW (test setup starts an MSW server with no handlers, so the UI lane's first test only adds handlers). One placeholder page ("Demo Utility Co." app bar, a card saying the portal is coming). Dev server port from `PORTAL_PORT` (default 5183, `strictPort`), API base from `VITE_API_BASE_URL` (the gateway origin, cross-origin as it will be in Azure; CORS is NIS-21's).
- `docker-compose.yml`, every host port from env with the main block as default:
  - infra: `postgres` (16-alpine), `kafka` (apache/kafka, KRaft single node, heap 512 MB), `azurite` (blob only), `sftp` (atmoz/sftp, one demo user, upload dir a named volume), `keycloak` (start-dev, `KC_HOSTNAME` from env, imports from `local/keycloak/` which NIS-21 fills), `mailpit`, `jaeger` (all-in-one, OTLP on), `gateway` (nginx, `local/nginx/default.conf`).
  - the four services, built from `services/Dockerfile`, each with a health check, `depends_on` nothing domain-specific yet.
  - profile `servicebus`: the Service Bus emulator + its SQL container (`mcr.microsoft.com/mssql/server`, runs under Rosetta on Apple silicon) + `local/servicebus/config.json` with the `email-outbound` queue. Off by default because of its memory.
  - Gateway in this card routes only `/<service>/actuator/health` → that service (AC #3). `/api/**` routing, CORS and the `/internal/**` block are NIS-21's.
- **Port blocks** (`tools/dev/ports.sh`, sourced by everything, the one home of the map). Stack index N: main 0, ui 1, services 2, data 3, platform 4. Portal `5183+N` (main 5183 as the card says, lanes 5184-5187). Everything else at `17000 + N*100 + offset`: gateway +0, keycloak +1, mailpit UI +2, jaeger UI +3, the four services direct (debug) +10..+13, postgres +20, kafka +21, azurite +22, sftp +23, mailpit SMTP +24, Service Bus +25, OTLP +26/+27. So main is 17000-17027, platform 17400-17427. All checked free today and clear of every port the card lists (and of macOS AirPlay's 5000/7000). Hostnames: main `localhost`, a lane `<lane>.localhost`.
- `tools/dev/lane-stack.sh up|down|status <lane>` (Shoebox `lane-app.sh` shape, trimmed): validates the lane first; refuses if any port of its block is taken (lsof, LISTEN only, and refuses if lsof is missing); writes the lane's env file to `~/.utility-portal/lanes/<lane>/.env` from `ports.sh`; `docker compose -p upd-<lane> --env-file … up -d --wait`; starts the lane's Vite on its portal port from the worktree it lives in; prints the lane's URLs. `down [--wipe]` stops both (`--wipe` drops the lane's volumes). `status` prints the block, listeners and container health. Warns (not refuses) when Docker has under 8 GB. `main` is accepted too, so John's stack uses the same script.
- `.env.example` (main block, local-only placeholder passwords marked as such), `tools/dev/bootstrap-worktree.sh` (copies `.env` from `.env.example` if missing, `npm ci` in the portal, `mvnw -q dependency:go-offline`).
- README "Run it locally": prerequisites (JDK 21, Docker with 12 GB, 16 GB with the `servicebus` profile), main stack, lane stacks, profiles, the port map, `chrome-debug.command` and the `chrome-devtools` MCP line. Journal and knowledge base entries.

**Options considered.**
1. Lane stack = the same compose file under its own project name and env file (chosen): one definition, a lane is identical to main, nothing to drift. Costs memory (about 3.5 GB a stack).
2. Lanes share heavy infra (Kafka, Keycloak, Jaeger) and run only Postgres and the services privately: half the memory, but shared topics mean one lane's events land in another's consumers, the exact sharing the card forbids.
3. Portal as a container (nginx serving the build): closer to Azure, but no hot reload for the UI lane. Chosen: Vite on the host; a built-portal container can come with the Azure cards if wanted.

**Reversibility.** All easy to undo except the port map, which lanes, `chrome-debug.command`, Keycloak redirect URIs (NIS-21) and the tunnel (NIS-24) will start to depend on today; it has one home (`ports.sh`) and new stacks go on the end. The compose service names (`postgres`, `kafka`, `account-service` …) become hostnames that later cards write into config: chosen to match the architecture's component names.

**What already knows this.**
- Sources: the card, `architecture.md` §2/§4/§8 (components, local column, repo layout), `lanes.md` (lanes, path ownership, port blocks, one debug Chrome), `implementation-handoff.md` §5 (Service Bus memory), `tools/dev/chrome-debug.command` (expects :5183), Shoebox `scripts/lane-app.sh` (the pattern).
- Holders after this card: `tools/dev/ports.sh` holds the port map (compose reads it only through env; `.env.example` and README show the main block as copies, said so in each); `docker-compose.yml` holds service names; `services/pom.xml` holds versions.
- Inherited rules: cookies are scoped by host, so a hostname per lane (RFC 6265, Shoebox TASK-800); `127.0.0.1` not `localhost` for the debug port; the same image runs locally and in Azure (config from env); log ids, never customer data.

**Forest signals and grade.** Forest tool not adopted (no history). By hand: CLEAN. The port map is the one fact at risk of scattering (compose, scripts, README, Vite, Keycloak later); it has one home and the others read it or say they are copies.

**Debt.** Adds a third copy of the lane-stack pattern (Stocker, Shoebox, here), trimmed. Adds `.env.example` and README port tables as stated copies of `ports.sh`.

**NOT DOING.**
- `/api/**` routes, CORS, Keycloak realm: if we do nothing, NIS-21 adds them (it depends on this card and NIS-4).
- Database schemas, logins, Flyway in modules: NIS-6 (Data). If we do nothing, Postgres runs empty.
- Kafka topics, OTel agent, JSON logs: NIS-5/NIS-22. If we do nothing, services log plain text.
- Closing a lane's debug-Chrome tabs on `down` (Shoebox has it): if we do nothing, lane tabs pile up in the debug Chrome and someone closes them by hand.
- CI workflow: NIS-3. If we do nothing, AC #1/#2 are proven locally only until NIS-3 lands.
- A built-portal container: if we do nothing, the portal runs only as a Vite dev server locally.

**The way out.** `lane-stack.sh up` refuses on a taken port: the message names the holder and says to run `status` or `down <lane>`. A half-started stack: `down` always works, even after a failed `up`.

**Conflicts with the project's principles.** One, small: the Service Bus emulator needs more memory than this machine's Docker has today (4 GB). It stays in scope (Azure hands-on) behind a profile, not replaced. Question 2.

**For the implementer.** Never in the shared root. No real secret anywhere: local placeholder passwords only, marked local-only. The gateway exposes health only, never other actuator endpoints. Images run as non-root. Every port comes from `ports.sh` or env, never typed into another file. Lane name validated before it builds any name or path.

**Size band.** L (301-1,000) in code, about 650: poms about 120, Java about 60, Dockerfile 25, compose about 200, nginx 30, `lane-stack.sh` + `ports.sh` + bootstrap about 180, portal about 80 (config included). Beside the band: about 60 test lines, README section about 80 prose. Generated wrapper files and lockfiles excluded.

**Re-plan trigger.** Over about 1,300 code lines, or review round 3.

**Counsel.** The card says yes. The counsel agents and skill are NIS-1's and not landed; question 1.

**Plan v2 additions (John, 2026-12-05; approved, inside the band).** Counsel: John reviewed the plan with Claude as second reader; no counsel for this card.
- **8 GB Docker, capped.** Services: `-Xmx192m -XX:+UseSerialGC`; Kafka heap 512m; Keycloak `-Xmx384m`; a `mem_limit` on every container. Measured `docker stats` of the capped main stack go in `docs/knowledge-base.md`. The limit is raised only on evidence (an OOM kill or swapping).
- **Per-lane compose profiles**: each container lists the profiles that need it, plus `all`. `ui`: none (it uses MSW; `lane-stack.sh up ui` runs only Vite). `data`: postgres, kafka, azurite. `services`: postgres, kafka, keycloak. `platform` and `all`: everything. `.env.example` sets `COMPOSE_PROFILES=all`, so a plain `docker compose up` is the full main stack (AC #3); `lane-stack.sh` sets `COMPOSE_PROFILES=<lane>`.
- **Service Bus**: locally a real Basic namespace (NIS-33 (dev Service Bus namespace) creates it). This card only passes `SERVICEBUS_SEND_CONNECTION` / `SERVICEBUS_LISTEN_CONNECTION` from `.env` to the Notification Worker and leaves them as empty placeholders in `.env.example`. The emulator moves to an optional `servicebus-emulator` profile, off by default.
- **No fixed `container_name:`** anywhere; names come only from each stack's compose project name. New AC #7.
- **JDK 21 pinned for this repo only**: `tools/dev/mvn` sets `JAVA_HOME=$(/usr/libexec/java_home -v 21)` and runs `services/mvnw`; the parent pom's enforcer requires Java 21, so a wrong JDK fails with a clear message. The global default is untouched. README documents it.
- **README "Running alongside live trading"**: John trades live from this machine on weekdays in market hours, and Stocker must not be starved. During market hours: at most one full stack, prefer Testcontainers tests, stop extra lane stacks.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
**Review round 1** (independent reviewer, PR #2 at 0cbadbf; full report in the session): 5 FIX NOW, 4 DEFER, 3 DROP. Never-exempt: nothing. CodeQL: not configured (NIS-3). Inner /code-review high: 10 findings, all mapped below.
- F1 FIX NOW, `down` from another checkout left the lane's Vite running: fixed (down also stops a Vite on the stack's portal port, never a non-Vite). Verified: Vite from a scratch copy on :5185, `down services` from the worktree, port free.
- F2 FIX NOW, root `.env`'s `VITE_API_BASE_URL` never reached Vite: fixed (`envDir: '../..'`). Verified: loadEnv gives http://localhost:17000.
- F3 FIX NOW, Kafka wrote to /tmp/kafka-logs, not the volume: fixed (`KAFKA_LOG_DIRS`). Verified: a topic survives `--force-recreate`.
- F4 FIX NOW, SFTP inbox owned by root: fixed (`local/sftp/chown-inbox.sh` in /etc/sftp.d). Verified: inbox `demo:users`, write as demo succeeds.
- F5 FIX NOW, architecture.md local Queue row still said emulator: no change needed, NIS-33's board commit already updated it on main; branch rebased.
- F6 DEFER→fixed (cheap): worktree `.env` names upd-main; comment in `.env.example` and README line: bare `docker compose` only in the root checkout.
- F7 DEFER→fixed: lane-stack unsets the stack's variables before compose.
- F8 DEFER→fixed: `down` includes the `servicebus-emulator` profile.
- F9 DEFER→fixed: emulator 1g, its SQL 2g mem_limit.
- F10 DROP→fixed with F1 (`pwd -P`). F11, F12 DROP: agreed (macOS only; CI sets JAVA_HOME; the no-network guarantee holds).
Fix commit e267549. Also verified: `tools/dev/mvn verify` on the host's new JDK 21, 8 tests pass; JDK 11 is refused with the enforcer message.

**Review round 2** (PR #2 at e267549, range e267549^..e267549): converges; all round-1 FIX NOW verified fixed by the reviewer (F1 re-run on :5187 incl. a non-Vite control, F2 resolveConfig, F3 log dir in the volume, F4 inbox owner). 0 FIX NOW, 1 DEFER, 1 DROP. CodeQL: not configured.
- R2-F1 DEFER (GAP): the cross-checkout `down` kills the process group of the Vite on the portal port; a hand-run Vite sharing a group with a task runner or shell would take that group with it. If we do nothing: rarely, `down` also kills the shell or task runner that started a hand-run Vite.
- R2-F2 DROP: round-1 lines "DEFER→fixed" should read FIXED (code-review.md §4: a DEFER is never fixed in the same change). Read F6-F9 above as FIXED; they were reviewed in round 2.
Size: planned L (~650) -> actual 1,082 code (about 250 of it the generated `services/mvnw`; hand-written about 830) / 168 comment / 137 test. Under the 1,300 re-plan trigger.

Merged: PR #2, squash commit 41fbd9b (John, 2026-12-05: no CI yet; local suites plus review is the rule until NIS-3). The R2-F1 gap (down kills the Vite's process group) is a note on NIS-21.
<!-- SECTION:NOTES:END -->
