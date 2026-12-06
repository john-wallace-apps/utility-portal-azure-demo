# NIS-22 counsel: User advocate (2026-12-06 11:52 ET)

Material: the NIS-22 plan at 70ee81c, the Services and Deploy notes on origin/main, the Investigator's report. John's words: "you take it" (2026-12-06).

## My read

**Is it the next thing? Yes.** The handoff's Sunday-night milestone is end to end locally "with traces" (prd.md:103). NIS-30 (Azure end to end) AC2 is "one trace visible in Application Insights across the services", and it depends on this card. Platform's other ready cards are NIS-24 (tunnel fallback) and NIS-46 (process rule), and neither is on the demo path today. Tracing is one of the PRD's named features (prd.md:55-56: "one correlation id from the portal through the events"). It is also the strongest "I can run this in Azure" moment an interviewer will see on screen, because it shows one request crossing every box on the architecture slide.

**What the audience sees.** John opens Jaeger (locally) or App Insights (Monday), finds the move he just submitted, and shows one waterfall: account-service, Kafka, mock-cis, the clerk's confirm, and the result coming back. Three things in the plan put that moment at risk.

1. **On Azure the move splits into two traces.** The fix sits in the gateway, and nginx is local only (Investigator, "what the material leaves out"). In Azure the portal goes through APIM, which sends no `traceparent` (infra/ has no correlation setting, and the portal sends none). So the agent's server span starts one trace id, Trace.idFrom makes a different random one, and the events (and the relay's producer spans) carry Trace's. The HTTP half and the Kafka half land in different traces. That fails NIS-30 AC2 on Monday, against the 6 PM decision, which is the worst time to find it. The same fake parents show up locally too: event span ids are made from event ids (Trace.java:33-36, ResultEvents.java:47-51), so spans point at parents that never arrive. Jaeger can show those as missing-parent warnings in the trace view, which looks broken on screen. (Guess: I have not run it.)
2. **Nobody can find the trace.** By upstream default, every @Scheduled loop (three relays at 500 ms, AutoConfirm at 1 s), every health probe and the Status page's 3 s poll each become a trace (Investigator). Within a minute, Jaeger's search lists hundreds of "drain" traces. Live, John needs a known search (service account-service, operation the POST of the service request) that finds the move in seconds.
3. **Jaeger is empty.** The endpoint points the agent's default http/protobuf at Jaeger's gRPC port 4317 (Investigator row 5, treated as fact). If so, the demo shows an empty Jaeger. That is a one-line fix (protocol=grpc, or port 4318); I name it only for its demo cost.

Smaller points:
- **The notification hop.** "Through the events to the confirmation email" is the best ending for the trace, but it waits on NIS-18 (Notification Worker), which has not started. NOT DOING is right. But AC1 still says "across all services", so either reword it or carry the hop forward. As written, the card would be Done with its AC unmet.
- **Memory.** An OOM kill mid-walkthrough is a dead end for the customer flow. The JVMs run at 320m (payment-watcher at 256m), and the agent adds non-heap memory. Measure under a move request and a payment run, not at idle.
- **The card's description** still says "Risk flag: unflagged. Counsel: no", which contradicts the plan. Fix the text so the next reader isn't misled.
- **Names and data.** Keep OTEL_SERVICE_NAME to the module names (account-service and so on), and never put a real utility's name in a service name or resource attribute. The class-4 checks in the plan cover the logs.

## The smallest version that is right (ranked, at most three)

1. **Take the trace id from the agent, and drop the nginx map** (deletes a mechanism). Trace.idFrom (and Trace.parent's span id) use `Span.current()` when its context is valid, and fall back to today's logic otherwise. With the agent on, the server span already carries the incoming header's trace id (local, through nginx) or its own (Azure, through APIM). So one change covers both places, and the parent span ids are real. This was the plan's option (b), rejected as "Services' code". But Services already agreed to edits in services/; it needs one more line of their agreement, about 10 code lines plus a test. With the nginx map gone, approach 3's roughly 10 lines go too. If we do nothing: the local demo works and NIS-30 AC2 fails on Monday.
2. **Make the move trace findable, and record how.** The card's evidence names the exact Jaeger search that finds the move trace, and NIS-31 (demo script) gets that line. Cut the timer noise only if it is cheap and measured: turning off scheduling instrumentation could turn each JDBC call into its own root trace, which is worse. If we do nothing: John hunts through hundreds of traces with the audience watching.
3. **Reword AC1** to the hops this card can show (account-service, Kafka, mock-cis, back to account-service). Add one AC to NIS-18: "its consume and send spans join the move's trace". If we do nothing: the email hop is quietly lost, or the card is closed against an AC it does not meet.

Size: about the plan's band, M. Change 1 adds about 10 lines in Trace.java and takes about 10 out of nginx.

## Slope

Clean. It adds one reader of an existing fact (the CloudEvents attribute) in one place (the relay). Change 1 removes a second source of trace ids instead of adding one.

## Recommendation

Proceed with the plan, plus changes 1 to 3, and get Services' word on Trace.java on the card before the build.

## What would change my mind

- If NIS-27 (API Management) sets APIM's W3C correlation, so that APIM sends a `traceparent` to account-service in Azure, approach 3 has an Azure equivalent. Change 1 then becomes a tidy-up rather than a Monday save.
- If the build shows in Jaeger that one move already appears as one trace with no missing-parent warnings, then change 1 is only for Azure.
