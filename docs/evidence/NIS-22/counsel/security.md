# NIS-22 counsel: Compliance and security (2026-12-06, plan mode)

Material: the plan at 70ee81c, the card's later notes (Deploy's and Services' agreements), the Investigator's report.

## My read

The plan keeps app logs to ids and Services' note (b) already covers the relay's failure path (read only `traceparent`; never log the payload or a parse message). The gap is that **the agent is a new writer of customer-adjacent data that no current test reads.** RequestLogSafetyTest and RelayAndLogsTest check what *our code* logs. The agent writes spans: attributes and **exception events (`exception.message`, `exception.stacktrace`)**. The outbox payload is not name-free. `service-request.*.v1` carry `notifyEmail` (events.md:60-65), and a move request body carries a typed address. Two exception paths are likely to echo customer text into a span, both **guesses from upstream behaviour, not run here**: a Jackson parse error names the bad token, and a PSQLException's `Detail: Key (...)=(...)` echoes column values. Whether the agent records a handled exception (ProblemAdvice turns it into a 4xx) on the server span is the thing to check, not assume. In Azure the same spans go to App Insights, where they are retained and queryable.

Checked and fine:
- **Exposure.** Jaeger's 16686/4317/4318 bind to 127.0.0.1 (docker-compose.yml:197-200). In Azure the managed agent only sends outward, so nothing new is reachable from the internet.
- **Kafka span key.** It is the account id (topics.json), an id. Message values are not captured by default.
- **Outbound URLs.** They carry ids only (CisClient.java:68,80; the address check is a POST body).
- **Secrets.** The agent jar comes in by `ADD --checksum`. No secret sits in JAVA_OPTS today (compose:25,322), which matters because the agent's process resource records the command line (upstream default as I recall; verify in Jaeger's Process tab). Deploy taking `APPLICATIONINSIGHTS_CONNECTION_STRING` off the apps removes an ADR-009 exemption, a net gain.
- **Client-chosen trace ids.** The nginx pass-through lets a client choose its trace id. Trace.idFrom already accepts this today. A trace id is never used for authorization, so the worst case is a confusing trace, not another account's data (class 2 untouched).
- **CI.** The plan changes no workflow.

## Smallest version that is right (ranked, about 30 to 40 lines added)

1. **AC2 also covers spans, not only logs.** On the platform stack, drive the existing marker cases: a move with a marker address and a marker `notifyEmail`, a malformed body (400), a 422, and one payment run. Then fetch each trace from Jaeger's API (`/api/traces/<id>`) and grep it for the marker, the email, `Bearer` and `sig=`. Put the zero-hit output on the card as AC2's evidence. If a hit shows up, the fix goes where the text starts (the exception message), not into a span filter. It costs one curl-and-grep script or a manual run, about 20 lines. If we do nothing: a customer's typed address or email can sit in Jaeger, and later in App Insights, with no test that would notice (class 4).
2. **Keep the agent's capture defaults, and say so in the Observability doc.** Never set `OTEL_INSTRUMENTATION_HTTP_{SERVER,CLIENT}_CAPTURE_REQUEST_HEADERS` (it would capture `Authorization`), JDBC query-parameter capture, or logback `capture-mdc-attributes`/`capture-arguments`. Set `OTEL_PROPAGATORS=tracecontext` in place of the default `tracecontext,baggage`. That removes a channel the plan does not need, through which client-supplied `baggage` would otherwise ride into every Kafka header downstream. It costs one env line in compose and one in Deploy's NIS-30 list.
3. **The relay test proves Services' note (b) with a marker.** Feed a row whose payload is unparsable and holds the marker, and a row whose `traceparent` is malformed. Both are sent, and the captured log has no marker. Extend RequestLogSafetyTest's existing "failed relay send" case rather than adding a new suite.

## Slope

Clean. It adds one reader of an existing attribute and no second copy of customer data. Change 2 replaces a default propagator; it adds no mechanism.

## Recommendation

Go, with changes 1 to 3 written into the plan's acceptance criteria and tests. Before Deploy's NIS-30 Bicep lands: the managed agent's App Insights destination should take the connection string from the resource reference, never a literal parameter.

## What would change my mind

A run of change 1 that shows the agent puts no exception text on spans for handled 4xx and caught SQL errors would make it a one-time check rather than an ongoing AC. If Services ever needs `baggage`, I would drop the propagator line.
