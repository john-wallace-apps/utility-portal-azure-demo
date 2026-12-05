# ADR-001: Host the Spring Boot services on Container Apps, not App Service

**Status:** Accepted (John, 2026-12-05)

## Context

The posting names App Service, and it would host Spring Boot well. We need four services and one batch job, cheap enough to sit idle on a free trial, and the same container images we run locally.

## Decision

Run the services on **Azure Container Apps** (consumption plan) and the payment processor as a **Container Apps job**. Images are built in CI and pushed to Azure Container Registry.

## Consequences

- Scale to zero keeps idle cost near nothing; the monthly free grant covers the demo.
- Jobs give the nightly processor a native home (started by the Logic App), which App Service lacks.
- The same images run in `docker compose`, so local and Azure differ only in configuration.
- Cost: no deployment slots; a revision-based rollout instead. Cold starts after scale-to-zero (a few seconds); acceptable for a demo, and `minReplicas: 1` fixes it when it matters.
- Interview answer for App Service: right choice for a single always-on web app, or when a team already runs it; we would pick it if NiSource standardises on it.
