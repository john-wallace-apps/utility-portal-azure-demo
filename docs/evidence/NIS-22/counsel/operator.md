# NIS-22 counsel: Operator (2026-12-06 11:50 ET)

Material: the plan at 70ee81c, the Services and Deploy notes on origin/main, and the Investigator's report (its corrections are taken as fact: row 5 protocol, row 20 managed agent, row 22 Bicep). I also read Deploy's Bicep (wt/NIS-25, b1eac4a) and the compose file.

## My read

The image and env design is sound for operations. Rollback is one env var (`OTEL_JAVAAGENT_ENABLED=false`, which in Azure means a new revision; the outbox holds what is in flight, so all a restart loses is up to about 5 s of spans in the agent's buffer). The managed agent costs nothing itself (Investigator row 20). The risk is volume, not price. **Timer spans will fill the Log Analytics cap and blind the demo without anyone noticing.**

- **Arithmetic (my estimate, not measured).** In Azure with replicas up: the account-service relay at 2/s, the mock-cis relay at 2/s and AutoConfirm at 1/s give 5 scheduled runs per second (application.yml poll-ms 500/500/1000). At about 2 to 3 spans each (the scheduled span plus the outbox SELECT and any UPDATE), that is 10 to 15 spans/s, or 0.9 to 1.3 M spans a day. At about 1 KB per App Insights row (a guess), that is **0.6 to 2 GB a day against `dailyQuotaGb: 1`** (resources.bicep:51), on the same workspace that takes the Container Apps console logs (apps.bicep:103-116).
- **What it costs.** The cap bounds the money (about one GB a day at the PerGB2018 rate, after the free 5 GB a month). The real cost: once the cap trips, ingestion stops until the UTC reset. App Insights then shows no demo trace, and the console logs we use as deploy evidence are gone too. Nobody is told; the Bicep has no alert on the cap. An empty App Insights reads as "tracing is broken", or worse, as nothing happening.
- **When it bites.** `APP_MIN_REPLICAS` defaults to 0 (main.bicep:59), so the timers only run while replicas are up. But NIS-30's demo will want warm replicas, and then it runs all day.
- **Locally the same volume hits Jaeger**: its in-memory store sits under `mem_limit: 256m`, and timer traces arrive about 5 per second around the clock. My guess is an OOM kill after some hours on an idle stack. The 10 s image HEALTHCHECK on four services adds a server span each time (local only: Container Apps ignores Docker HEALTHCHECK).
- **Memory.** The agent adds non-heap memory per JVM (I guess 40 to 80 MiB). The tight one is **payment-watcher**: 168 MiB measured (knowledge-base, NIS-59) of 256m. The others idle at 59 to 72 of 320. In Azure the containers have 1Gi with MaxRAMPercentage=70, so about 700 MiB heap plus agent and metaspace: fine, but measure it. The 60 s start-period in the HEALTHCHECK should absorb the extra start time on 4 CPUs.
- **Same transport in both places.** Azure injects gRPC (row 20). Locally, set `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` with `:4317`, so the laptop proves the same transport Azure uses. (The agent's default http/protobuf would also fail against 4317, row 5.)
- **Logs twice in Azure.** With `OTEL_LOGS_EXPORTER=otlp`, each log line is ingested twice: once as console output and once as AppTraces. That is small at INFO level, but it counts against the same cap.

## Smallest version that is right (about +5 compose lines and one measurement)

1. `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED=false` in x-service, and Deploy's per-app env on NIS-30. Approach 4 is unaffected: the relay makes the event's own context current before the send, so the producer span never needed the timer span. **Then measure.** With the stack idle for 5 minutes, count spans in Jaeger by service. If JDBC spans still show up as roots from the polling loops (I am not sure whether the agent creates root CLIENT spans), report the rate and stop to re-plan. Do not turn JDBC off on a guess. Put the number on the card: idle spans per minute, times about 1 KB, against 1 GB a day. My bar: under about 100 MB a day idle.
2. `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` locally.
3. Run `docker stats` on all five JVMs after a move request and a payment run, against each mem_limit; post the numbers on the card. If payment-watcher comes within about 30 MiB of 256m, raise its limit (the 6 GB budget has room). Do not cut its heap.

For NIS-30 (Deploy's, tell them; not this card): the evidence is a KQL query of the trace's operation id across `AppRequests` and `AppDependencies` through APIM with a real token. A green revision does not count. Add an alert when the cap trips (`_LogOperation | where Detail has "OverQuota"`), or at least check usage before the demo.

## Slope verdict

Clean. One env line removes a volume source rather than adding a mechanism. The measurement replaces my guess; it is not a new rule.

## Recommendation

Go, with items 1 to 3 added to the plan's Done evidence. Without item 1, the demo's "traces in Application Insights" is the thing most likely to fail silently in Azure, and it would work on the laptop, at least until Jaeger runs out of memory.

## What would change my mind

If the measured idle rate with scheduling instrumentation left on is already under about 100 MB a day, item 1 is unneeded. The same goes if Deploy keeps `APP_MIN_REPLICAS=0` through the demo and the replicas are up only minutes a day.
