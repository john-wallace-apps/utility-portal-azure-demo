# ADR-004: The portal is a Vite single-page app, not Next.js

**Status:** Accepted (John, 2026-12-05)

## Context

John's default for TypeScript web work is Next.js. This portal is static: it calls APIs through the gateway and needs no server rendering, and it deploys to Azure Static Web Apps.

## Decision

Build the portal with **React + Vite + TypeScript + MUI**, deployed as static files to Static Web Apps. Data fetching with TanStack Query; API types generated from `contracts/account-api.openapi.yaml`; MSW mocks generated from the same spec so the UI lane builds before the services land.

## Consequences

- No Node server to host, secure or scale; the gateway is the only entry point.
- MUI matches the posting and the design (`docs/architecture/architecture.md` links it).
- A deliberate exception to John's Next.js default, recorded here so it is not "fixed" later.
- If server rendering were ever needed (SEO for public pages), that would be a separate public site, not this portal.
