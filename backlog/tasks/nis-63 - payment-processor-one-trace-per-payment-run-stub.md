---
id: NIS-63
title: 'payment-processor: one trace per payment run, not one per outbox insert'
status: Later
assignee:
  - data
created_date: '2026-12-06 17:33'
updated_date: '2026-12-06 17:34'
labels: []
dependencies:
  - NIS-22
priority: low
ordinal: 41000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Data. Risk flag: unflagged if it only wraps existing work in a span; flagged if it touches posting or the outbox write order (class 3). Counsel: no if S.

From Platform (nisource-interview-4b), a gap found in NIS-22 (observability), 2026-12-06: with the OTel agent attached, one payment run (PAY-20261204.csv through the watcher) makes 1,842 root traces, each a lone "INSERT utility.outbox" span. The watcher's processing loop runs outside any span, and scheduling instrumentation is off on purpose. services/messaging's OutboxRelay.drain is already quiet (NIS-22).

Fix options (Platform's): run each run's work under one "payment run" span (opentelemetry-api), so a file is one trace with run id and counts as attributes, never names, accounts or amounts; or under an unsampled parent, as OutboxRelay.drain does. The first also demos better: one trace per file in Jaeger and Application Insights.

If we do nothing: about 1.8k one-span traces per file, cluttering Jaeger and counting against Azure's 1 GB/day log cap.

Also from NIS-22: payment-watcher's mem_limit goes from 256m to 320m (the agent took it to 251 MiB on a payment run).
<!-- SECTION:DESCRIPTION:END -->
