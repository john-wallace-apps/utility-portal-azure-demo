# NIS-22 counsel: Investigator (2026-12-06 11:48 ET)

Material: the NIS-22 plan at 70ee81c. Repo: worktree wt/NIS-22 (main d953a84); Deploy's Bicep wt/NIS-25 (PR #31, b1eac4a).

## Claims checked

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | opentelemetry-javaagent 2.34.0 on Maven Central | CONFIRMED | maven-metadata.xml `<latest>2.34.0</latest>`; HEAD on the jar returns 200 |
| 2 | Runtime stage, ENTRYPOINT `sh -c exec java $JAVA_OPTS -jar /app/app.jar` | CONFIRMED | services/Dockerfile |
| 3 | Spring Boot 3.5 (built-in `logging.structured.format.console=logstash`) | CONFIRMED | services/pom.xml parent 3.5.16. No logback config or MDC use in any service (grep: none) |
| 4 | Jaeger in compose, OTLP at `jaeger:4317` | CONFIRMED | jaegertracing/jaeger:2.23.0, mem_limit 256m, publishes 4317 and 4318 |
| 5 | Local endpoint `http://jaeger:4317` with no protocol set | WRONG as written (from upstream, not run here) | The OTel Java agent's default `OTEL_EXPORTER_OTLP_PROTOCOL` has been `http/protobuf` since 2.0, and 4317 is Jaeger's gRPC port (4318 is HTTP). Azure differs: the managed agent injects `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` (MS doc, row 13) |
| 6 | x-service anchor carries env for every Java service | CONFIRMED | docker-compose.yml:18. Five JVMs use it: account-service, mock-cis, notification-worker, payment-processor (profile job), payment-watcher (profiles all, data; mem_limit 256m, -Xmx160m). Each other service has mem_limit 320m, -Xmx192m |
| 7 | Memory budget 6 GB | CONFIRMED | compose header "Docker Desktop has 6 GB and 4 CPUs (John, 2026-12-06)". Last measurement (knowledge-base, 2026-12-05) has the JVMs at 59-72 MiB idle, without an agent |
| 8 | Architecture §6: id "generated at the gateway (or the portal) as a W3C traceparent"; logs carry trace id and event id | CONFIRMED | architecture.md:149-152 |
| 9 | Architecture §4, Tracing row | Material omits it | architecture.md:100: Azure = "Application Insights (Java agent; JS SDK in the portal)". The plan picks the Container Apps managed OTel agent instead (its option b is what the doc names) |
| 10 | events.md:30 "attribute is the tracing contract; Kafka headers are not"; envelope requires traceparent | CONFIRMED | events.md:30; envelope.schema.json:7,17 (pattern `^00-[0-9a-f]{32}-[0-9a-f]{16}-[0-9a-f]{2}$`) |
| 11 | Trace.idFrom reads the incoming header; comment says "until the OTel agent arrives (NIS-22)" | CONFIRMED | Trace.java:10-31. Also: `Trace.parent` sets the event's span id from the event id (Trace.java:33-36), and mock-cis ResultEvents.traceparent does the same (ResultEvents.java:47-51). Neither span id belongs to a span any process emits |
| 12 | One relay change covers all three producers | CONFIRMED | OutboxRelay is built in account-service MessagingConfig, mock-cis MessagingConfig, payment-processor ProcessorConfig. The relay runs on @Scheduled threads (OutboxDrain, mock-cis MessagingConfig:62, every OUTBOX_POLL_MS=500), outside any request |
| 13 | Mock-cis path is "consume, outbox" | Incomplete | RequestConsumer stores the event's traceparent in the work item (RequestConsumer.java:90-91). The result event is written later by AutoConfirm (@Scheduled, 1000 ms) or an ops confirm, then the relay sends it. The trace joins only at that relay send |
| 14 | Consumers need no change (agent parents from the header) | UNCHECKABLE here | Record @KafkaListeners: account-service EventConsumers:70,88; mock-cis RequestConsumer:60. Depends on agent behaviour; the plan's re-plan trigger covers it |
| 15 | Notification worker has no Kafka consumer until NIS-18 | CONFIRMED | notification-worker holds only NotificationWorkerApplication.java. NIS-18 is in Services, not started. topics.json names it a consumer of service-request-results and payments |
| 16 | `opentelemetry-api` is a no-op without the agent | Version fact | Not in any pom today. Boot 3.5.16 BOM pins opentelemetry 1.49.0 (spring-boot-dependencies-3.5.16.pom:155) |
| 17 | Dependabot does not watch an ADD URL | CONFIRMED | .github/dependabot.yml: maven, npm, github-actions, docker (/services: FROM images only) |
| 18 | Outbox is a flagged path | CONFIRMED | card-review.md:28. The card's own description still says "Risk flag: unflagged. Counsel: no", which contradicts the plan |
| 19 | Dockerfile and messaging are Services' paths; compose and local/ are Platform's; infra/ is Deploy's | CONFIRMED | lanes.md:11,13,14 (Dockerfile is "shared: any lane adds its own module/COPY line") |
| 20 | Container Apps managed agent injects OTEL_EXPORTER_OTLP_ENDPOINT; App Insights takes logs and traces | CONFIRMED | learn.microsoft.com/azure/container-apps/opentelemetry-agents (ms.date 2026-03-31, updated 2026-06-04): injects ENDPOINT, PROTOCOL (grpc only), RESOURCE_ATTRIBUTES. App Insights destination: logs yes, metrics NO, traces yes. Agent is fixed at 0.5 vCPU / 1.5 GB, one replica, not billed. Settings live at the environment level |
| 21 | Managed agent GA | UNCHECKABLE | The page's title has no "preview", but every ARM, Bicep and Terraform example uses `managedEnvironments@2023-11-02-preview` or `@2024-10-02-preview`. Deploy or the Operator seat could check |
| 22 | Azure is "configuration only" (AC3) | Today's Bicep does not do it | NIS-25 apps.bicep: environment `@2024-03-01` with no `appInsightsConfiguration` or `openTelemetryConfiguration`. Every app gets `APPLICATIONINSIGHTS_CONNECTION_STRING` (apps.bicep:51), which the plain OTel agent does not read. Log Analytics caps at 1 GB/day (resources.bicep:42-55, test-arm.sh:121), and App Insights is workspace-based on it |

