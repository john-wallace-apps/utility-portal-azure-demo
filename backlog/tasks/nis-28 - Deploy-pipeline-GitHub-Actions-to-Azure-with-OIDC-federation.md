---
id: NIS-28
title: 'Deploy pipeline: GitHub Actions to Azure with OIDC federation'
status: Platform
assignee:
  - platform
created_date: '2026-12-05T05:35:01Z'
updated_date: '2026-12-05 08:28'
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 from NIS-3 review F7 (routed): CodeQL scans java-kotlin and javascript-typescript only. When this card adds workflows, add the `actions` language to the matrix in .github/workflows/codeql.yml. Its check name 'analyze (actions)' then also goes into .github/rulesets/main-merge-gate.json, and John re-applies the ruleset (gated). Also from the NIS-3 counsel (security seat): id-token: write on the deploy job only; bind the OIDC subject to a GitHub environment limited to main; store no Azure secret.
<!-- SECTION:NOTES:END -->
