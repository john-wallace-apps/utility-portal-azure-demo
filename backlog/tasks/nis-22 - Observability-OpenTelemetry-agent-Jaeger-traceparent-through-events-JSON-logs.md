---
id: NIS-22
title: >-
  Observability: OpenTelemetry agent, Jaeger, traceparent through events, JSON
  logs
status: Done
assignee:
  - platform
created_date: '2026-12-05T05:34:57Z'
updated_date: '2026-12-06 17:48'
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
Lane: Platform. Risk flag: FLAGGED (the outbox relay; the rest is verified by driving). Counsel: yes (seam card; plan note 2026-12-06). Plan on this card before code.

One trace from the portal's request through the Account Service, Kafka, the Mock CIS and the Notification Worker. OTel Java agent in every service image; Kafka propagation via the CloudEvents `traceparent` attribute; structured JSON logs with trace id; Jaeger in compose. The same agent exports to Application Insights in Azure by config.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 A move request shows as one trace in Jaeger across all services
- [x] #2 Logs are JSON with trace_id and no customer data
- [x] #3 Switching the exporter to Application Insights is configuration only
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
2026-12-06 11:55 ET, plan (Platform, nisource-interview-4b; John: "you take it"). Risk flag: FLAGGED (touches the outbox relay, card-review §1), so tests first and the guard proven by deletion. Counsel: YES (seam card: Services' and Data's code, Deploy's Azure config); situational seats Operator (Azure export, Container Apps) and Compliance and security (logs and customer data).

**Still wanted?** Yes. If we do nothing: no trace anywhere (Jaeger runs empty), logs are plain text with no trace id, NIS-30 (Azure end to end) has no "traces in Application Insights" to show, and the demo loses its observability talking point.

**Scope (smallest version that demos the point).** One move request = one trace in Jaeger: gateway -> account-service (HTTP, DB, outbox) -> Kafka -> mock-cis (consume, outbox) -> Kafka -> account-service (result consumer). JSON console logs with trace_id/span_id on every service. In Azure, the same image exports by environment only. Done = the three ACs, driven on the platform stack, with the trace's span list and a log sample on the card.

**The goal it serves.** Azure hands-on and the demo: tracing is a named architecture point (architecture.md §6, the "Tracing" row) and NIS-30's "traces in Application Insights".

**Approach (what changes, where; owner in brackets).**
1. Agent in the image [services/Dockerfile, Services' path, their agreement on this card]: `ADD --checksum=sha256:<pinned>` opentelemetry-javaagent 2.34.0 from Maven Central into the runtime stage; ENTRYPOINT gains `-javaagent:/app/otel.jar`. `OTEL_JAVAAGENT_ENABLED` (agent's own switch) lets an environment turn it off.
2. Config by env [docker-compose.yml, Platform]: x-service gets OTEL_SERVICE_NAME per service, OTEL_EXPORTER_OTLP_ENDPOINT=http://jaeger:4317, OTEL_METRICS_EXPORTER=none, OTEL_LOGS_EXPORTER=none (Jaeger takes traces only), and LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash (Spring Boot 3.5's built-in JSON console logs; the agent's logback MDC instrumentation adds trace_id and span_id). No application.yml change.
3. Trace id at the gateway [local/nginx template, Platform]: architecture §6 says the correlation id is "generated at the gateway (or the portal) as a W3C traceparent". nginx passes an incoming `traceparent` unchanged, else sets `00-$request_id-<16 hex from a map over $request_id>-01`. The agent parents account-service's server span from it, and Trace.idFrom (account-service, unchanged) reads the same header, so the request and its event share one trace id.
4. The relay publishes under the event's trace [services/messaging OutboxRelay, Services' path; FLAGGED]: before `kafka.send`, read the payload's CloudEvents `traceparent`, extract it with W3CTraceContextPropagator and make it current, so the agent's producer span is a child of the customer's trace and its injected Kafka header carries it on. The consumers need no change: the agent's Kafka/Spring Kafka consumer instrumentation parents from that header. Any failure to read or extract publishes exactly as today, without a parent (never blocks or fails a send). Dependency: io.opentelemetry:opentelemetry-api (no-op without the agent, so tests and a disabled agent behave as today). One change covers all three producers (account-service, mock-cis, payment-processor all build OutboxRelay).
5. Azure (AC3) [Deploy's Bicep, by agreement; this card documents and tells Deploy]: Container Apps' managed OpenTelemetry agent with an Application Insights destination injects OTEL_EXPORTER_OTLP_ENDPOINT into each app; the image is unchanged and OTEL_LOGS_EXPORTER=otlp there carries logs too. (UNCHECKED: the managed agent's GA status and that it injects the endpoint; the Operator seat and Deploy to confirm.) The repo's change is a short "Observability" section in architecture.md naming the env switches for local and Azure.

**Options considered.**
- Exporter in Azure: (a) Container Apps managed OTel agent -> App Insights, the same OTel agent and image [chosen: config only, one agent]; (b) ship Microsoft's Application Insights Java agent too and pick by env [two agents in the image, two behaviours to test]; (c) the OTel agent plus an Azure Monitor exporter extension [no supported extension jar for the plain agent, as far as I know].
- Joining the trace across Kafka: (a) relay makes the stored traceparent current [chosen: one place, producer span kept]; (b) relay adds a raw `traceparent` header [the agent's producer instrumentation overwrites it]; (c) each consumer extracts the CloudEvent attribute by hand [three consumers in two lanes, plus NIS-18's later].
- Trace id at entry: (a) gateway generates [chosen: Platform's path, matches architecture §6]; (b) change Trace.java to use the agent's current span [Services' code, and the portal path through the gateway covers it anyway].

**Reversibility.** Easy for all of it: env, a header, a jar. The one cross-process format is the Kafka `traceparent` header the agent adds, which is additive; the contract stays the CloudEvents attribute (events.md:30), and the header is derived from it.

**What already knows this.** Sources of the trace id: the incoming `traceparent` header (Trace.idFrom, account-service), the CloudEvents `traceparent` attribute (envelope.schema.json, required; events.md:30 "the tracing contract; Kafka headers are not"), mock-cis ResultEvents (continues the request's trace id), the agent's own context. Holders: outbox rows' payload (the event with its traceparent). Inherited rules: architecture §6 (gateway or portal generates; logs carry trace id and event id); never log names, addresses, emails or request bodies; same image locally and in Azure; ADR-006 (local proves the code first). This card adds no second holder: the header is derived from the attribute at send time.

**Forest signals and grade.** One reader added of an existing fact (the attribute) in one shared place (the relay). Grade: clean.

**Debt.** Removes "until the OTel agent arrives (NIS-22)" wording from Trace.java's comment (Services' file: I'll ask them, not edit). Adds a pinned agent version to bump (Dependabot does not watch a Dockerfile ADD URL): noted in the knowledge base.

**NOT DOING.**
- Notification worker spans: it has no Kafka consumer until NIS-18; the agent in its image covers it then. If we do nothing: AC1's "all services" is account-service, mock-cis and the gateway's id until NIS-18 lands.
- Portal (browser) spans and nginx spans: the trace starts at account-service with the gateway's id. If we do nothing: no browser timing in the trace.
- payment-processor trace: it gets the agent and the relay change, but a payment file is not a customer request; no trace is asserted for it.
- Metrics export. If we do nothing: no metrics in Jaeger (it does not take them anyway).
- The Azure Bicep itself (Deploy's).

**The way out.** If the agent breaks a service or memory: OTEL_JAVAAGENT_ENABLED=false in env. If a traceparent is malformed: the relay publishes untraced (tested).

**For the implementer.** Never-exempt: logs carry ids only. Check the JSON logs for names, addresses, emails (AC2) on a move request and a payment run, and check the agent's default span attributes don't capture message bodies or db statement values with customer data (db.statement is sanitized by default; verify). The outbox: a send must never fail or stall because of tracing. Same image: endpoint and switches from env only. Memory: 6 GB shared; the agent adds non-heap memory and startup time per JVM; measure every service against its mem_limit. Stay in lane: Dockerfile and messaging only with Services' agreement on the card.

**Size band.** S/M boundary on code: about 15 Dockerfile and nginx, 15 compose, 25 relay and pom, plus about 60 test lines. Band M (101-300) to be safe. **Re-plan trigger:** about 300 code lines; an OOM kill that needs limits raised beyond the 6 GB budget; the agent's producer header NOT carrying the made-current context (approach 4 fails); review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 11:45 ET, SEAM (Deploy, nisource-interview-a4), copied: "1. Agreed: a follow-up, not PR #31. I'm putting it on NIS-30 (Azure end to end) ... env openTelemetryConfiguration to Application Insights (traces and logs), plus OTEL_SERVICE_NAME per app, OTEL_LOGS_EXPORTER=otlp and OTEL_METRICS_EXPORTER=none. APPLICATIONINSIGHTS_CONNECTION_STRING comes off the apps at that point (ADR-009 names it as an exemption, so ADR-009 and test-arm.sh change with it). 2. Partly checked. Our environment is workload-profiles (Consumption), which is where the managed agent lives. `az containerapp env telemetry app-insights set` exists ... but it is a PREVIEW command group, so the Bicep will need a preview API version. Not yet proven live: I'll prove it on NIS-30 by reading a trace in App Insights."
Counsel: Investigator running. Waiting on Services' agreement for services/Dockerfile and services/messaging.

2026-12-06 11:48 ET, SEAM (Services, nisource-interview-60), copied: "agreed to NIS-22 (observability) editing (1) services/Dockerfile (OTel agent 2.34.0, pinned sha256, -javaagent, all settings from env, OTEL_JAVAAGENT_ENABLED=false to turn it off) and (2) services/messaging OutboxRelay (the payload's CloudEvents traceparent made the current context before kafka.send; any failure sends exactly as today; opentelemetry-api only). Two notes for the plan: (a) Make the context current with try-with-resources (Scope) around the send only, never across rows. The relay batches 100 rows in one transaction, and a leaked scope would parent row 2 under row 1's trace. (b) The relay's payload is a customer's event. Read only the traceparent field, and never log the payload or a parse message on failure (class 4; NIS-17's DeadLetters work is the precedent)." Both notes taken into the build; (a) gets a test (row 2 not parented by row 1).

## Senior Counsel — plan (2026-12-06)
**Seats:** Investigator; core four; Operator (Azure export via Container Apps, the Log Analytics cap, traced timers); Compliance and security (customer data in logs, spans, the outbox payload). Reports: docs/evidence/NIS-22/counsel/ (ride in the PR). Worktree clean before and after (only the reports added).
**Facts that changed the plan:** (1) the agent's default OTLP protocol is http/protobuf since 2.0; 4317 is Jaeger's gRPC port, so as planned Jaeger stays empty. (2) Azure has no nginx (APIM) and the portal sends no traceparent, so there the agent's server span and Trace.idFrom start DIFFERENT trace ids: the plan's nginx rule works locally only. (3) architecture.md:100 names the Application Insights Java agent for Azure; the plan departs from it unannounced. (4) Spring scheduling instrumentation traces every timer run: three relay loops at 500 ms plus AutoConfirm at 1 s (about 5 traces/s, estimate). (5) the card description still said unflagged/no counsel. (6) payment-watcher (256m) is a fifth JVM.
**Agreement (all who spoke to it):** `OTEL_EXPORTER_OTLP_PROTOCOL=grpc`; `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED=false`, then measure idle spans/min (re-plan if parentless JDBC roots remain); the relay change as planned with Services' notes, guard = catch around the extract only, never the send, Scope per row; measure all five JVMs under a move and a payment run; only the relay is flagged (Dockerfile, compose, docs verified by driving).
**Re-frame (UA, Architect, Pragmatist):** make the agent's current span the one source of trace and span ids: Trace.idFrom and Trace.parent read Span.current() when valid, today's logic as fallback; DROP the nginx rule. Works with nginx, APIM or no header; parent span ids become real. About 10 lines in Services' Trace.java (needs their agreement).
**Security and Risk (class 4, not a split yet, a test):** the agent records exception.message/stacktrace on spans (Kafka process spans, JDBC), which our log tests never see. AC2 extends to spans: drive markers (move body and notifyEmail marker, a 400, a 422, a poison event, a payment run), grep Jaeger /api/traces for marker, email, Bearer, password; zero hits on the card. If a marker appears: John chooses (fix here, or card at high blocking NIS-30's export). Also `OTEL_PROPAGATORS=tracecontext` (no baggage); keep capture defaults (no header, JDBC parameter or MDC capture) and write them down.
**Splits:** none on values. No safety split.
**Slope:** clean once the nginx rule goes (a source of ids removed, not added).
**Recommendation, ranked:** 1 the re-frame (Trace.java from Span.current, no nginx); 2 grpc + scheduling off + propagators, measured; 3 AC2 over spans, driven; 4 relay test (good, bad x3, good: all sent once in order; row 2 not parented by row 1; catch deleted fails it); 5 docs: edit architecture §4 row and §6 in place (§6 is the one list of OTEL_* settings), ADR-010 records the departure from the AI Java agent, the preview API risk, and the way out (AI Java agent via the existing APPLICATIONINSIGHTS_CONNECTION_STRING).
**Dropped:** Pragmatist's 8 PM time box (kept as judgement, not a rule); mock-cis ResultEvents keeping the request's span id (Services' optional; the re-frame covers account-service); account-api.md:43 response traceparent (routed to Services as contract drift, not built here); Operator's NIS-30 alert and KQL evidence (Deploy's card, passed on).
**Mechanism:** none new; the Investigator caught the protocol and APIM gaps, as designed.
changed: trace ids come from the agent, not nginx; AC2 covers spans; three env lines; ADR-010.
became: one source of ids in every environment; a driven span-leak check before Azure export.
counsel paid: yes (the Azure split and an empty Jaeger, both found before code).

2026-12-06 11:53 ET, SEAM (Services, nisource-interview-60), copied: "agreed to NIS-22 editing account-service's requests/Trace.java: idFrom and parent read Span.current() when its SpanContext is valid, fall back to today's logic otherwise, opentelemetry-api goes in account-service's pom, and you reword the NIS-22 comment while there. ... (a) The trace id must stay 32 lowercase hex. NIS-37 put ^[0-9a-f]{32}$ on account.service_request.correlation_id ... Assert it in your test. (b) An idempotent replay must keep returning the STORED correlationId, never the replay's new trace. ... (c) An invalid or no-op current span (no agent) must take today's path exactly. ... Run account-service's suite."
Re-frame pending John's word (counsel changed the plan). Building the relay part meanwhile (unchanged by the re-frame).

2026-12-06 11:54 ET, BUILD (relay, flagged). services/messaging/src/test/.../OutboxRelayTraceTest: 3 tests (each row under its own trace; good, malformed, missing, non-string, non-JSON, good -> A, none x4, B, all published, nothing current after; payload marker and email never logged). Green: tools/dev/mvn -f services/pom.xml -pl messaging -am test -Dtest=OutboxRelayTraceTest -> Tests run: 3, Failures: 0.
Guards proven by deletion: G1 catch rethrows -> 2 failures (aBadTraceparent..., neverLogsThePayload); G2 Scope never closed -> 3 failures. Restored -> 3/3 green. Commit 9 on branch NIS-22-observability.

2026-12-06 12:19 ET, JOHN: "yes" to "Go ahead with the re-plan (trace ids from the agent, the three settings, the span check, ADR-010)?". The plan is the counsel synthesis's recommendation 1-5; the nginx rule is dropped.

2026-12-06 12:27 ET, RE-PLAN (the trigger "parentless JDBC roots remain"). Measured on the platform stack with OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED=false, Jaeger v3 API over ~3 min: account-service 709 root "SELECT utility.outbox" + 264 root "utility" spans (about 5 roots/s); mock-cis 673 "SELECT utility.outbox" + 168 "SELECT utility.ops_setting" (AutoConfirm) + 132 "utility"; payment-watcher 977 root "UPDATE utility.outbox" in 0.3 min (one per posted row). The relays' own JDBC work, outside any span, becomes a trace each.
Options: (a) OTEL_INSTRUMENTATION_JDBC_ENABLED=false: the move trace loses its DB spans; the Operator advised against. (b) a ratio sampler: also drops real requests' root traces. (c) an agent extension with a custom sampler: a jar to build and ship. (d) CHOSEN: OutboxRelay.drain runs under a valid but UNSAMPLED parent context (TraceFlags default); the agent's default parent-based sampler then drops every JDBC span of the poll, while each row's send still runs under its event's sampled traceparent, as before. One place covers all three relays; same behaviour in Azure (same default sampler); no-op without the agent. Tested (JDBC work outside a send sees an unsampled parent; the send sees the event's), and the guard proven by deletion. Remaining after (d): mock-cis AutoConfirm (about 1 root/s with 1-2 spans), Services' code: routed to them (the same pattern fits). Services asked to agree the extension of the relay change.

2026-12-06 12:28 ET, SEAM (Services, nisource-interview-bb), copied: "agreed for NIS-22, the OutboxRelay polling under an unsampled parent, on one condition. The condition: a row with NO stored traceparent ... must not send under the poll's unsampled context. ... For such a row, open the row's Scope on Context.root(), so the send starts a fresh sampled trace. Add a test case for it beside your guard test. ... mock-cis AutoConfirm: recorded gap is fine; Services will take it or leave it later."
BUILD: drain() wholly under the UNSAMPLED scope (batches and the pending count). OutboxRelayTraceTest asserts the relay's own SQL (update, count) runs under an unsampled parent, and sends under the event's trace or a fresh root ("none"), never the unsampled one. 3/3 green.
Guards proven by deletion: G3 quiet scope -> Context.root(): 3 failures; G4 (Services' condition) a row without a traceparent returns Context.current(): 1 failure (aBadTraceparentSendsUntracedAndNeverInheritsThePreviousRow). Restored: 3/3.

DRIVE (platform lane stack from wt/NIS-22, fresh: lane-stack down --wipe, up -> exit 0; images rebuilt with the agent). Scripts in the session scratchpad (drive22/move.py, confirm.py: jordan and ops via the portal's PKCE login, calls through the gateway :17400).
- Agent: "opentelemetry-javaagent - version: 2.34.0" in each service's log.
- AC1: jordan POST move (start.address.line1 = marker "Zelda Quill 12 Marker Lane") -> 202 SR-10482, correlationId e6f1457e98ef644c7e97495e60eab6b3; ops confirm -> 200. Jaeger /api/traces/<that id>: ONE trace, 35 spans, services account-service and mock-cis, with every hop: account-service POST /api/service-requests (and its mock-cis HTTP calls and SQL), service-requests publish, mock-cis service-requests process, mock-cis service-request-results publish, account-service service-request-results process. One span's parent is absent: the result publish (mock-cis ResultEvents derives the span id from the event id; Services' optional, as counsel noted). The correlationId equals the trace id (the agent's span), so Trace.java's change holds live.
- AC2 logs: Spring JSON (logstash) with trace_id/span_id on every app line; 97 lines carry trace_id. grep of all four services' logs: 0 hits for the marker, j.rivera@example.com, "Rivera", "Lakeview", "Bearer ".
- AC2 spans (Security/Risk): with a 400 (malformed body with the marker), a 422, the move, the confirm, a poison event on service-requests carrying the marker and marker@example.test (first stack), and a payment run (drop-file.sh PAY-20261204.csv -> ARCHIVED), every trace of every service from Jaeger's v3 API (about 20k spans over the two stacks): 0 hits for the markers, the emails, names, "Bearer ", "Failing row", "Detail:", "local-only-", the Postgres password. Exception events present: "ERROR: duplicate key value violates unique constraint \"payment_pkey\"", "... violates foreign key constraint \"payment_account_id_fkey\"" (mock-cis, no Detail line), "?: unreadable JSON" (the poison event, canned). Account ids appear (allowed: ids).
- Noise, after the re-plan (relay polls unsampled), idle 1.4 min: account-service 12 roots (6 health, 3 moves...), notification-worker 8 (health), mock-cis 79 (64 SELECT ops_setting = AutoConfirm, Services' gap). Before: about 5 roots/s per relay. A payment run is a burst: payment-watcher 1842 root "INSERT utility.outbox" (the watcher's loop runs outside a span, Data's code): routed to Data as a gap.
- Memory under a move and a payment run (limits then 320m / watcher 256m): account-service 270 MiB, mock-cis 278, notification-worker 175, payment-watcher 251 of 256, jaeger 55. No OOM kill, no restart. Raised: service 384m, watcher 320m (the Operator's 30 MiB rule).
- Stack down after.

2026-12-06 12:39 ET, PR #40 open at 652d722 (main merged in, journal kept in time order). Suites: messaging 3, account-service 102, mock-cis 78, payment-processor 68, 0 failures (tools/dev/mvn -f services/pom.xml -pl messaging,account-service,mock-cis,payment-processor -am test). Size S band by code: 94 code / 37 comment / 137 test. Reviewer round 1 running. Data carded the payment-run gap as NIS-63.

## Review dispositions — round 1 (merge-base..652d722) — clean
- F1 root traces still pile up (health probes, AutoConfirm, the watcher's loop and payment runs); Jaeger's in-memory store is uncapped under 256m: GAP — if we do nothing: a lane stack left up for a day may lose or bury its Jaeger traces; re-drive a move before showing one. AutoConfirm routed to Services, the payment run carded by Data (NIS-63).
- F2 once PR #31 deploys, the Azure apps run the agent on its defaults until NIS-30 sets OTEL_*: ROUTED Deploy (message: OTEL_JAVAAGENT_ENABLED=false per app until NIS-30, or the §6 list; and prove the protocol injection).
- F3 AC3 unverified; §6 states the managed agent's gRPC injection as fact: GAP — AC3 is checked as "configuration only by design (the image reads endpoint and protocol from env only); proven live on NIS-30"; if we do nothing: a Monday debug if only the endpoint is injected (Deploy told).
- F4 logs during a drain carry the fixed trace id 000…001: GAP — if we do nothing: relay warnings during a broker outage share one meaningless trace id.
- F5 Trace.parent hard-codes the sampled flag: DROPPED — the reviewer's reason: no realistic path in the demo (no -00 client, default sampler).
- F6 javadoc and test name say "untraced": DROPPED — the reviewer's reason: the same javadoc says "starts a fresh trace".
- F7 payment events' synthetic parent span ids: DROPPED — the reviewer's reason: NOT DOING asserts no payment trace; same pattern as the routed ResultEvents gap.
- CodeQL: no open alerts on refs/pull/40/merge at review; java-kotlin and the services job pending then; re-read at the merge gate.
- examined: reviewer.md, code-review.md, card-review.md, nis-implement §3, the card (plan, counsel, notes), the full code diff (docker-compose.yml, services/Dockerfile, both poms, Trace.java, TraceTest.java, OutboxRelay.java in full, OutboxRelayTraceTest.java), the ServiceRequests caller and account-service MessagingConfig, the docs diff (ADR-010, architecture §4/§6, knowledge base, journal), the contracts' traceparent lines, PR #31's env; commands: git diff --stat and full diff, gh pr view 40, gh pr checks 40, the CodeQL alerts API, the four-module mvn test (3/102/78/68 green), the Maven Central sha256 fetch, gh pr diff 31 | grep OTEL_, greps for callers, MDC, query parameters and secret-shaped strings, git status (clean).

CLOSING (Platform, 4b). Shipped in PR #40 (squash 0bd27f7): the OTel Java agent 2.34.0 in every service image (pinned sha256; settings from env); compose exports OTLP gRPC to Jaeger with tracecontext only, no metrics/log export, no scheduling spans, and Spring Boot logstash JSON logs (trace_id/span_id); the outbox relay sends each event under its own traceparent (Scope per row) and drains under an unsampled parent, a row without one starts a fresh trace; Trace.java takes the correlation id from the agent's span; memory 384m (watcher 320m); ADR-010; architecture §4 and §6 (the one settings list).
ACs: #1 driven for account-service and mock-cis (35-span move trace, every hop); the notification worker joins when NIS-18 gives it a consumer (NOT DOING). #2 driven: logs and spans, 0 customer-data hits. #3 by design (the image reads endpoint and protocol from env only); proven live on NIS-30 (Deploy), not here.
Size: planned M -> actual 94 code / 37 comment / 137 test / prose (ADR, architecture, knowledge base, journal, counsel reports).
Review: 1 round, clean (0 FIX NOW); 3 GAPs, 1 routed to Deploy (agent defaults before NIS-30), 3 dropped. Counsel convened; John approved the re-plan.
Checks: CI success, CodeQL success, 0 open alerts on refs/pull/40/merge at 652d722.
Routed gaps: mock-cis AutoConfirm roots (Services), payment-run roots (Data, NIS-63), the result event's derived span id (Services), account-api.md:43 response traceparent drift (Services).
<!-- SECTION:NOTES:END -->
