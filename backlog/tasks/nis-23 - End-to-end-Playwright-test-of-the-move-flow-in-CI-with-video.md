---
id: NIS-23
title: 'End-to-end Playwright test of the move flow, in CI, with video'
status: In Progress
assignee:
  - ui
created_date: '2026-12-05T05:34:58Z'
updated_date: '2026-12-06 17:27'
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

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v1 (2026-12-06 12:19 ET, UI: nisource-interview-1c)

Still wanted? Yes. If we do nothing, the move flow, the demo's centrepiece, has no end-to-end proof through Keycloak, the gateway, Kafka and the Mock CIS, and nothing catches a break between lanes before John demos it. implementation-handoff §6 names this test.

**Premise finding (goes to John):** the card says "find the email in Mailpit". No email exists yet. The notification worker is a skeleton (one Application class); NIS-18 (Notification Worker: events to email over Service Bus, SMTP sender) is the top of the Services queue and has not started. And locally, email rides a real Azure Service Bus namespace (NIS-33). In CI that needs a GitHub secret, which is a gated step, or the emulator (8 GB+, more than a runner has). Proposed: this card stops at CONFIRMED. The Mailpit step becomes a new UI card that depends on NIS-18 and runs locally, with CI email decided on that card. If we do nothing: the video ends at CONFIRMED with no email, until NIS-18 lands.

**Goal:** the Sunday milestone, "end to end locally", and the demo. One recorded run of the move flow, the one the interview shows.

**Scope (the smallest version):** one Playwright test, run against a full local stack (the `main` profile: gateway, Keycloak, account-service, mock-cis, Kafka, Postgres) and the Vite portal.
1. ops signs in through Keycloak, opens the work queue, and turns on "Confirm requests automatically" with a 3-second delay. Save.
2. jordan signs in through Keycloak and lands on Overview, not the error page (the live sign-in check NIS-9 moved here).
3. jordan files a move (type, stop and start addresses and dates, contact, authorize) and submits.
4. The status page reaches CONFIRMED through its own polling. The wait is a web-first assertion; no fixed sleep.
5. Teardown: ops sets auto-confirm back to what it was. It runs even when the test fails.
Video on for both browser contexts. Done = the test passes locally and in CI, the CI run uploads the videos as an artifact, the jordan video is committed to docs/evidence/NIS-23/ and linked in the PR, and the journal line from NIS-49 is in.

