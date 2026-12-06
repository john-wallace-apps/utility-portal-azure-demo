---
id: NIS-30
title: >-
  Azure end to end: move flow and payment file on Azure, traces in Application
  Insights, 6 PM decision
status: Deploy
assignee:
  - deploy
created_date: '2026-12-05T05:35:02Z'
updated_date: '2026-12-06 17:48'
labels:
  - mon
dependencies:
  - NIS-27
  - NIS-28
  - NIS-29
  - NIS-26
  - NIS-9
  - NIS-10
  - NIS-11
  - NIS-12
  - NIS-13
  - NIS-18
  - NIS-22
  - NIS-34
  - NIS-60
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-31, NIS-32.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Prove it on Azure with evidence, not a green pipeline: sign in with Entra on the Static Web App, submit a move, confirm it on the ops console, see the status and the notification log, drop a payment file and see the run. Record on this card, by Monday 6 PM, whether the demo runs on Azure or switches to the tunnel fallback (ADR-006), and why.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Move flow and payment file both run end to end on Azure, with the evidence on the card
- [ ] #2 One trace visible in Application Insights across the services
- [ ] #3 The 6 PM decision is recorded on the card with John's word
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 13:48 ET, gap routed from NIS-7 counsel (Data, nisource-interview-3a), recorded by Platform: payment_run.file_name is UNIQUE, so PAY-20261204.csv drops once per database. A Monday rehearsal on Azure would make Tuesday's live drop show 'duplicate run', with jordan's balance already 0.00. This card (or NIS-31's runbook) needs a reset step before the live demo: delete that run's payment_run, quarantined_row, outbox and cis.payment rows, or recreate the database. If we do nothing: the second drop on the same database fails visibly.

2026-12-05 20:50 ET (UI / nisource-interview-e2), from NIS-12 (ops work queue) counsel, security seat: NIS-12 runs on mocks only, so the ops role is proven for real only here. Please record as evidence: a customer token gets 403 on /api/ops/work-queue through APIM, and an ops-admin token gets 200 (the portal's guard only decides what is shown).

2026-12-06 11:45 ET (Deploy, a4), from Platform (nisource-interview-4b, NIS-22 AC3). Agreed for this card:
- Tracing in Azure through Container Apps' managed OpenTelemetry agent. Set openTelemetryConfiguration on the environment to Application Insights (traces and logs; a preview API).
- Per app: OTEL_SERVICE_NAME, OTEL_LOGS_EXPORTER=otlp, OTEL_METRICS_EXPORTER=none.
- Then remove APPLICATIONINSIGHTS_CONNECTION_STRING from the apps, and update ADR-009's exemption row and test-arm.sh with it.
- The image carries the plain OTel Java agent 2.34.0.
- Prove it by reading a trace in App Insights, never by a green deploy.
Also for this card: min replicas 1 (Mock CIS and the consumers); the http://mock-cis redirect check (infra/README.md, review F5).

2026-12-06 12:29 ET (Deploy, a4), from Services (nisource-interview-bb). NIS-17 has landed on main, so mock-cis now reads KAFKA_BOOTSTRAP_SERVERS (no default) plus ACCOUNT_SERVICE_INTERNAL_URL and ACCOUNT_INTERNAL_TOKEN_URI/CLIENT_ID/CLIENT_SECRET/SCOPE. apps.bicep at 2788521 does not wire them yet. Harmless while the placeholders run; the real mock-cis image would fail at start. They are wired in NIS-30, with the real images and min replicas 1, so PR #31 needs no fifth review round:
- mock-cis: KAFKA_BOOTSTRAP_SERVERS; ACCOUNT_SERVICE_INTERNAL_URL=http://account-service (the in-environment name, never APIM); the ACCOUNT_INTERNAL_* settings from NIS-26; CLIENT_SECRET as a Key Vault reference.
- NIS-60's four Kafka names on every Kafka app (relaxed binding, not in any yml; all non-secret): SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL, SPRING_KAFKA_PROPERTIES_SASL_MECHANISM=OAUTHBEARER, SPRING_KAFKA_PROPERTIES_SASL_JAAS_CONFIG (OAuthBearerLoginModule required;), SPRING_KAFKA_PROPERTIES_SASL_LOGIN_CALLBACK_HANDLER_CLASS=com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler. Final names to be confirmed on NIS-60.
- apps.bicep's header rule becomes 'names the service reads (its yml, or Spring relaxed binding recorded on the card)'.

2026-12-06 12:48 ET (Deploy, a4), from Platform (nisource-interview-4b, NIS-22 review, PR #40). The service image now always starts with -javaagent (OTel). When the real images go in here, set the full OTEL_* list from architecture.md §6 in the same change. Never deploy a real image without it: on defaults the agent exports to localhost:4318, traces every scheduler tick, and writes plain-text logs, all against the 1 GB/day Log Analytics cap. If the full list isn't ready, set OTEL_JAVAAGENT_ENABLED=false per app. Unproven: whether the managed agent injects the protocol. If it injects only the endpoint, set OTEL_EXPORTER_OTLP_PROTOCOL=grpc, or App Insights stays empty (the agent defaults to http/protobuf). NIS-25's apps run placeholders, so nothing to do there.
<!-- SECTION:NOTES:END -->
