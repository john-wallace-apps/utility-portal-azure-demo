# ADR-007: The Mock CIS confirms service requests asynchronously through a work queue

**Status:** Accepted (John, 2026-12-05)

## Context

Real billing systems confirm service orders later, sometimes after a person reviews them. The Status screen's timeline needs something to advance it, and the demo should show the customer side and an internal tool acting on the same event stream.

## Decision

The Mock CIS consumes `ServiceRequested` into a **work queue** (schema `cis`). An ops clerk confirms or rejects each item on the console; the CIS then publishes `ServiceRequestConfirmed` or `ServiceRequestRejected`. An **auto-confirm** switch (with a delay, default 10 s) handles unattended demos.

## Consequences

- The customer's timeline visibly waits, then advances: the async, event-driven story made visible.
- Shows the shielding pattern: a slow CIS slows confirmations, never the portal.
- Adds one screen and two endpoints. Rejections need a reason, shown on the customer's timeline.