## What the material leaves out (facts)

- **Sources of a trace id the plan does not use.** The portal sends no traceparent (grep of apps/: none). In Azure the gateway is APIM (NIS-27), not nginx, so the nginx rule (approach 3) is local only. With no incoming header, the agent's server span starts its own trace id while Trace.idFrom makes a different random one, and the events carry Trace's.
- **A contract the plan does not mention.** account-api.md:43 and the OpenAPI spec say "Every response carries `traceparent`". Today account-service sets no such response header (grep: the only use is the @RequestHeader in ServiceRequestController:52).
- **Span ids nothing emits (row 11).** The event traceparents carry made-up span ids, and nginx emits no span. Spans parented from them have parents that never arrive.
- **Spans from timers and probes (upstream defaults, not run here).** The agent's spring-scheduling instrumentation is on by default: each @Scheduled run (three relay loops at 500 ms, AutoConfirm at 1 s) becomes a trace with JDBC child spans. Health probes (compose every 10 s) and the Status page's 3 s poll (NIS-27 note) each become a server span. These go to Jaeger's in-memory store and, in Azure, against the 1 GB/day cap.
- **Span attributes (upstream defaults).** Kafka spans record `messaging.kafka.message.key`; every topic is keyed by account id (topics.json:2), an id. The only query parameters in the contracts are `status` and `limit`. db statement sanitizing is on by default; the plan says to verify it.
- **Log-safety tests.** Two existing tests read logs, and both predate JSON: RequestLogSafetyTest (CapturedOutput, text) and payment-processor RelayAndLogsTest (ListAppender).
- **Metrics in Azure.** App Insights takes no metrics (row 20). The plan sets OTEL_METRICS_EXPORTER=none locally only.
- **Open cards on the same files.** NIS-54 (outbox relay: per-row commit) and NIS-60 (Kafka to Event Hubs, in services/messaging) both change services/messaging. NIS-25 (In Progress, PR #31) holds infra/modules/apps.bicep, which approach 5 needs. NIS-58 (In Progress) touches account-service and payment-processor config, plus a mock-cis comment in docker-compose.yml. NIS-30's AC2 is "one trace visible in Application Insights across the services".
- **Inherited rules the material obeys:** same image in both places, config from env (CLAUDE.md, Dockerfile header); log ids only (architecture §5, never-exempt class 4); the event contract owns tracing (events.md:30); ADR-006 (local proves the code first); one Docker budget of 6 GB (compose header).
- **Forest tool:** not adopted in this project, so there is no forest output to cite.
