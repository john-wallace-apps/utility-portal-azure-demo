---
id: NIS-62
title: >-
  Compose creates the Kafka topics (and their .dlt topics) from
  contracts/events/topics.json
status: In Progress
assignee:
  - platform
created_date: '2026-12-06 06:23'
updated_date: '2026-12-06 16:10'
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
- [ ] #1 On a fresh stack (down --wipe, up), every topic and .dlt topic in topics.json exists with the stated partitions and DLT retention
- [ ] #2 A second up is a no-op for topics (idempotent)
- [ ] #3 No topic name is typed in compose or a script: topics.json is read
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
<!-- SECTION:NOTES:END -->
