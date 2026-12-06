# ADR-010: One OpenTelemetry Java agent, locally and in Azure; the trace id comes from the agent

**Status:** Accepted (John, 2026-12-06, NIS-22)

## Context

Architecture §4 named the Application Insights Java agent for Azure and the OpenTelemetry Java agent
with Jaeger locally: two agents, two behaviours to test, and an image that differs by environment. The
correlation id (architecture §6) was to be generated "at the gateway (or the portal)". In Azure the
gateway is API Management and the portal sends no `traceparent`, so a gateway rule written for local
nginx would not exist there, and the Account Service's own fallback (`Trace.idFrom`) would start a
second trace id beside the agent's: one move, two traces in Application Insights.

## Decision

- Every service image carries the plain OpenTelemetry Java agent (pinned version and checksum in
  `services/Dockerfile`). All of its settings come from env: locally compose exports OTLP over gRPC to
  Jaeger; in Azure the Container Apps environment's managed OpenTelemetry agent, with an Application
  Insights destination for traces and logs, injects the OTLP endpoint (Deploy, NIS-30). The image is the
  same in both. Architecture §6 is the one list of the settings.
- The trace and correlation id come from the agent's current span. The agent continues a valid incoming
  `traceparent` or starts one, so the same image gives one trace behind nginx, API Management or no
  gateway at all. `Trace.idFrom` falls back to today's rule only without the agent.
- The CloudEvents `traceparent` attribute stays the tracing contract (events.md). The outbox relay makes
  it current around each send, so the agent's producer span and its Kafka header continue the trace; the
  relay's own polling runs under an unsampled parent so it is not a trace per poll.

## Consequences

- One agent to learn and test; a local trace and an Azure trace have the same shape.
- The Container Apps managed agent's Bicep is a preview API version (Deploy, 2026-12-06). If it fails
  on Monday, the way out is Microsoft's Application Insights Java agent, which reads the
  `APPLICATIONINSIGHTS_CONNECTION_STRING` every app already has (NIS-25's apps.bicep): a second jar and
  an env switch in the image, decided on NIS-30.
- The agent adds about 60 to 100 MiB per JVM: compose limits rose to 384m (320m for the watcher).
- Dependabot does not watch the agent's download URL: its version and checksum are bumped by hand.
- The agent records exception messages on spans. NIS-22 checked them for customer data (none); a new
  exception text that carries a customer's data would now reach traces as well as logs.
