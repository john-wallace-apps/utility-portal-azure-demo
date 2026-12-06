---
id: NIS-22
title: >-
  Observability: OpenTelemetry agent, Jaeger, traceparent through events, JSON
  logs
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T05:34:57Z'
updated_date: '2026-12-06 16:44'
labels:
  - sun
dependencies:
  - NIS-2
  - NIS-5
priority: medium
ordinal: 4400
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Platform. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

One trace from the portal's request through the Account Service, Kafka, the Mock CIS and the Notification Worker. OTel Java agent in every service image; Kafka propagation via the CloudEvents `traceparent` attribute; structured JSON logs with trace id; Jaeger in compose. The same agent exports to Application Insights in Azure by config.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 A move request shows as one trace in Jaeger across all services
- [ ] #2 Logs are JSON with trace_id and no customer data
- [ ] #3 Switching the exporter to Application Insights is configuration only
<!-- AC:END -->
