---
id: NIS-62
title: >-
  Compose creates the Kafka topics (and their .dlt topics) from
  contracts/events/topics.json
status: Done
assignee:
  - platform
created_date: '2026-12-06 06:23'
updated_date: '2026-12-06 16:36'
labels:
  - mon
dependencies: []
priority: medium
ordinal: 40000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S). Plan on this card before code.
Routed to Platform by NIS-19 (payment processor, "Platform: compose topic creation (payments, 3 partitions)") and NIS-14 (service requests API: "Kafka topic creation in compose from topics.json: Platform's"); no card held it until John's "2. yes" (2026-12-06).
Today compose creates no topics: tests create them in Testcontainers, and lane drives created them by hand. A fresh stack's consumers wait for topics that do not exist.
Shape: a one-shot kafka-init service (the kafka image, depends_on kafka healthy) that reads contracts/events/topics.json (mounted read-only) and creates each topic with its partitions and each <topic>.dlt with deadLetterRetentionDays, idempotently (--if-not-exists); services that consume depend on it completing. topics.json stays the one home: no topic names typed in compose. Mind `up --wait` with a one-shot service (service_completed_successfully), and the 6 GB Docker budget (kafka-init exits, so no standing cost).
If we do nothing: every fresh stack, and the demo's first run, needs topics created by hand or consumers sit idle.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 On a fresh stack (down --wipe, up), every topic and .dlt topic in topics.json exists with the stated partitions and DLT retention
- [x] #2 A second up is a no-op for topics (idempotent)
- [x] #3 No topic name is typed in compose or a script: topics.json is read
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
2026-12-06 11:10 ET, plan (Platform, nisource-interview-4b). S, unflagged, no counsel (S, not a seam card: topics.json is ratified and only read).

**Still wanted?** Yes. If we do nothing: every fresh stack and the demo's first run need six topics typed by hand (NIS-14's drive did), or account-service's consumers sit idle; and `payments` auto-creates with 1 partition, against the contract.

