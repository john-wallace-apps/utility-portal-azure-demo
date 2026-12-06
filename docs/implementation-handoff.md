# Implementation Handoff

Everything a Claude Code session needs to start, without the planning conversation. Planned with
John on 2026-12-04/05.

## 1. Context and goals

John is interviewing (Wednesday 2026-12-09) for a role on a utility's new digital-platform team: a
team that oversees an external build team (React/MUI, Java Spring Boot, APIs, Kafka, file transfer,
Azure) and will bring the work in-house. His former boss is the hiring manager; technical
interviewers will ask Azure questions. John knows most of the stack well except Azure.

This project is a thin, working slice of that platform, built Saturday to Tuesday, to (1) get real
hands-on time with every Azure service in scope and (2) give a 10–15 minute demo plus a story about
governing the work (contracts, counsel, review, CI, security scanning).

Product: `docs/product/prd.md`. Architecture: `docs/architecture/architecture.md`. UI design:
https://claude.ai/artifact/CcsZ5ZWPEqEQMjZTjfawyT (10 clickable screens). Whiteboard:
https://claude.ai/artifact/4d4mqoqW4WTKYZoVkbs9Wy (both private to John; ask him for a screenshot if
you need one).

## 2. Architectural decisions

| ADR | Decision |
|---|---|
| ADR-001 | Container Apps (and a Container Apps job) instead of App Service |
| ADR-002 | Kafka locally, Event Hubs' Kafka endpoint in Azure, one Spring Kafka codebase |
| ADR-003 | Event Grid → Logic App starts the payment processor in Azure; a watcher locally |
| ADR-004 | Portal is a Vite SPA (not Next.js), on Static Web Apps |
| ADR-005 | One Postgres server, one schema and login per service, Flyway |
| ADR-006 | Local-first; Azure on Monday; Cloudflare tunnel fallback if not serving by Monday 6 PM |
| ADR-007 | Mock CIS confirms asynchronously through an ops work queue with auto-confirm |

Stack: Java 21, Spring Boot 3.x, **Maven** (multi-module under `services/`), React 18 + TypeScript +
Vite + MUI, TanStack Query, MSW, Postgres 16, Kafka (KRaft), Keycloak, Mailpit, Bicep + `azd`, GitHub
Actions.

## 3. How we work

- **Process:** John's dev-practices, pinned in `dev-practices.json`; local rules in `.claude/CLAUDE.md`.
- **Lanes:** UI, Services, Data, Platform, Deploy (split off Platform 2026-12-05, NIS-51), one agent each (`docs/process/lanes.md`).
- **Board:** Backlog.md, columns are lanes; dependencies written backwards; `NIS-` ids.
- **Every card:** worktree → plan on the card → counsel if triggered → tests to the risk flag →
  PR `NIS-N: …` → independent reviewer → dispositions on the card → merge → Done.
- **John** reviews once per milestone. Gated steps (Azure spend, repo settings, contract changes) are
  listed in `.claude/CLAUDE.md`.

## 4. Order of work

**Saturday morning, serial foundation** (all other cards depend on these):
- NIS-1 (port process tooling: lanes, card-lock, counsel, reviewer, skills, ready script) — Platform
- NIS-2 (repo scaffold and docker-compose) — Platform
- NIS-4/5/6/7 (the contracts: account API, events, database, payment file) — Services/Data, each
  counselled and restated by the other lane

**Saturday afternoon onward:** the four lanes take from their queues (`tools/board/ready.sh <Lane>`).
**Sunday night:** end to end locally. **Monday:** Azure (6 PM decision point). **Tuesday:** demo.

The cards and their dependencies are on the board; `backlog board` or http://localhost:9505 (the board LaunchAgent, `tools/board/install-board-agent.sh`).

## 5. Implementation notes and gotchas

- **Memory:** Docker Desktop is set to 6 GB and 4 CPUs (2026-12-06), and John trades live from this Mac on weekdays. Cap every
  container (JVM heap, Kafka heap, `mem_limit`), start only what a lane needs (compose profiles), and
  raise the limit only on evidence (an out-of-memory kill or swapping).
- **Service Bus locally is a real Basic namespace** (NIS-33), not the emulator, which needs 8 GB or
  more. The emulator stays as an optional profile.
- **Event Hubs Kafka endpoint:** port 9093, `SASL_SSL`, mechanism `PLAIN`, username `$ConnectionString`,
  password the connection string (or OAUTHBEARER with managed identity). Standard tier or above;
  Basic has no Kafka. Only producer/consumer APIs; no Kafka Streams, no compaction.
- **APIM Consumption** has no developer portal and no built-in Entra integration for that portal, but
  the `validate-jwt` policy works in every tier, which is all we need.
- **Blob SFTP** is billed hourly while enabled; enable it only to demo, disable after.
- **Postgres Flexible Server** can be stopped when idle (7-day maximum); stop it Monday night.
- **Static Web Apps** route fallback must send unknown paths to `index.html` (`staticwebapp.config.json`).
- **Entra redirect URIs** must include the tunnel hostname if the fallback is used.
- **Never log request bodies** on the service-request or payment paths (customer data).
- The portal's API types and mocks are generated from `contracts/account-api.openapi.yaml`; do not
  hand-write types that the spec defines.

## 6. Testing strategy

- One risk flag (`.claude/CLAUDE.md` "Testing"; flagged paths in `docs/process/card-review.md` §1).
- Java: JUnit 5, Mockito, Testcontainers (Postgres, Kafka). Every consumer gets a duplicate-delivery
  test; the payment processor gets a re-drop-the-same-file test and a count-invariant test.
- Portal: Vitest + React Testing Library with MSW; role-gating tests for the ops console.
- End to end: one Playwright test of the move flow (submit → auto-confirm → status CONFIRMED),
  recorded as video and attached to the PR.
- Coverage target relaxed from 80% for this sprint (stated in the README); CodeQL, Dependabot and
  secret scanning run on every PR.

## 7. Definition of Done

Per card: `.claude/CLAUDE.md` "Definition of Done". For the project:
- The move flow and a payment file run end to end on Azure (or the tunnel fallback, said plainly).
- The demo script (`docs/demo-script.md`, Tuesday card) is rehearsed.
- README explains setup, architecture and the relaxed test bar.

## 8. Scale targets

Demo-scale build; design targets for discussion (PRD §4): 1M accounts, 20,000 concurrent users at
peak, 2,000 requests/second burst and 300 sustained at the gateway, 15,000 service requests a day,
200,000 payment rows a night within 15 minutes, status visible in under 2 s p95.

## 9. Files in `docs/`

```
docs/
  README.md                    index
  implementation-handoff.md    this file
  product/prd.md
  architecture/architecture.md
  adrs/README.md, ADR-001 … ADR-007
  contracts/README.md, account-api.md, events.md, database.md, payment-file.md
  process/lanes.md, counsel.md, card-review.md
  process/shared/              dev-practices copies (dp-sync; never edit)
  handoffs/                    lane handoff docs
  journal.md                   running log of work
  knowledge-base.md            learnings
  demo-script.md               (Tuesday)
```
