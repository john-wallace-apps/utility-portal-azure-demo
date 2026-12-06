# NIS-22 counsel: Risk steward (2026-12-06)

Material: plan at 70ee81c, Services' and Deploy's notes at origin/main, Investigator's report. Code read:
services/messaging OutboxRelay, DeadLetters, QuietProducerListener; account-service Trace, RequestLogSafetyTest.

## Read

Almost all of this card can be undone with an env switch, and it has no secrets, auth or payment logic.
Two places need care:

1. **A new place for customer data to go: span exception events (class 4, a candidate, to John).**
   The project has closed this same leak three times: NIS-14 R7 (logs and problems), NIS-17 F1 (the DLT
   drops `EX_MSG` and the stack trace because "a message can quote customer data: the Postgres driver's
   'Failing row contains (...)', a parser quoting its input"), and NIS-19 F7 (QuietProducerListener).
   The OTel agent sends those same exception messages somewhere new. By upstream default (not run here),
   it records an exception that crosses an instrumented boundary as a span event, with `exception.message`
   and `exception.stacktrace`: on the Kafka consumer's process span (the listener throws, so the message
   the DLT drops is recorded), and on a JDBC span (the SQLException, even when the app catches it and logs
   only the class name, as OutboxRelay and QuietProducerListener do). Step by step: a poison event or a
   failed insert quotes an address. The span event carries it to Jaeger locally, and once NIS-30 turns on
   export, to Application Insights. Local Jaeger keeps it in memory and loses it when the container dies,
   so that is easy to undo. **The export to Application Insights is the step that cannot be undone** (it
   sits in the workspace for the whole retention period). The plan's AC2 checks logs only, and the
   in-JVM tests never attach the agent, so as planned nothing would catch this.
2. **The relay guard (flagged path, the plan already covers it).** How it could break: the tracing code
   throws on row k of a 100-row batch, the transaction rolls back, and rows 1..k-1 are sent again every
   500 ms with no end. Consumers drop the duplicates (idempotent on event id), so nothing is posted twice.
   But the outbox stalls for good behind one bad row. That is the real harm, and the plan's "any failure
   publishes as today" is the right guard if the catch is broad enough: `RuntimeException` and
   `LinkageError` (an api/agent mismatch is an Error), around the extract only, never around the send.
   Services' note (a): the Scope is closed in try-with-resources even when the send throws. Services' note
   (b): never log the payload or a parse message.

Checked and fine as planned: Kafka spans record the key, which is an account id; db statements are
sanitized by default; the agent captures no HTTP headers (Authorization included) unless
`OTEL_INSTRUMENTATION_HTTP_*_CAPTURE_*_HEADERS` is set; in Azure, OTLP logs carry the same records as the
console, so that sink holds nothing the console doesn't. An attacker-chosen `traceparent` already reaches
Trace.idFrom today. The nginx pass-through adds nothing new.

## Smallest right version (my changes, ranked)

1. **Extend AC2 to spans, proven by one drive, before NIS-30 turns on export** (about 20 lines of script,
   or a recorded manual drive; under 30 min). Reuse RequestLogSafetyTest's marker: on the platform stack
   with the agent attached, submit a malformed move body with the marker in the address, publish a poison
   event carrying the marker, then pull `jaeger:16686/api/traces` for each service and grep for the
   marker, the phone, and the Postgres password. Clean: done. If the marker is there, John decides (the
   never-exempt rule): fix here, or card it at high, with the card blocking NIS-30's App Insights
   export. I know of no agent switch that drops `exception.message` (a guess). The fixes I know of are an
   agent extension that wraps the exporter, or turning off the instrumentations that record it.
2. **The relay test proves the guard by deletion.** Three rows in one batch: good, then a bad traceparent
   (malformed, missing, and non-JSON payload, each a case), then good. All three are published once, in
   order. Delete the catch and the test fails. Keep Services' "row 2 not parented by row 1" check: it is
   cheap.
3. **Less ceremony elsewhere.** Only the relay is a flagged path. The Dockerfile, compose, nginx and
   architecture.md changes are config: check them by driving the stack (the trace's span list and a log
   sample, as the plan says), with no tests-first or deletion proofs. Fix the description line that still
   says "unflagged, Counsel: no". Memory: measure payment-processor on a full run as well. An OOM kill there
   is a crash that NIS-19's idempotency already handles, not a new class-3 path, but it should be seen.

Size: the plan's M band holds; these add about 20 script lines and 3 test cases.

## Slope

Clean. The relay reads a fact the event already has, in one shared place. The only new sink is the
telemetry backend, and change 1 checks it once rather than adding a mechanism.

## Recommendation

Go, with changes 1 and 2 in the build and the span check passing before NIS-30 enables Application
Insights export.

## What would change my mind

If the drive shows the agent records no exception message on the Kafka process span or the JDBC span
(the upstream defaults have changed, or Spring catches the exception first), change 1 drops to a one-line
note in the evidence. If the managed agent in Azure can drop attributes before export, the fix moves to
NIS-30 as config.