**Approach:**
- `apps/portal/e2e/move-flow.spec.ts` and `apps/portal/playwright.config.ts` (UI's paths). `@playwright/test` is a portal devDependency. Script `npm run e2e`, Chromium only.
- Vitest must not pick up e2e/: set an explicit `test.include` of `src/**`.
- Config from env, none baked in: `E2E_PORTAL_URL` (default http://localhost:5183, the main block), `DEMO_USER_PASSWORD` (from .env, local-only). Users jordan and ops are the realm's.
- Locators by role and label (the screens' own labels), so a copy change breaks the test loudly.
- A unique stop date or contact phone per run, so a re-run on the same stack never matches an earlier request. The test reads the SR id from the confirmation, then opens that request's status.
- CI: a NEW workflow `.github/workflows/e2e.yml` (Platform's path, so agree it with Platform on this card before writing it). It runs on pull_request with a path filter (apps/portal/**, services/**, contracts/**, docker-compose.yml, local/**, the workflow itself) plus workflow_dispatch. NOT a required check (that would be a ruleset change). Steps: checkout, `cp .env.example .env`, setup-node, `npm ci`, `npx playwright install --with-deps chromium`, `tools/dev/lane-stack.sh up main`, `npm run e2e`, upload-artifact for test-results (always, so a failure's video ships too), and on failure the container logs (ids only; no bodies are logged). timeout-minutes 30. Pinned action shas, as ci.yml does.
- The journal line for NIS-49 AC #3 (promised to John) in docs/journal.md.

**Options considered:**
- (chosen) Separate e2e.yml with a path filter: ci.yml's required checks stay fast and unfiltered.
- A job in ci.yml: ci.yml says pull_request is unfiltered for its required checks, so an e2e job would run the full stack build (around 10 min) on every board-free docs PR too.
- Set auto-confirm through the API in setup instead of the ops screen: shorter, but the portal client is public PKCE with no password grant, so it needs a token dance. The ops screen in the video also shows the demo's second role.

**Reversibility:** all additive (a test, a dev dependency, a non-required workflow). Delete to undo. Nothing persisted except the ops setting, which the teardown restores.

**What already knows this:** the screens' labels (portal components, the source); the demo users and password (realm and .env.example; read from env, not copied); the main block's port 5183 (ports.sh; the default only, env wins); the auto-confirm range 0-600 s (the OpenAPI spec; the test uses 3). No new holder of any fact.
**Forest:** not adopted (dev-practices.json). Grade by inspection: MINOR.

**Debt:** a second test layer to keep in step with the screens' copy. That's intended: it is how a copy change that breaks the flow gets caught.

**NOT DOING:**
- Mailpit email (above). If we do nothing: no email proof until NIS-18 and the new card.
- Clerk confirm and reject paths, other request types, the payment flow: Vitest and NIS-17's drive cover them. If we do nothing: one flow is proven end to end, as handoff §6 asks.
- Firefox and WebKit. If we do nothing: Chromium only; the demo runs in Chrome.
- Making it a required check. If we do nothing: a red e2e run does not block a merge; the author reads it.

**The way out:** not applicable; the test refuses the user nothing. Teardown restores the ops setting even when the test fails.
**Other handlers:** none; no input handling changes.
**Conflicts with principles:** "Azure hands-on is goal one": this is local only, by design (ADR-006, the local stack proves the code first). An Azure run is NIS-30's or NIS-28's.

**For the implementer:** no secret in the repo (DEMO_USER_PASSWORD from env; .env.example's values are local-only); the video shows only sample data (Demo Utility Co., jordan's sample account); no customer data in CI logs (container logs on failure are ids only). Never weaken a wait into a sleep. Docker has 6 GB: check `docker stats` before bringing up main, and tell John (no Coordinator live).

**Size band:** M (about 120-200 code lines: spec, config, workflow). **Re-plan trigger:** over about 400 code lines, review round 3, or any change to app code beyond test ids (none planned).

**Risk flag:** unflagged (it is a test). Tests at completion, driven on the real stack. **Counsel:** yes (M card, and a seam with Platform over .github/). Investigator plus the core four; Operator for CI.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 15:21 (UI / nisource-interview-80), from NIS-9 (Overview and Billing screens), John "2. yes": this card now carries part of NIS-8's live sign-in check: jordan signs in through Keycloak and lands on Overview (not the error page) — needs NIS-14 serving /me and NIS-21. Evidence: a written note plus app-viewport screenshots; no HAR, trace or devtools capture (counsel, NIS-9).

2026-12-05 21:45 (Coordinator): moved from Platform to the UI lane (John: "move it to UI"). The test drives the portal and UI is free after NIS-13. The CI part touches .github/ (Platform's path): agree the workflow change with Platform on this card before building it. UI ordinal 1000, so it is taken as soon as NIS-14 and NIS-17 are Done. The description's "Lane: Platform" line is superseded by this note.

2026-12-06 11:10 ET (UI / nisource-interview-59): Carried from NIS-49 review round 3 (R3-1, promised to John): add to docs/journal.md in this card's PR a short line for NIS-49's AC #3 live check (2026-12-06 10:58 ET). The main stack's old volume predated the account_svc login and needed `lane-stack.sh down main --wipe` (John: "yes"). /api/ops/payment-runs returned 404 from mock-cis until NIS-17 lands. Details: docs/evidence/NIS-49/ac3-ops-landing.md.

2026-12-06 11:12 ET (UI / nisource-interview-59): From Data (NIS-37, merged 82cc5aa): every service's Flyway now applies a V2 on start. Before driving a stack: pull, then `tools/dev/lane-stack.sh up <stack>` (it rebuilds). Never run a pre-NIS-37 payment-watcher or payment-processor image on a volume that has run V2 (the run stays RUNNING); wipe or re-run the file on the current image. Visible to UI: SR-10311's status page shows a 32-hex support reference (not 'corr-…'), and its details carry meterAccess. Check that no portal test or video frame expects the old value.

2026-12-06 12:20 ET (UI, nisource-interview-1c): Platform (nisource-interview-4b) agrees to option (a): UI writes .github/workflows/e2e.yml in this PR on the plan's terms. Those terms: a new file with ci.yml untouched; not a required check; a path filter plus workflow_dispatch; ubuntu-latest with a 30 min timeout; persist-credentials false; contents: read; actions pinned by sha; no secrets; test-results always uploaded; compose logs uploaded on failure. Platform reviews the workflow file when asked.
Platform's runner notes:
- lsof may need an apt install.
- Wait for the portal port before the test. lane-stack.sh already waits with a curl loop.
- The main stack's host is plain localhost, so *.localhost resolution is moot.
- A cold image build takes minutes, so keep the 30 min timeout.
- NIS-22 (observability) adds the OTel agent and changes nothing here.
Waiting on: John's answer on the email split (the plan's premise finding) and the counsel.

## Senior Counsel — plan (2026-12-06 12:26 ET)
**Seats:** Investigator; the core four; Operator (a CI workflow that runs the whole stack); Compliance and security (workflow permissions, and artifacts downloadable from a public repo). The reports are in docs/evidence/NIS-23/counsel/ in the PR. The Investigator broke read-only once: a `git pull --ff-only` in the root, board commits only, and the root is clean (checked). No seat touched the worktree beyond its report.
**Facts that changed the plan:**
- There is no confirmation screen. Submit goes straight to /requests/<id>. CONFIRMED shows as the "Confirmed" timeline step and a "Completed" chip, never the word CONFIRMED.
- No compose profile is called main. main maps to `all`, about 3.8 GB of limits.
- The generated API types are gitignored, and lane-stack.sh starts `npx vite`, skipping the `predev` gen:api. So a fresh worktree or runner serves a broken portal.
- Auto-confirm is stack-wide (ADR-007).
- The repo is PUBLIC, so artifacts can be downloaded.
- NIS-18 is behind NIS-60 in the Services queue, not next.
- implementation-handoff §6 has no email step.
- card-review §1 flags `.github/workflows/**` permissions.
**Agreement (every seat):** go. Stop at CONFIRMED; the email check goes to a follow-on card that depends on NIS-18 (John to decide). No never-exempt finding. The flow steps change to match the screens. The teardown reads the prior auto-confirm values and restores both. Local testing first; CI in a separate e2e.yml on Platform's terms.
**Splits:**
- Where the local run goes. Risk: the ui stack. Operator: main, with care. FACT: the ui profile has no containers (lane-stack.sh profile ui = nothing), so only main or a compose change can run it. Taken: main, which is down and idle now. Its images build from this branch, which changes no service code. Bring main down after; John's word asked.
- gen:api. Architect: fix the root in lane-stack.sh (`npm run dev`). Pragmatist and Operator: a step in e2e.yml. FACT, settled by Platform's answer: asked Platform for (a) the lane-stack line in this PR.
- CI timebox. Pragmatist: 3 red runs or 18:00. User advocate: about 90 min. VALUE, minor. Taken: 3 red runs or 18:00, whichever comes first. Then the local test and video land, and CI goes to a Later card.
- The "Completed" chip on a future-dated confirmed move (User advocate): copy, outside this card's scope. VALUE: John decides whether to card it.
**Slope:** flat. Additive, no app code, no new rule.
**Recommendation, as plan v2 deltas:**
1. Flow:
   - ops signs in and lands on the work queue, reads the auto-confirm values, then sets on, 3 s.
   - jordan signs in and lands on the Overview heading, with no error-page text.
   - jordan files a move with run-time dates (today + 30 and today + 31), takes the SR id from the /requests/<id> URL, and waits for the "Confirmed" step, timeout 60 s.
   - Drop the unique-per-run data.
   - The sign-in goes in one helper, signIn(page, user).
   - Labels: import from display.ts where display.ts holds them.
2. Teardown: restore both prior values, in afterAll. After an interrupted run, check the ops panel shows the seed values.
3. Security:
   - Set `trace: 'off'`. Commit only the jordan .webm.
   - Upload only apps/portal/test-results/, plus on failure `docker compose logs --no-color` and portal.log. Never config, env or inspect.
   - Artifacts: retention-days 14.
   - Header comment in e2e.yml: "public artifacts: never pull_request_target, never secrets.* here".
4. CI:
   - A concurrency group with cancel-in-progress.
   - Add tools/dev/** and .env.example to the path filter.
   - lsof: `command -v lsof || sudo apt-get install -y lsof`.
   - Print `docker compose version`.
   - Step timeouts: stack-up 20 min, test 10 min.
5. Type-check e2e with a small tsconfig.e2e.json (or state that it isn't type-checked).
6. Risk flag: the workflow file is flagged, the spec is not. The guard is Platform's terms, checked by inspection. The PR quotes the run's "GITHUB_TOKEN Permissions" section (Contents: read, Metadata: read).
7. Re-plan trigger: also add the calendar timebox (above).
**Dropped:** a required check, a lint gate or approval on the permissions (Risk: ceremony; the repo default is already read). A build cache (Operator: only if the first run is over 20 min, on a follow-up card). A Playwright webServer (Architect: a third way to start the portal).
**Mechanism:** none new. The gen:api gap gets fixed at its one home, lane-stack.sh.
changed: flow steps, teardown, trace and artifact rules, CI hardening, flag wording, timebox.
became: plan v2 (next note); size M holds, about 180-260 code lines.
counsel paid: yes. It caught a broken portal in CI, no confirmation screen, traces in a public repo, and the stack-wide auto-confirm.

2026-12-06 12:27 ET (UI, nisource-interview-1c): Platform (nisource-interview-4b) agrees to option (a): UI changes lane-stack.sh's portal start to `exec nohup npm run dev -- --port "$portal" --strictPort` in this PR, and Platform reviews it. That settles the gen:api split: the root fix goes in lane-stack.sh, with no gen:api step in e2e.yml. Platform's conditions, to be shown in the PR's Testing:
1. After `down <stack>`, nothing listens on the portal port and no npm or vite process is orphaned.
2. `status <stack>` still reports the portal up. The pid file now holds npm's pid.
3. A second `up` on a running stack refuses as it does today, and the lsof cwd check finds the portal directory.
Still waiting on: John's answers on the email split and the local main-stack run.
<!-- SECTION:NOTES:END -->
