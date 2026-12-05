---
id: NIS-48
title: >-
  Payment processor is a job: drop its gateway health route, direct port and
  README lines
status: Platform
assignee:
  - platform
created_date: '2026-12-05 22:09'
updated_date: '2026-12-05 22:09'
labels:
  - sat
dependencies:
  - NIS-19
ordinal: 29000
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
