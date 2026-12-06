---
id: NIS-48
title: >-
  Payment processor is a job: drop its gateway health route, direct port and
  README lines
status: Done
assignee:
  - platform
created_date: '2026-12-05 22:09'
updated_date: '2026-12-06 05:52'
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

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 The gateway health route no longer names payment-processor, and test-gateway proves it is 404
- [x] #2 No file advertises a payment-processor port (ports.sh offset 13 reserved)
- [x] #3 test-ports and test-gateway green under /bin/bash
<!-- AC:END -->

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

## Review dispositions — round 1 (4932690..8ec6798), reviewer agent type
Verdict: no FIX NOW. Never-exempt: none touched.
- F1 knowledge-base.md:72 and journal falsely say Docker Desktop cannot mount the scratchpad (reviewer mounted it, exit 0; my failure was the missing api-cors.inc): FIXED in 4205c40 (DEFER, fixed because it is one line and a false rule misleads).
- Inner 1 test-gateway.sh:31 dies at docker port under set -e before printing nginx's logs when the gateway exits (pre-existing, outside the range): GAP — if we do nothing: a broken template shows only "No public port '80/tcp'", costing a few minutes' debugging (the KB entry now says so).
- Inner 2 test-ports.sh:12 checks .env.example against ports.sh one way only, so a stale extra port line passes (pre-existing, outside the range): GAP — if we do nothing: a re-added stale port line goes uncaught; today none exists (reviewer's git grep).
- CodeQL: configured, check green, open alerts on refs/pull/28/merge: [].
- CI: all checks pass at 8ec6798.
- examined: range origin/main...8ec6798, 7 files +20/-7; .env.example, README.md, docs/journal.md, docs/knowledge-base.md, local/nginx/templates/default.conf.template, tools/dev/ports.sh, tools/dev/test-gateway.sh; card, PR body, template in full, test-gateway setup, test-ports; reviewer.md, code-review.md, card-review.md, nis-implement §3; test-ports, test-gateway, bite run on main's templates, live curls on upd-platform, docker inspect, lsof 17413, scratchpad mount check, git grep for payment-processor / PAYMENT_PROCESSOR_PORT / 17413 / 17N13 / 17013.

## Review dispositions — round 2 (8ec6798..4205c40), reviewer agent type
Verdict: no FIX NOW; converged. Never-exempt: none touched.
- R2-F1 knowledge-base.md:71-72 "never showing nginx's error" is too strong (timing: if docker port wins the race, the script prints nginx's logs): DROPPED — the reviewer's reason: PLAUSIBLE, near-zero cost, the other outcome is the more helpful one; round 2 FIX NOW needs CONFIRMED.
- CodeQL: open alerts on refs/pull/28/merge: [].
- CI at 4205c40: services job red on payment-processor RelayAndLogsTest (netty "Connection reset by peer", the flake NIS-52 targets; passed at 8ec6798; docs-only delta). Failed job re-run requested.
- Note: the reviewer's chained test-gateway runs continued past the Coordinator's Docker-restart hold; the kill was denied by the permission classifier for both of us, so the runs were waited out.
- examined: range 8ec6798..4205c40 (+3/-3, docs/journal.md, docs/knowledge-base.md); test-gateway.sh setup lines 1-60; reviewer.md; code-review.md; the card; test-ports, test-gateway x2, missing-include run; CodeQL alerts; gh pr checks 28; gh run view 47613818584 --log-failed; /code-review high.

## Review dispositions — round 3 (4205c40..4135704, the merge of main for a journal conflict), reviewer agent type
Verdict: no FIX NOW; converged. The merge adds exactly the PR's 7 files beyond main; PR content unchanged (only a knowledge-base index hash differs); journal conflict kept both entries in time order.
Inner /code-review findings, all in main's NIS-52 files arriving through the merge, none caused by this PR:
- 1 payment-processor pom.xml:57 Netty 4.2 can return via another Azure SDK artifact (NIS-60): ROUTED Data.
- 2 BlobInbox.java:97 transport/identity fetch failure skips the second drain and summary: ROUTED Data — already NIS-61.
- 3 InboxRun.java:50 archive-failure line says "duplicate run" when the blob was replaced (412): ROUTED Data.
- 4 InboxRunTest.java:225 no-URL-logged check cannot fail: ROUTED Data — already NIS-61.
- 5 InboxRunTest.java:189 ListAppender on root logger records every thread: ROUTED Data.
- 6 BlobInbox/InboxRun mutual dependency: ROUTED Data.
- 7 cards' assignee written "@data": DROPPED — that is the backlog CLI's own rendering of assignee (NIS-59 shows "@platform" the same way).
- CodeQL: open alerts on refs/pull/28/merge: []. CI at 4135704: all green.
- examined: range 4205c40..4135704 (25 files, +394/-22; PR net 7 files +19/-7); remerge diff of docs/journal.md; knowledge-base.md 60-80; compose payment-processor block; test-gateway.sh 1-40; the card, reviewer.md, code-review.md, card-review.md, nis-implement §3; test-ports, test-gateway; gh pr checks x2; code-scanning alerts; git grep for stale references; /code-review high.

Closing (PR #28, squash 18406ac): shipped as planned. Gateway health route without payment-processor (now 404, tested; the test gets 502 on the old template); PAYMENT_PROCESSOR_PORT out of ports.sh, .env.example, README (offset 13 reserved); README health line fixed; journal and knowledge-base entries.
Size: planned S (<20 code) -> actual 6 code / 3 comment / 2 test / prose excluded (journal, KB).
Review: 3 rounds, reviewer agent type. R1 one DEFER (false KB claim) fixed + 2 pre-existing GAPs; R2 one nit dropped; R3 the merge-of-main, clean, 6 findings in Data's NIS-52 files routed to Data. CI and CodeQL green at the merged head 4135704.
Left open: payment-watcher's missing healthcheck makes compose up --wait exit 1 on profile all (asked John; proposed folding into NIS-59).
<!-- SECTION:NOTES:END -->
