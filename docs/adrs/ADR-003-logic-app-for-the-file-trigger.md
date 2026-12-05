# ADR-003: An Event Grid-triggered Logic App starts the payment processor

**Status:** Accepted (John, 2026-12-05)

## Context

A file landing in Blob storage must start processing. Options: the processor polls the container; a Logic App reacts to Event Grid `BlobCreated` and starts the job; an Azure Function does the same in code.

## Decision

In Azure, **Event Grid `BlobCreated` → Logic App (Consumption) → start the Container Apps job** with the blob path. Locally, the processor runs a **watcher** that polls the Azurite container (no Logic Apps runtime locally).

## Consequences

- Shows Logic Apps and Event Grid, both named in the posting, in the role they fit: glue, not business logic.
- The processor has two entry points (watcher, job argument) that call one `processFile(path)`; tests cover that one path.
- If the Logic App fights us on Monday, the fallback is the watcher running in Azure too (already built).
