# Architecture Decision Records

Format: Michael Nygard's (Title, Status, Context, Decision, Consequences). Numbers are allocated as
the highest existing number + 1, and a gap is never filled. ADRs are authored on a branch through a
PR, never reserved first.

| ADR | Decision |
|---|---|
| [ADR-001](ADR-001-container-apps-over-app-service.md) | Host the Spring Boot services on Container Apps, not App Service |
| [ADR-002](ADR-002-kafka-locally-event-hubs-in-azure.md) | Kafka locally, Event Hubs' Kafka endpoint in Azure, one Spring Kafka codebase |
| [ADR-003](ADR-003-logic-app-for-the-file-trigger.md) | An Event Grid-triggered Logic App starts the payment processor |
| [ADR-004](ADR-004-vite-spa-not-nextjs.md) | The portal is a Vite single-page app, not Next.js |
| [ADR-005](ADR-005-postgres-schema-per-service.md) | One Postgres server, one schema and one database user per service |
| [ADR-006](ADR-006-local-first-with-tunnel-fallback.md) | Build local-first; deploy to Azure Monday, with a Cloudflare tunnel as the fallback |
| [ADR-007](ADR-007-async-confirmation-with-cis-work-queue.md) | The Mock CIS confirms service requests asynchronously through a work queue |
| [ADR-008](ADR-008-thin-events-fetch-details-by-reference.md) | Thin events; consumers fetch customer details by reference |
| [ADR-009](ADR-009-entra-only-data-planes-in-azure.md) | In Azure, data planes take Entra sign-in only, with roles per resource; Postgres on Key Vault passwords; external ingress guarded by each service's token check |
