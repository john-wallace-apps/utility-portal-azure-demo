---
id: NIS-48
title: >-
  Payment processor is a job: drop its gateway health route, direct port and
  README lines
status: In Progress
assignee:
  - platform
created_date: '2026-12-05 22:09'
updated_date: '2026-12-06 05:10'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 00:06 ET (Platform, 7a, at hand-off): sequencing with Data's NIS-20 (local payment-file ingress), which edits docker-compose.yml with Platform's agreement: a payment-watcher service (payment-processor image, PAYMENT_WATCH=true, off the gateway, no health route), and the sftp service becomes rclone serve sftp onto Azurite (John: "ok", 2026-12-05). Whichever lands second rebases; the existing payment-processor job service is the overlap. Also Services' NIS-14 adds KAFKA_BOOTSTRAP_SERVERS and SEED=true to the account-service block (agreed, on NIS-14).
<!-- SECTION:NOTES:END -->
