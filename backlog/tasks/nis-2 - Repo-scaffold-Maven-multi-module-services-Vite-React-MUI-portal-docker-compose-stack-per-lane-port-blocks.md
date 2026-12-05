---
id: NIS-2
title: >-
  Repo scaffold: Maven multi-module services, Vite + React + MUI portal,
  docker-compose stack, per-lane port blocks
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:46Z'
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
- [ ] #1 mvn -f services/pom.xml verify passes with one trivial test per module
- [ ] #2 npm test and npm run build pass in apps/portal
- [ ] #3 docker compose up brings up every container healthy; each service answers /actuator/health through the gateway
- [ ] #4 tools/dev/lane-stack.sh up <lane> runs a second stack on its own port block alongside the first
- [ ] #5 README explains setup, the profiles and the memory the Service Bus emulator needs
- [ ] #6 The main stack's portal answers on :5183 and each lane's block avoids the ports listed above; README covers tools/dev/chrome-debug.command and the chrome-devtools MCP setup
<!-- AC:END -->
