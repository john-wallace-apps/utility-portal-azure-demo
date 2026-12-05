# ADR-006: Build local-first; deploy to Azure Monday, with a Cloudflare tunnel as the fallback

**Status:** Accepted (John, 2026-12-05)

## Context

External services can hit snags (quotas, tenant setup, networking) with little time to recover before Tuesday. John already exposes local stacks through Cloudflare tunnels for Stocker and Shoebox.

## Decision

Build and prove everything locally first (Saturday and Sunday). Deploy to Azure on Monday. **Trigger:** if the Account Service is not serving through APIM on Container Apps by **Monday 6 PM**, switch the demo to the local stack behind a Cloudflare tunnel, and keep whatever Azure pieces do work (Entra sign-in works through a tunnel hostname). Say plainly in the demo which mode is running.

## Consequences

- Azure is the goal (it is the point of the exercise); the tunnel only protects the demo.
- Configuration-driven endpoints make the switch a config change, not code.
- The tunnel config is ready on Sunday so the switch takes minutes.
