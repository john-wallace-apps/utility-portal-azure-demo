# NIS-22 counsel: Pragmatist (2026-12-06 11:52 ET)

Material: the NIS-22 plan at 70ee81c, the Services and Deploy seam notes on origin/main, and the Investigator's report (its corrections are taken as fact).

## Read

The core of the plan is the right size for a Sunday card: the agent in the image, environment settings in compose, and one relay change that joins the trace across Kafka. Deploy has taken the Azure wiring onto NIS-30 (Azure end to end), so the card builds no Bicep. That is correct; keep it that way. I see one piece the card does not need (the nginx traceparent rule), and two cheap omissions that will cost the demo if they are left out (the OTLP protocol, and timer noise).

## Smallest version that is right (about 60 code lines and 70 test lines; band M holds)

1. **Agent and settings, as planned, plus one line:** `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` (Investigator row 5). As written, the agent sends http/protobuf to Jaeger's gRPC port, so Jaeger stays empty. gRPC is also what Azure's managed agent injects, so local and Azure behave the same.
2. **Relay change, as planned,** including Services' two notes: the scope covers the send only, and the payload is never logged. Test it with the API alone and no SDK. A fake send captures `Span.current()`, and three cases check it: the trace id matches, row 2 is not parented under row 1, and a malformed traceparent still sends. This is the flagged part, and it gets the deletion proof.
3. **Replace approach 3 (nginx) with a fallback in Trace.idFrom, about 5 lines in Services' file:** when the request has no traceparent header, use the agent's current span (`Span.current().getSpanContext()`). The agent has already parented that span from any incoming header, so the event and the HTTP span share one trace id in both environments. The nginx rule works locally only, because Azure's gateway is APIM (NIS-27), so on its own it leaves NIS-30's AC2 (one trace in Application Insights) split. The `$request_id` hex map is also fiddlier than it looks. The cost of the swap is one more agreement from Services, who have already agreed to opentelemetry-api.
4. **Timer noise, configured in env only (guessing at volume, upstream defaults):** set `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED=false`. Then look at Jaeger once. If the 500 ms relay polls still show up as root JDBC traces, decide there whether to drop JDBC spans locally. Three relays at 2 Hz plus AutoConfirm come to about 7 traces a second. That fills Jaeger's 256m in-memory store, buries the move trace in the demo's search, and in Azure runs against the 1 GB/day Log Analytics cap.
5. **Docs:** change architecture §4's Tracing row (Investigator row 9: it still names the Application Insights Java agent), and add the short env section.

## Deferrals (each with "if we do nothing")

- **Real span ids in event traceparents** (Trace.parent and ResultEvents both make them from the event id). If we do nothing: the spans still group under the right trace id; Jaeger flags a missing parent span.
- **The `traceparent` response header** (account-api.md:43 says it is sent; nothing sends it). This is drift from before this card. If we do nothing: no client reads it today. Card it to Services, or note the drift for the Architect.
- **Notification worker, browser and nginx spans, payment-processor trace, metrics:** agreed, as the plan's NOT DOING list has them. If we do nothing: AC1 covers account-service and mock-cis until NIS-18 lands, and the worker's agent comes for free then. Say so when AC1 is checked off.
- **AC3 proof:** this card shows that the image takes its endpoint and protocol only from env. The live Application Insights proof is NIS-30's (Deploy said so). Write that on the AC, and do not chase it here.

## Where it grows (the size band is honest; these are the risks)

- **Memory and startup:** five JVMs at 320m with -Xmx192m, plus the agent's metaspace (a guess: 40-80 MiB each). An OOM kill or a failed healthcheck start period is the likely day-eater. Measure on the first `up`.
- **Jaeger volume** (item 4).
- **Review drift:** the relay change is flagged; the compose env, the Dockerfile and the docs are not. Ask the reviewer to apply flagged rigor to the relay only.
- The card's description still reads "unflagged, Counsel: no" (Investigator row 18). Correct it in one line so the reviewer does not pick the wrong rigor.

## Slope verdict

Clean. Approach 3 is the one patch that adds a second trace-id source in a place that does not survive Azure. Swapping it for the current span leaves one source, the agent, and removes a mechanism instead of adding one.

## Recommendation (ranked)

1. Add `OTEL_EXPORTER_OTLP_PROTOCOL=grpc`, plus the scheduling switch, measured once.
2. Drop the nginx rule; replace it with the Trace.idFrom fallback to the current span (needs Services' agreement).
3. Re-plan triggers to add: Jaeger OOM, or the move trace not findable after the env switches; **time box: not end to end locally by about 8 PM tonight**. Past that, ship the agent, the JSON logs and the relay join, record a split trace as a gap, and do not let this card slip NIS-30's Monday.

## What would change my mind

- If APIM provably forwards or creates a W3C traceparent into Container Apps, the Trace.idFrom change matters less. The nginx rule would still be local-only work, though.
- If the first run shows the scheduled traces are negligible in Jaeger, drop item 4.
