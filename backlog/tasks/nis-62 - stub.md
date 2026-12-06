---
id: NIS-62
title: >-
  Compose creates the Kafka topics (and their .dlt topics) from
  contracts/events/topics.json
status: In Progress
assignee:
  - platform
created_date: '2026-12-06 06:23'
updated_date: '2026-12-06 15:58'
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
