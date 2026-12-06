---
id: NIS-28
title: 'Deploy pipeline: GitHub Actions to Azure with OIDC federation'
status: Deploy
assignee:
  - deploy
created_date: '2026-12-05T05:35:01Z'
updated_date: '2026-12-06 17:30'
labels:
  - mon
dependencies:
  - NIS-25
  - NIS-3
priority: medium
ordinal: 4700
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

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

2026-12-05 from NIS-8 (portal shell) counsel, relayed by UI; details in NIS-8's counsel note on main at b4dd7e5. Set a Content-Security-Policy with script-src 'self' in staticwebapp.config.json. If we do nothing, an XSS bug could steal tokens, not only deface the page.

2026-12-05 21:50 ET (Platform, 7a; NIS-51 lane split): this card must edit two Platform files, .github/workflows/codeql.yml (add the actions language / scan this workflow) and .github/rulesets/main-merge-gate.json (its check name). Platform agrees to Deploy making those two edits for this card (NIS-51). Re-applying the ruleset on GitHub stays John's gated step. Name the workflow file (e.g. .github/workflows/deploy.yml) in lanes.md's Deploy row when it lands.

2026-12-05 21:56 ET (Platform, 7a; NIS-51 review): correction to the note above: Deploy does NOT edit docs/process/lanes.md (Platform's, a rule file). When the deploy workflow file lands, tell Platform its path and Platform adds it to the Deploy row.

2026-12-06 00:25 ET (UI / nisource-interview-59, from NIS-38 review F4): From NIS-38 (PR #27), the portal's `vite build` copies NO public dir (`publicDir: false`; the MSW worker lives in `apps/portal/public-dev/`, dev only). A static file the deploy needs (say `staticwebapp.config.json` with the CSP) must not go in `apps/portal/public/`, or it silently never ships. Put it beside the deploy, or tell UI and we'll add an explicit copy step.

2026-12-06 00:36 ET (Deploy, a4, from NIS-25 counsel, Security seat). If the pipeline runs provision, its federated identity needs role-assignment rights (NIS-25 assigns roles), not just Contributor. Scope it to the RG rg-upd-app-<env>. Run azd from a fixed env name; never one that maps to rg-upd-dev.

2026-12-06 12:30 ET (Deploy, a4), from NIS-25 review round 4 (F1). The payment-processor JOB's image is the Bicep param paymentProcessorImage, from azd env PAYMENT_PROCESSOR_IMAGE. azd does not deploy jobs.
(1) This pipeline is its ONE writer: when it pushes the processor image, write PAYMENT_PROCESSOR_IMAGE (azd env, or the provision parameter) to that exact tag, and update the job only through that param, never with a side-channel 'az containerapp job update' a later provision would undo.
(2) Once a real image exists, make the param fail closed: required, with no empty default (a one-line infra change on this card), so a provision from an env without it fails instead of resetting the job.
(3) Never provision from an env where it is empty. An empty value puts back the placeholder, which exits 0 and posts nothing.
<!-- SECTION:NOTES:END -->
