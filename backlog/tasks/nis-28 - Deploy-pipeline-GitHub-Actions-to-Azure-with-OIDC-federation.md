---
id: NIS-28
title: 'Deploy pipeline: GitHub Actions to Azure with OIDC federation'
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:35:01Z'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-3
priority: medium
ordinal: 11000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Platform. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

A deploy workflow on push to main (and manual dispatch): build and push images to ACR, deploy Container Apps revisions and the Static Web App, authenticating with a federated credential (no stored Azure secret). A GitHub environment with John as required reviewer for production.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 No Azure secret stored in GitHub; OIDC federated credential only
- [ ] #2 A merge to main deploys and the new revision serves traffic (evidence: revision name and a request through APIM)
- [ ] #3 Environment protection requires John's approval
<!-- AC:END -->