**Scope.** A one-shot `kafka-init` compose service that creates the six topics from `contracts/events/topics.json` (3 partitions each; `.dlt` topics get the source's partitions and `deadLetterRetentionDays` as retention.ms), idempotently, and turns broker auto-create off (events.md:53 "Nothing is auto-created"). Every service that produces or consumes Kafka waits for it. Done = the three ACs, driven on the platform lane stack.

**Approach.**
- `local/kafka/CreateTopics.java`: a single-file Java program run by the Kafka image's own JDK (`java -cp '/opt/kafka/libs/*' CreateTopics.java`; the image has jdk.compiler, Jackson 2.21 and kafka-clients 4.3.2, checked). Reads topics.json with Jackson, AdminClient: create missing topics; an existing topic with FEWER partitions is raised to the stated count (heals the 1-partition `payments` left on lane volumes by auto-create, no wipe needed); MORE partitions fails loudly (Kafka cannot shrink; the line says `down --wipe`); `.dlt` retention set with incrementalAlterConfigs every run (idempotent). Prints one line per topic: created / exists / raised. Exit non-zero on any error.
- `docker-compose.yml`: `kafka-init` (image apache/kafka:4.3.2, profiles [all, platform, data, services], restart "no", mem_limit 256m, small heap, topics.json and the script mounted read-only, depends_on kafka healthy). Broker: `KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"`. `depends_on: kafka-init: service_completed_successfully` on account-service, payment-watcher and payment-processor (the producers and consumers in compose today). mock-cis gains Kafka in Services' NIS-17 (PR #32): I message Services to use the same condition there rather than edit their block.
- Check `up --wait` with a one-shot service on Compose v5.0.0 (a depended-on completed service must not fail the wait); if it does, re-plan.
- Docs: compose header comment; knowledge-base line (one-shot + up --wait result); journal.

**Reversibility.** Easy: compose and a script. Turning auto-create off is the one behaviour change for other lanes: a producer to a missing topic now fails instead of silently making a 1-partition topic. That is the contract; kafka-init gates every Kafka user, so a normal `up` sees no difference.

**What already knows this.** Sources/holders of the topic list: `contracts/events/topics.json` (the one home, read here), contracts-java `Topics` (checked against topics.json by its test; tests create topics from it in Testcontainers), Deploy's Bicep (six event hubs from the same file, NIS-25). Inherited rules: events.md:52-54 (six topics, DLT = source partitions, 7 days, nothing auto-created); NIS-5 counsel (topics.json read by compose init); NIS-19 architect (never create topics from service code); account-service `missing-topics-fatal: false` (it waits; stays). This card adds no second list: no topic name typed in compose or the script.

**Forest signals and grade.** One new reader of an existing home; no fact duplicated. Grade: clean.

**Debt.** Removes the hand-typed `kafka-topics.sh` step from drives (NIS-14's drive.md). Adds none.

**NOT DOING.**
- Lowering partitions or changing other configs on existing topics: if we do nothing: a topic made with MORE than 3 partitions makes kafka-init fail with a `down --wipe` line (none exist today).
- A test suite for the script: unflagged; verified by driving (fresh, second up, a stale 1-partition topic). If we do nothing: a later topics.json change is checked by the next drive, not CI.
- Main stack (`.env`): same file, so it gets it; I drive only the platform lane stack (main stack is not mine to wipe).

**The way out.** If kafka-init fails, dependent services do not start; its log names the topic and the fix (`lane-stack.sh down <lane> --wipe`). Tested with the stale-topic case.

**For the implementer.** Same image locally and in Azure is unaffected (compose only; Azure topics are Bicep's). Bootstrap from env (`KAFKA_BOOTSTRAP_SERVERS`, default kafka:9092), no localhost baked in. No secrets. Stay in Platform paths (docker-compose.yml, local/). Docker is shared (6 GB): kafka-init exits, so no standing cost; keep upd-platform down after driving.

**Size band.** S (about 70 code lines). **Re-plan trigger:** about 150 code lines, a design decision not above (e.g. `up --wait` rejects the one-shot), or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 11:02 ET, RE-PLAN (Platform, 4b). The plan's premise was wrong: apache/kafka:4.3.2's JRE is jlinked without jdk.compiler, so `java CreateTopics.java` fails ("Module jdk.compiler not in boot Layer"; my check grepped "compiler" and counted java.compiler). Options: (a) shell in the Kafka image, grep/awk over topics.json plus kafka-topics.sh per topic: no JSON parser, breaks on a reformat, about 12 JVM starts; (b) compile the same Java at image build: local/kafka/Dockerfile, stage 1 eclipse-temurin:21-jdk (cached, the services build's own base) compiles against /opt/kafka/libs copied from apache/kafka:4.3.2, stage 2 apache/kafka:4.3.2 plus the class. Chosen (b): a real JSON parser, one JVM, topics.json still read at run time (mounted), both base images already pulled. kafka-init gets `build: ./local/kafka` instead of `image:`. Everything else in the plan stands. Size still S (about 10 lines added).

2026-12-06 11:09 ET, DRIVE (Platform, 4b), upd-platform project from wt/NIS-62 (compose = docker compose -p upd-platform with .env and the platform stack env):
- Stale case: down -v; up --wait kafka; kafka-topics --create payments --partitions 1; run --rm kafka-init -> "created" x5, "raised payments from 1 to 3 partitions", "6 topics as topics.json states", exit 0.
- kafka-topics --describe: all six PartitionCount 3; the three .dlt have retention.ms=604800000 (7 d), sources none. AC1.
- Second run: "exists" x6, exit 0. AC2.
- Auto-create off: kafka-console-producer to no-such-topic -> "TimeoutException: Topic no-such-topic not present in metadata after 5000 ms"; --list shows only the six.
- Too wide: alter service-requests to 4 partitions; kafka-init exit 1 "service-requests has 4 partitions, topics.json says 3; Kafka cannot shrink a topic: run tools/dev/lane-stack.sh down <stack> --wipe".
- Fresh, up --wait kafka-init account-service: exit 0 in 37 s; kafka-init "Exited", account-service Healthy after it; its log "partitions assigned: [payments-0, payments-1, payments-2]" and the same for service-request-results. A second up: exit 0, kafka-init re-ran as a no-op (6 "created" lines in all, two "6 topics" lines).
- Real entry point: lane-stack.sh down platform --wipe; lane-stack.sh up platform -> exit 0 in 2:12; 12 services healthy, kafka-init Exited (0). Stack down after.
- AC3: grep for the topic names in docker-compose.yml and local/kafka/* -> no match.
Size: 78 code / 14 comment / 0 test (S).
Seam: mock-cis gains Kafka in Services' NIS-17 (PR #32). Whichever of PR #32 and this PR lands second gives mock-cis `kafka-init: { condition: service_completed_successfully }`; Services told.

2026-12-06 11:10 ET, PR #37 open at 11edd1b; reviewer (reviewer type) round 1 running. Next: dispositions, CI, merge.

## Review dispositions — round 1 (merge-base 1453f8f..11edd1b)
- F1 `--profile job run` rejected the project (payment-processor depends on kafka-init, which is not in profile job): FIXED — reproduced ("depends on undefined service kafka-init"); the job's dependency is `required: false`; `--profile job config --services` prints payment-processor. Re-driven: the README job command on a rebuilt image, exit 0, "PAY-20261204.csv NEEDS_REVIEW rows=1845 posted=1842". 91e3d62.
- F2 mock-cis (Kafka since NIS-17, PR #32 merged first) did not wait for kafka-init: FIXED — merged main (journal conflict kept in time order), mock-cis gains `kafka-init: service_completed_successfully`. Re-driven: lane-stack down platform --wipe, up platform exit 0 in 2:50; mock-cis "Up 45 s", kafka-init "Exited (0) 46 s ago"; mock-cis "partitions assigned: [service-requests-0, service-requests-1, service-requests-2]". 91e3d62.
- F3 CI and CodeQL not run (journal conflict blocked the merge ref): DEFER to the merge gate; the rebase is pushed.
- F4 describeTopics straight after createTopics may race metadata: GAP — if we do nothing: an occasional fresh up fails once and a second up heals it (not seen in 4 fresh runs).
- F5 the too-wide fix line names only lane-stack.sh: DROPPED — the reviewer's reason: the message is still actionable.
- F6 lane-stack.sh header's profile list omits kafka-init: DROPPED — the reviewer's reason: a pre-existing second copy, misleads no action.
- Inner tool: raising partitions can reorder per-account events; source configs not reconciled: DROPPED — the plan accepted the raise and lists configs under NOT DOING.
- Drive note: a stale pre-NIS-48 payment-processor image (`run` does not rebuild) started as a server; stopped after 10 min, it posted nothing (log has no file lines). Rebuilt with `--profile job build` first.
- CodeQL: no analysis on refs/pull/37/merge at round 1 (F3).
- examined: the card (worktree and main), code-review.md, card-review.md, reviewer.md, nis-implement §3, the full diff, docker-compose.yml in full and merged with main, topics.json, events.md topics, lane-stack.sh header and profile logic, mock-cis application.yml on main, a grep of services/ for DLT and missing-topics settings, ci.yml and codeql.yml triggers; commands: gh pr view 37, gh pr checks 37, code-scanning alerts and analyses, gh pr view 32, git diff/log on the range, git merge-tree origin/main 11edd1b, docker compose config --services with --profile job on the PR and main, two scratch compose files (--dry-run, required: false), /code-review high on the range.

## Review dispositions — round 2 (11edd1b..91e3d62)
- F1 `required: false` also skips a kafka-init that exited 1 when kafka-init's profile is active for the job: GAP — if we do nothing: a job started beside a failed kafka-init runs anyway; its sends stay pending in the outbox (no row lost or posted twice), and account-service and mock-cis are already down so the operator sees the failure.
- F2 journal bullet omits mock-cis and the optional job wait; the cross-profile depends_on gotcha is not in the knowledge base: GAP — if we do nothing: the gotcha lives only in round 1's dispositions on this card.
- F3 `missing-topics-fatal` comment "compose creates none" stale in mock-cis and account-service application.yml: DROPPED — the reviewer's reason: the setting is still right and the files are Services'.
- Inner 4 mock-cis's work-queue lookup cannot work in the data profile (account-service not in it; no keycloak wait): ROUTED Services — pre-existing from NIS-17, told by message.
- CodeQL: no open alerts on refs/pull/37/merge; javascript-typescript done (0), java-kotlin pending at review; re-read at the merge gate.
- examined: the card, reviewer.md, code-review.md, card-review.md, docker-compose.yml, topics.json, DeadLetters.java, mock-cis and account-service application.yml, payment-processor README, notification-worker block, ci.yml stack job; commands: gh pr view/checks 37, CodeQL alerts and analyses, git log --graph, diff --stat, show --cc 91e3d62, diff 461d621 91e3d62, compose config --services for job, job+platform, data, services, platform, all; compose --dry-run of the job; a scratch-clone drive of kafka-init (fresh and second up, describe); a busybox required:false vs true test; /code-review high on the range.

CLOSING (Platform, 4b). Shipped in PR #37 (squash e8c1cf3): the one-shot kafka-init (local/kafka/CreateTopics.java, compiled by local/kafka/Dockerfile on the Kafka image) creates the six topics from contracts/events/topics.json, 3 partitions each, .dlt retention 7 days; raises a narrower stale topic, fails on a wider one with a wipe line. Broker auto-create off. account-service, mock-cis and payment-watcher wait for it; the payment-processor job's wait is optional (round-1 F1), so `--profile job run` still resolves.
Size: planned S -> actual 79 code / 16 comment / 0 test / prose (journal, knowledge base).
Review: 2 rounds. Round 1: 2 FIX NOW fixed (job command rejected; mock-cis wait after NIS-17), 1 GAP, 3 dropped. Round 2: clean; 2 GAPs (optional job wait skips a failed init; journal and KB omit the round-1 gotcha), 1 dropped, 1 routed to Services (mock-cis lookup in the data profile).
Checks: CI success, CodeQL success, 0 open alerts on refs/pull/37/merge at 91e3d62.
<!-- SECTION:NOTES:END -->
