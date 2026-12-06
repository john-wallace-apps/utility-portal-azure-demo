---
id: NIS-48
title: >-
  Payment processor is a job: drop its gateway health route, direct port and
  README lines
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 22:09'
updated_date: '2026-12-06 05:26'
labels:
  - sat
dependencies:
  - NIS-19
ordinal: 4100
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S). Plan on this card before code.
From NIS-19's review round 1 (Data, nisource-interview-3a, 2026-12-05): the payment processor is now a run-once JOB with no web server, in compose profile `job` (PR #17). Run: `docker compose --profile job run --rm -e PAYMENT_FILE=/samples/PAY-20261204.csv payment-processor`.
Stale after PR #17 merges:
- local/nginx/templates/default.conf.template:41, the payment-processor alternative in the /actuator/health route (and tools/dev/test-gateway.sh if it probes it);
- README.md ~36-37 and 81 (health through the gateway, direct port 17N13);
- PAYMENT_PROCESSOR_PORT in tools/dev/ports.sh, .env.example and the README port table (keep test-ports.sh green; decide whether to drop the slot or leave it reserved);
- docker-compose.yml's `ports:` line on payment-processor, if PR #17 has not already removed it.
If we do nothing: the gateway health route and README point at a service that never listens; a stack check or the demo script probing it gets a 502.
<!-- SECTION:DESCRIPTION:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (2026-12-06 00:10 ET, Platform, nisource-interview-03). S, unflagged, no counsel (S, no contract, no .claude/ or docs/process/ change).
Still wanted? Yes: the gateway still routes /payment-processor/actuator/health to a container that never listens (502), and README/.env.example advertise a direct port nothing binds.
Rebase: none needed. NIS-20 (PR #25) and NIS-14 (PR #26) are both merged; compose's payment-processor already has no ports: line and payment-watcher is off the gateway.
Scope:
1. local/nginx/templates/default.conf.template: drop payment-processor from the health route regex (falls to location / -> 404).
2. tools/dev/test-gateway.sh: add "/payment-processor/actuator/health is 404" (the route's removal is tested, not just made).
3. tools/dev/ports.sh: drop PAYMENT_PROCESSOR_PORT from PORT_OFFSETS; offset 13 stays RESERVED by a comment (the file's rule: never renumber). .env.example: drop the line (test-ports.sh keeps it a copy).
4. README.md: health line without payment-processor (and drop the stale "API routes come with NIS-21"); port table row 17N10 to 17N12, 17N13 reserved.
Decision: drop the slot from the map but reserve the offset, rather than keep an unused variable: nothing reads PAYMENT_PROCESSOR_PORT (git grep), and an advertised port nothing binds is the drift this card removes.
Tests: tools/dev/test-gateway.sh and tools/dev/test-ports.sh with /bin/bash (CI tools job is bash 3.2). Drive: main-root stack not touched; lane stack platform up, curl the gateway's payment-processor health (404) and account-service health (200).
Out of scope: Kafka topic creation in compose (no card yet; asked John). Band: under 20 lines of code.
Acceptance: the route is gone and tested 404; no file advertises a payment-processor port; test-ports and test-gateway green.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:06 ET (Platform, 7a, at hand-off): sequencing with Data's NIS-20 (local payment-file ingress), which edits docker-compose.yml with Platform's agreement: a payment-watcher service (payment-processor image, PAYMENT_WATCH=true, off the gateway, no health route), and the sftp service becomes rclone serve sftp onto Azurite (John: "ok", 2026-12-05). Whichever lands second rebases; the existing payment-processor job service is the overlap. Also Services' NIS-14 adds KAFKA_BOOTSTRAP_SERVERS and SEED=true to the account-service block (agreed, on NIS-14).

2026-12-06 00:26 ET (Platform, 03): built on NIS-48-processor-job-cleanup (47e8b3d, 5e2bdbf).
Tests: /bin/bash tools/dev/test-ports.sh -> all pass; /bin/bash tools/dev/test-gateway.sh -> all passed, incl. new "/payment-processor/actuator/health is 404". Bite: the same test against main's templates (GATEWAY_TEMPLATES=<copy of both files>) -> "FAIL: /payment-processor/actuator/health is 404: got '502 <html>', want 404".
Driven on upd-platform (lane-stack up platform, from the worktree): curl 127.0.0.1:17400/<svc>/actuator/health -> account-service 200, mock-cis 200, notification-worker 200, payment-processor 404; lsof :17413 -> no listener.
Found (pre-existing, NOT this card): compose up --wait fails on profile all: "container upd-platform-payment-watcher-1 has no healthcheck configured" (NIS-20's watcher has healthcheck disable; Compose v5.0.0 --wait rejects it). Every container is up; the README's start command and lane-stack up main/platform exit 1. Asked John whether to card it.
<!-- SECTION:NOTES:END -->
