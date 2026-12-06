# NIS-22 counsel: Architect (2026-12-06)

Material: the plan at 70ee81c, the Services and Deploy notes at origin/main, the Investigator's report (its corrections are taken as fact).

## My read

The relay seam is right. It reads the CloudEvents `traceparent`, the field events.md:30 names as the tracing contract, in one shared place, and the Kafka header is built from it at send time, so nothing is stored twice. Services and Deploy have agreed to the parts that fall in their lanes. **The frame does not hold at trace entry, though.** After this plan, three things make trace ids:
1. the agent's server span;
2. `Trace.idFrom`, which makes a random id when no header comes in (Trace.java:20-30);
3. a rule in the nginx gateway.

Two places also make span ids that no process ever emits: `Trace.parent` (Trace.java:33-36) and mock-cis `ResultEvents.traceparent` (ResultEvents.java:47-51). Locally, the nginx rule hides the problem. **In Azure there is no nginx. The gateway is APIM (NIS-27), and the portal sends no `traceparent`.** So the agent starts trace A, `Trace.idFrom` makes trace B, and the event carries B. The HTTP span and the Kafka spans end up in two different traces. That fails NIS-30 AC2 ("one trace in Application Insights across the services"). It is the local shortcut ADR-006 warns about: proven on compose, broken on Azure.

What I tried: (a) keep the nginx rule and add the same rule as an APIM policy. That puts the same rule in two homes, and it still leaves the made-up parent span id. (b) Let the made-up span ids stand. Jaeger groups spans by trace id, but it shows the producer span as an orphan root with an "invalid parent" warning, which is a broken tree on the demo screen. (c) Treat the agent's current span as the one source: the better shape, below.

**Better shape.** `Trace.idFrom` and `Trace.parent` take the trace id and span id from `Span.current()` when it is valid. When it is not (agent off, unit tests), they fall back to today's code. The event then carries the real server span, and the agent has already continued any incoming `traceparent`, whether it came from nginx, APIM or nowhere. So approach 3 (the nginx rule) can be deleted, and the same image behaves the same in both places. Re-sends stay stable because the traceparent is stored in the outbox payload once, not derived again. The cost is about 10 lines in Services' Trace.java, plus `opentelemetry-api` in account-service, which approach 4 already adds to messaging. It needs Services' agreement on the card, like the relay did. The plan already says the Trace.java comment changes; this changes the code instead.

## Other seam and doc points

- **Protocol: one value in both places.** Set `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` in compose (Investigator row 5: the agent's default is http/protobuf, and 4317 is gRPC). The Azure managed agent injects grpc (row 20), so local then matches Azure.
- **Architecture departure.** architecture.md:100 says Azure tracing is the "Application Insights (Java agent; JS SDK in the portal)". The plan picks the OTel agent plus the Container Apps managed agent, which only has a preview API (Deploy's note, row 21). Under our rules, a technology departure with a preview dependency gets an ADR. That is **ADR-010**: ADR-009 is taken on PR #31. The ADR should:
  - record the choice;
  - record the preview risk;
  - name the way out: the Microsoft App Insights Java agent reading `APPLICATIONINSIGHTS_CONNECTION_STRING`, which every app already has (apps.bicep:51).

  Edit the §4 Tracing row and §6 ("generated at the first service span, continuing any incoming traceparent") in place. Do not add a separate "Observability" section, which would be a second home for §6.
- **The env list has one home.** The OTEL_* switches will live in compose and in Deploy's Bicep. Have the architecture §6 list be the one place that names them, with both files pointing to it. Add `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED=false` to that list. Every @Scheduled run otherwise becomes a trace (rows on timers: three relays at 500 ms, AutoConfirm at 1 s), and in Azure those traces count against the 1 GB/day Log Analytics cap.
- **Ratified contract not met (existing, not caused by this card).** account-api.md:43 says "Every response carries `traceparent`", but nothing sets that header, and the agent does not add it by default (my understanding, unchecked). Do not build it here. Record it as a gap for Services, or as a contract-change card. If we do nothing: the contract keeps overstating, and the Status screen uses `correlationId` from the body anyway.
- **Lanes:** compose and local/ are Platform's; the Dockerfile and messaging are agreed on the card; mock-cis and Trace.java need Services' word.

## Smallest version that is right

The plan, minus approach 3, plus the Trace.java change, the grpc protocol, the scheduling switch, and ADR-010 with the two doc rows edited in place. Code stays in band M, about the same lines: nginx out, Trace.java in. The ADR is about 40 lines of docs.

**Slope:** clean once the change is made. It removes a generator (the nginx rule) rather than adding one. As planned, the slope is a patch at the edge that local hides and Azure breaks.

## Recommendation (ranked)

1. Use the current span as the one source of trace and span ids in Trace.java, with the old code as fallback, and drop the nginx rule. This decides whether NIS-30 can show one trace.
2. ADR-010 for the OTel and managed-agent choice, with the preview risk and the App Insights agent as the way out. Edit architecture §4 and §6 in place, and make §6 the one home of the OTEL_* list, including grpc and scheduling off.
3. Optional, Services' lane: mock-cis `ResultEvents.traceparent` should keep the span id from `requestTrace` when it is valid, not make one from the event id, so the result branch hangs off a real span. If we do nothing: one orphan root in the trace, with a Jaeger warning, but still the same trace id.

**Steelman of the plan:** the nginx rule matches what architecture §6 says today, and it stays out of Services' code. That is fair locally, but §6 was written before the agent existed, and APIM has no such rule.

**What would change my mind:** proof that APIM, as Deploy configures it, injects a W3C `traceparent` on every request to the backend (an APIM App Insights logger with W3C correlation). Then the entry problem is solved at the gateway in both places, and only rank 3's orphan spans remain.
