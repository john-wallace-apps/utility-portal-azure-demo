---
id: NIS-24
title: 'Cloudflare tunnel fallback ready: config, redirect URIs, runbook'
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:34:59Z'
labels:
  - sun
dependencies:
  - NIS-21
priority: medium
ordinal: 7000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

ADR-006's fallback, ready before Monday: cloudflared config exposing the gateway and portal, Keycloak and Entra redirect URIs for the tunnel hostname, and a one-page runbook to switch in minutes.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The local stack works end to end through the tunnel hostname
- [ ] #2 Runbook in docs/runbooks/tunnel-fallback.md
<!-- AC:END -->
