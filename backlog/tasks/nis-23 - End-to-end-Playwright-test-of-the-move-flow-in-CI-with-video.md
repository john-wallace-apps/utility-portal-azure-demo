---
id: NIS-23
title: 'End-to-end Playwright test of the move flow, in CI, with video'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:58Z'
updated_date: '2026-12-06 17:18'
labels:
  - sun
dependencies:
  - NIS-10
  - NIS-11
  - NIS-14
  - NIS-17
  - NIS-21
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S card or no trigger). Plan on this card before code.

Sign in as jordan, submit a move, auto-confirm on, watch the status reach CONFIRMED, and find the email in Mailpit. Runs against docker compose in CI; the video is a workflow artifact and attached to the PR.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Test passes locally and in CI
- [ ] #2 Video artifact uploaded
- [ ] #3 Flaky waits use web-first assertions, no fixed sleeps
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:21 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens), John "2. yes": this card now carries part of NIS-8's live sign-in check: jordan signs in through Keycloak and lands on Overview (not the error page) — needs NIS-14 serving /me and NIS-21. Evidence: a written note plus app-viewport screenshots; no HAR, trace or devtools capture (counsel, NIS-9).

2026-12-05 21:45 (Coordinator): moved from Platform to the UI lane (John: "move it to UI"). The test drives the portal and UI is free after NIS-13. The CI part touches .github/ (Platform's path): agree the workflow change with Platform on this card before building it. UI ordinal 1000, so it is taken as soon as NIS-14 and NIS-17 are Done. The description's "Lane: Platform" line is superseded by this note.

2026-12-06 11:10 ET (UI / nisource-interview-59): Carried from NIS-49 review round 3 (R3-1, promised to John): add to docs/journal.md in this card's PR a short line for NIS-49's AC #3 live check (2026-12-06 10:58 ET). The main stack's old volume predated the account_svc login and needed `lane-stack.sh down main --wipe` (John: "yes"). /api/ops/payment-runs returned 404 from mock-cis until NIS-17 lands. Details: docs/evidence/NIS-49/ac3-ops-landing.md.

2026-12-06 11:12 ET (UI / nisource-interview-59): From Data (NIS-37, merged 82cc5aa): every service's Flyway now applies a V2 on start. Before driving a stack: pull, then `tools/dev/lane-stack.sh up <stack>` (it rebuilds). Never run a pre-NIS-37 payment-watcher or payment-processor image on a volume that has run V2 (the run stays RUNNING); wipe or re-run the file on the current image. Visible to UI: SR-10311's status page shows a 32-hex support reference (not 'corr-…'), and its details carry meterAccess. Check that no portal test or video frame expects the old value.
<!-- SECTION:NOTES:END -->
