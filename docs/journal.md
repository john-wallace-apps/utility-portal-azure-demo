# Journal

Append as you work: date and time started, card id with a one-line synopsis, issues found, useful
discoveries. Summary level. Newest at the bottom.

## 2026-12-05 (planning, Claude in claude.ai)

- Planned with John: PRD-lite, architecture, ADR-001 to ADR-007, contract drafts, process setup,
  board. UI design and whiteboard as Claude artifacts (links in `docs/implementation-handoff.md`).
- Decisions: lanes UI/Services/Data/Platform; Senior Counsel adopted; PR per card on a public repo
  (CodeQL and branch protection are free only on public repos); never-exempt class defined.

## 2026-12-05 (planning, Claude in claude.ai)

- Docker Desktop stays at 8 GB (John). Service Bus emulator dropped from the default local stack in
  favour of a real Basic dev namespace: new NIS-33, NIS-18 now depends on it. Architecture and
  handoff updated.

## 2026-12-05 00:58 (Platform, second session) NIS-2 (repo scaffold and local stack)

- Plan v1 on the card, John's additions as v2 (8 GB Docker with caps and per-lane profiles, real
  Service Bus Basic namespace, no container_name, JDK 21 per repo, trading-hours README section).
- Built: Maven parent + four health-only modules, Vite/React 18/MUI 9 portal with Vitest + MSW,
  compose stack (12 containers healthy, about 1.06 GB idle), `tools/dev/ports.sh` port map,
  `lane-stack.sh`, `bootstrap-worktree.sh`, `mvn` (JDK 21 launcher), `test-ports.sh`.
- Issues: no JDK 21 on the host (brew cask needs sudo; verified in a JDK 21 container meanwhile);
  MSW 3 option rename.

## 2026-12-05 (NIS-1, Platform)

- 00:40 NIS-1 (port Stocker's process tooling): lane roster (`tools/lanes/`), `card-lock`, new
  `ready.sh`, seven counsel agents and the reviewer, skills `nis-implement`, `nis-counsel`,
  `nis-pickup`, `nis-wrapup`. John reviewed the plan in place of the counsel (this card creates it).
- Holds removed from `lanes.py` and `compact-reorient`; nine holds-only tests dropped, two added
  (the roster default, two worktrees sharing card-lock), six for `ready.sh`.
- Found: Stocker's `install.sh` would overwrite `~/.local/bin/claude-lane`, which serves Stocker, so
  the tools run by path here. The checkout's folder is still `NiSource-interview`, so the roster
  name is pinned to `utility-portal-azure-demo` in the wrappers and `.claude/settings.json`.
- 01:50 NIS-1 review rounds 1-3 all found holes in the hand-written board-commit/push confirmation.
  John's round-4 design: one script, `tools/board/board-commit.sh`, under card-lock, stop on any
  failure, verify ancestor + file on origin. 11 throwaway-clone tests (lock busy, rebase stop,
  mistyped path, nothing to commit, rejected-then-retried push, push error, re-run, not on main).

## 2026-12-05 (NIS-3, Platform)

- 03:08 NIS-3 (CI and governance) picked up by nisource-interview-f4 from the Platform handoff.
  Plan, then counsel (six seats). Counsel changed: one ruleset became two (`main-history` with no
  bypass, so even the admin cannot force-push main; `main-merge-gate` with admin bypass for board
  commits), the `tools` job moved to macOS (no shlock skip list), push-to-main ignores board paths,
  Dependabot majors ignored until after the demo, Node 22 from `.nvmrc`.
- Found: secret scanning and push protection were already on; the plan's ask was dropped.
  Path-scoped exemptions do not exist in branch rulesets, so "board paths bypass the PR rule" was not
  an option.
- 03:20-03:30 Throwaway PR #4 (closed unmerged): the planted SQL concatenation raised `java/sql-injection` (high)
  under `build-mode: none`, and a failing test turned CI red. Surprise: on a `pull_request` run the
  CodeQL upload succeeds without `security-events: write`, so that guard was proven on a push run
  instead (`docs/evidence/NIS-3/probe.md`).

## 2026-12-05 (NIS-4, Services)

- 03:05 Services lane claimed by nisource-interview-58 (first holder, no handoff doc). NIS-4 (Account
  API contract) taken on John's word. Plan, then UI restatement (17 differences, all accepted), then
  counsel (Investigator plus five seats). John agreed: the two class-2 gaps and the class-3 gap fixed
  in the card, OpenAPI 3.0.3, band up to ~1,800 lines, ratify without NIS-6's balance answer.
- Counsel found: a user token from the same Keycloak issuer could have read any account through
  `/internal/**` (fixed with two audiences and a service role); the batch API had no outcome for an
  unknown account and could not tell a resend from a true duplicate (fixed: `ACCOUNT_NOT_FOUND`, and
  DUPLICATE names the original run). NIS-19 now depends on NIS-4; NIS-16's ACs updated.
- Found: APIM imports OpenAPI 3.1 only partially and ignores `security` entirely, so roles live in
  `x-required-role` (lint-enforced). `$ref` inside an example value is NOT resolved (examples are
  literal); YAML anchors share nested example data instead.
## 2026-12-05 · NIS-8 (portal shell), UI lane
- 03:15 Started. Phase A on John's word (build what doesn't cross the account API contract); Phase B waits for NIS-4.
- Counsel moved config from a runtime `config.json` to build-time VITE_*. A runtime file would have
  broken CI's `test-ports.sh` and needed a Static Web Apps step that no card owns. Counsel also made the
  guard fail closed (loading, error) and gave the no-account user a home, so `/` can't loop.
- Discovery: proving `safeReturnTo` by deletion showed the `//` and `/\` prefix checks add nothing next
  to `new URL(v, origin).origin === origin`, so they were dropped and the URL check is the one tested.
- 12:10 Phase B on the ratified NIS-4 contract: the API client, the session from GET /api/me, and the generated mocks.
  The cross-user test caught `queryClient.clear()` leaving a mounted screen on user A's data; switched to `resetQueries()`.
- 12:30 Driven against a throwaway Keycloak realm on the UI ports: PKCE redirect, callback, the not-authorised page on an ops URL,
  sign-out with id_token_hint (Keycloak: 0 sessions after). The debug Chrome had to be fully quit (Cmd-Q) to move from 9513 to 9515.
- 12:45 Review round 1, F1: after sign-in the user detoured through /sign-in to their home page. The session had read "signed out"
  on /auth/callback before the token exchange finished. Reproduced only with a realistic delay in the fake exchange. Fixed by
  making "signed out" hold only for the path it was read on. Renewal was proven live: with a 120 s token, a new token was issued
  before expiry and the page stayed put.

## 2026-12-05 (NIS-5, Services)

- 12:15 NIS-5 (Event contracts) taken as a follow-on to NIS-4, on John's word. John agreed the requested
  event carries no address or phone (claim check, ADR-008). Data restated payment.posted (deterministic
  ids: accepted and generalised). Counsel (Investigator plus six seats): key every topic by account id
  (ordering per account was false), six topics in topics.json, an allowlist privacy guard, EventIds and
  the account guard in contracts-java, lookup failure semantics, the lookup's identity given owners on
  NIS-14/17/18/21/25/26/27. John: canned rejection text, band ~1,200, no NIS-4 change for postedAt.
- Built: 5 schemas, 21 fixtures, topics.json, contracts-java (35 tests), account-internal.openapi.yaml,
  ADR-008. Seven guards proven by deletion.
- Found: networknt json-schema-validator maps `$id` URIs to the classpath with `mapPrefix`, so schemas
  can `$ref` each other by relative `$id` without network access.


## 2026-12-05 (NIS-36, Platform)

- 12:24 Platform lane picked up by nisource-interview-fa from nisource-interview-f4 (handoff doc
  HANDOFF-2026-12-05-platform-f4). NIS-36 (card-lock two-holder race; the CI flake) taken on John's
  earlier word.
- Reproduced deterministically before any change: a slow-`ln` PATH shim plus the existing race hook
  shows a waiter entering while a live holder holds (3 of 3; the control is clean). Counsel (Investigator
  plus the core four) found a second reclaim path (macOS shlock removes a dead-pid lock after about
  1 s) and two traps in the fix (a lock file deleted by `lockf` without `-k`; running unlocked on an
  unexpected lockf status). Data reported a second flake (case 13, no stale lock): most likely the
  `ps` liveness check misreading a live holder.
- Fix: a kernel flock via `lockf` on fd 9, the command run with `9>&-`; no pid files, no reclaim.
  Case 9 retired and case 11 replaced (John: "2. yes"). Stocker has the same window (carded as
  Stocker TASK-1299); Shoebox runs no card-lock.
- Times on my first card notes were guessed, not read from `date`; corrected on the card.
## 2026-12-05 (NIS-6, Data)

- 03:04 Data lane picked up by nisource-interview-d4: doc-only pickup, since the lane had never been
  held. Took NIS-6 (database schema). Seed figures came from the design canvas (Billing, Overview,
  Admin, Status).
- Plan v1, then counsel (six seats plus the Investigator). Counsel changed:
  - three never-exempt class 3 holes closed: pinned seed payment ids, run status/count checks, the
    crash-resume rule;
  - a shared bootstrap SQL in place of a local-only init script;
  - an `R__` idempotent seed instead of `V1000__`, which blocks every V2;
  - the cross grant narrowed to two named tables;
  - columns reconciled with NIS-4 (activity as data);
  - an image build break caught (the Dockerfile copies module poms one by one).
- John: the balance is a running ledger (128.47, matching the design, where the old rule gave 32.27).
  The Azure roles went to a new NIS-34 (Platform, high). The payment-run history is seeded.
- Found while building: a login's default `search_path` (`"$user", public`) finds none of its tables.
  The bootstrap now sets each login's `search_path` to its schema, so services need no client setting.

## 2026-12-05 (NIS-10, UI)

- 13:22 UI lane picked up by nisource-interview-92 from nisource-interview-2d (HANDOFF-2026-12-05-ui-2d).
  The Coordinator's reorder put NIS-10 above NIS-9; John said "yes" to taking NIS-10 first.
- Counsel (Investigator plus five seats) changed the plan: STOP's required `finalReading` was missing
  (four seats); the Idempotency-Key is pinned after an unknown outcome (risk); no `<form>`, so Enter
  can't put an address in the URL (security); field limits are generated from the yaml (architect).
- Built the wizard on the generated mocks. Five guards proven by deletion. The double-click guard
  first passed with the guard deleted: `fireEvent` flushes a re-render, so the disabled button hid
  the missing ref. Both clicks now go inside one `act()`.
- Local Node 22.12 can't run vitest (undici needs zlib zstd, from Node 22.15). Used Node 22.23 (`nvm
  install 22`), which matches CI's `.nvmrc`.
- Driven against a throwaway Keycloak with mocks: one POST, a UUID key, the contract body, and a 202
  to `/requests/SR-10482`.
## 2026-12-05 (NIS-16, Services)

- 13:22 Services lane picked up by nisource-interview-9d from nisource-interview-58 (HANDOFF-2026-12-05-services-58), restated and claimed. NIS-16 (Mock CIS internal API and payments batch) started at 14:05 when NIS-6 merged, on John's "2. yes".
- Plan, then counsel (Investigator, core four and Security). Counsel changed:
  - three class-2 deletion proofs that a second guard would have masked: a role check hid a lost audience check, and a blanket deny made the /api audience check unprovable. Fixed with mixed-claim tokens and a real /api gate (aud account-api + ops-admin);
  - tests now run the production JWT decoder against a local JWKS server, not a swapped-in decoder;
  - the batch row outcome comes from the ledger's constraints (payment_pkey, payment_account_id_fkey), with no pre-check;
  - an address-text log leak through unreadable-body messages;
  - the contract used as a response oracle.
- Confirmed: Postgres checks the PK before the FK, so an existing paymentId with an unknown account is DUPLICATE.
- New shared modules: services/service-security (JWT rules) and services/test-support (DB bootstrap, test IdP, oracle). Data carded NIS-40 to move db-schema-tests onto the helper.
- Drove the service on the Services lane stack with real Keycloak client-credentials tokens (evidence: docs/evidence/NIS-16/drive.md). Host startup took 208 s against the lane Postgres.
- Review round 1 (PR #13) found a class-3 gap: a row that passes validation but that Postgres can't hold (an amount over numeric(12,2), a NUL in fileName, a far date) gave a 500 on every resend, stranding later rows. Fixed by bounding those fields as whole-batch 422s; reproduced, proven by deletion and re-driven. CodeQL's CSRF alert was dismissed as a false positive (stateless bearer API). Round 2 was clean; the new bounds go to NIS-7 so the processor quarantines such rows first.

## 2026-12-05 13:35 (Sat) — NIS-7 (payment file contract), Data, nisource-interview-3a
- Picked up Data from nisource-interview-d4 (live handoff). Plan, then counsel (the Investigator plus
  the core four).
- Clash wider than the card said: the bad-header sample `PAY-20261201.csv` was also a seeded run, so
  it would never have reached the header check. All live samples renamed: 1204 (demo), 1206 (clean),
  1207 (bad header).
- Counsel changed:
  - precedence into two stages, by who decides (processor, then CIS). One flat list would have made
    NIS-19 send in-file repeats, and a payment could count twice in the run record (class 3);
  - in-file dedupe "against the first occurrence SENT", from NIS-19's note, into the contract;
  - the re-drop rule now points at database.md;
  - the demo account left out of the cycled rows (it would have gone about $3,000 negative);
  - the test reads PAY-20261204's numbers from the account-api example (one home).
- The generator is Node, no dependencies, a seeded PRNG, byte-identical output. SampleFilesTest checks
  the files against the seeded database; 8 guards proven by planting.
- Review round 1 (PR #12):
  - the file allowed `96.2`, which the CIS's Money pattern refuses for the whole batch. Amounts are
    now sent as two-place strings;
  - one recorded guard proof was a container crash. The script now names the assertion that must fail;
  - from NIS-16's review: paid_on before 1900 became stage-1 BAD_DATE.
- Round 2 was clean. John: "1. yes" to row 117 paying Jordan's 128.47 (the live drop zeroes the
  balance).

## 2026-12-05 (NIS-21, Platform)

Started 13:34 ET (nisource-interview-95): local gateway routes and the Keycloak realm.
- Picked up Platform from the handoff doc; plan on the card, then counsel (Investigator plus five seats).
  Counsel changed:
  - class 1: no realm export is ever made (the realm is hand-written), and a static check refuses
    keys, hashes and literal secrets;
  - class 2: token checks for jordan without ops-admin, empty default roles, and service tokens with
    one audience each;
  - class 4: login by email off and Keycloak's event log listener removed, with a log grep in the test;
  - the ops user gets a name and email (Avery Patel), so login works and the Me contract holds.
- One `PORTAL_ORIGIN` per stack for the redirect URIs, web origin and CORS, instead of five static
  origins.
- Found while building:
  - Keycloak's login cookies are Secure. Python's cookie jar drops them over http.
  - nginx's quoted regex strings eat `\\`.
  - The account_id test, run with its guard removed, really changed jordan's account and tainted the
    next runs. It now restores the value.

## 2026-12-05 15:10 (Sat) — NIS-9 (Overview and Billing screens), UI, nisource-interview-80

- Took the UI lane from nisource-interview-92 (handoff HANDOFF-2026-12-05-ui-92.md).
- Plan L (~420 lines), counselled (core four). The counsel's main catch: Billing's CURRENT BILL from
  the newest statement would show $128.47 while Overview showed $0.00 after the live payment-file
  drop. Billing now reads the summary, as NIS-4 recorded.
- John: Eastern time for timestamps; the live sign-in check split (the Keycloak round trip here, the
  landings to NIS-23 and NIS-13).
- Built: `format/display.ts` (one home for money, days, times and labels; RequestType labels moved in
  from the wizard), `account/queries.ts`, `pages/shared/panels.tsx` (QueryPanel writes the loading,
  error and empty states once), the two pages.
- Driven on MSW with NIS-21's real realm in a throwaway Keycloak: jordan and ops sign in and out,
  0 portal sessions after each sign-out.
- Found: the worktree's `.env` predated the merge and lacked three `VITE_*` keys.


## 2026-12-05 15:12–16:10 ET · NIS-15 (Account Service billing reads and address check through the Mock CIS) · Services, nisource-interview-45

- Picked up Services from nisource-interview-9d's handoff. The plan sized at L, not the card's S, so the counsel sat
  (core four plus Security). It changed the plan:
  - the decoder takes this service's own two audiences, so a service token is 403 as the contract says;
  - `ServiceTokens` was added to service-security, the one client-credentials client for every CIS caller,
    with env names CIS_* agreed with Platform and Data;
  - a scoped OpenRequests test, CIS bodies kept out of exceptions and logs, and a fixed service principal on the
    token cache;
  - AC #4 was reworded to the ownership lookup, with the HTTP-level 422 left on NIS-14.
- Shipped: five customer operations, passthrough of CIS shapes, the address check forwarded unparsed, 503 and 403
  problems with fixed text, compose wiring. 38 Account Service tests; 11 guards proven by deletion.
- Found while driving the real chain (NIS-21's realm loaded through the admin API):
  - the relayed 422 showed the CIS's internal `instance` route; it is now stripped;
  - a wrong client secret logged only an exception class; it now logs the token endpoint's status.
- Issues: the `backlog` CLI is not on a non-login shell's PATH (it lives under nvm). Stopping a stale process
  from another worktree was refused by the auto-mode classifier, so the lane's Keycloak was not restarted.

## 2026-12-05 19:31 ET · NIS-44 (portal query defaults: no retry on 4xx, keep shown data when a refetch fails) · UI, nisource-interview-77
- Taken before NIS-11 (request status page) on John's "1. yes": NIS-11's counsel (Architect) found its
  plan would write a second refetch-failure policy on the page, and its 404 would show only after
  about 7 s of retries.
- Shipped: `createQueryClient()`/`shouldRetry` (no 4xx retry, 5xx once), used by main.tsx and by
  the tests' renderApp; QueryPanel keeps data under a "Couldn't refresh" notice when a refetch fails.
  The new Overview test fails with the old `if (query.isError)` check (tried).
- Driving found a bug the first unit test agreed with: `failureCount < 2` retried TWICE (calls at
  +0, +1 s, +3 s), because TanStack passes 0 on the first failure. Fixed to `< 1`, and the test now
  counts real calls through the client (4 of its 12 cases fail on the old line). Driven again: a 404
  summary called once per screen, a network failure on activity retried once (+1.0 s), and both panels
  kept their data under "Couldn't refresh"; Try again cleared the activity notice.
- Issues: a note on NIS-11 carried a guessed time (16:31, written at 19:28); corrected on the card.
  Read `date` before stamping.

## 2026-12-05 19:47 ET · NIS-11 (request status page: live timeline, rejection reason, support reference) · UI, nisource-interview-77
- Plan at 16:20 ET; counsel convened because the plan came out M (the card's header said no). The
  Architect's re-frame, NIS-44 first, went to John: "1. yes". NIS-44 merged as PR #18; this card was
  then rebuilt on QueryPanel, with a not-found option and a self-healing poll.
- Shipped: RequestStatusPage, timeline.ts (the design's "Waiting for confirmation" row derived from
  the contract's four steps), pollInterval, labels derived from REQUEST_STATUS_TEXT, and the full trace
  id as the support reference (Jaeger and Application Insights both need it).
- Driven on MSW with a throwaway Keycloak: in progress; a confirm served mid-page arrived on the
  next poll (+757 ms) and polling stopped; rejected shows the reason once; a 404 shows at once.
- Discovered: RejectDecision free text was already routed (NIS-5 R2-F3 → NIS-17), so nothing new.

## 2026-12-05 15:00 (Sat) — NIS-19 (Payment Processor), Data, nisource-interview-3a
- Plan, an amendment from NIS-21's review of the NIS-7 contract (resume across midnight, file-name bound), then counsel (Investigator plus six seats).
- Counsel changed:
  - a 422 or any 4xx fails the run (stays RUNNING), never quarantines the chunk. Quarantining up to 500 valid payments into a finished run would strand them;
  - run id = v5(name + SHA-256), so a changed file can't be resumed under a RUNNING name (Risk F1, class 3);
  - counts written once at finish; the advisory lock dropped (the CIS key, ON CONFLICT and the guarded finish make two instances safe);
  - exit codes 0 or 1 only; no-file mode drains and exits.
- Swapped the interim token code for service-security's ServiceTokens when NIS-15 merged.
- Driven on the Data lane stack plus keycloak and mock-cis (--profile all services in the same project):
  - PAY-20261204 NEEDS_REVIEW 1842/3, 171306.18; Jordan's balance 0.00; 1,842 ledger rows; 1,842 events on `payments`;
  - re-drop: duplicate run, exit 0; bad header REJECTED; clean file 60/0.
- Guard proofs: 11/11. Shared Docker (4 GB, other lanes' stacks) made one proof run hit setup errors; re-running those plants alone proved them.

## 2026-12-05 16:20 ET · NIS-33 · dev Service Bus Basic namespace (Platform, nisource-interview-6a)
- Plan, then counsel (core four + Operator + Security). It changed: env refuses a non-gitignored target;
  a stub-az test proves no key is printed; queue rules are a module parameter (NIS-17's dead-letter
  reader); CI step in the macOS `tools` job, not a new required check; live check cut to az read-back
  plus one SDK send/receive.
- Found: the Azure CLI was not installed on the Mac. `chmod +x tools/dev/*.sh` flipped two other files'
  modes in the worktree (caught in `git status`, reverted).
- Guard proofs: docs/evidence/NIS-33/guard-proofs.md. mode 600 is two layers (mktemp, then chmod).

## 2026-12-05 20:41 ET · NIS-12 (ops console: Mock CIS work queue, confirm, reject, auto-confirm) · UI, nisource-interview-e2
- Picked up UI from nisource-interview-77. The plan came out L, so counsel was convened (the card's header said no) with the security seat. All five agreed on sending the code's canned text as reasonText, generated from the rejected event's schema, so the portal holds no hand-kept list.
- Risk caught that the planned guard proof could not fail: the guard test is built from the route table, so moving the route moves its test with it. A test pinned to `/ops/work-queue` with a request recorder now proves it. Deleted, it fails 3 tests while the table-driven ones stay green.
- Driven with a throwaway Keycloak (ops user) and a patched fetch for `/me` and a stateful queue. Confirm and reject leave the list; reject sent `{ADDRESS_NOT_SERVICEABLE, "We don't provide gas service at that address."}`; auto-confirm off → Saved.
- Issues: my plan's time stamp was guessed (corrected on the card); the double-click ref proved redundant by deletion and was removed.

## 2026-12-05 21:29 ET · NIS-45 (lanes.md: Services row gets service-security and test-support)
- Platform (nisource-interview-7a, picked up from 6a). Added services/service-security/ and services/test-support/ to the Services row; also services/db-schema-tests/ (NIS-6, Data) to the Data row, found unowned while planning; and the Maven wrapper and .dockerignore to the Services shared clause (counsel: Architect).

## 2026-12-05 21:48 ET · NIS-13 (ops console: payment file runs, quarantined rows, dead-letter tiles) · UI, nisource-interview-e2
- Follow-on to NIS-12. Planned M, so counsel was convened. Seats read the design from a scratch copy, because the Investigator had no artifact tool.
- Counsel's corrections:
  - the contract examples give 2:06 AM, not the design's 2:07;
  - the portal map is the third copy of the six quarantine texts (PaymentReason.java is the second);
  - RUNNING, REJECTED, null and empty states are now named and tested;
  - file fields render as plain text.
- AC #2 test parses payment-file.md with the Java test's row pattern and ties the doc, the API enum and the map together. Swapping in the design's "Amount isn't a number" fails it.
- Driven: an ops sign-in through a throwaway Keycloak, with /me patched, landed on /ops/payment-files (HomeRedirect). The tiles, table and quarantine rows matched the design except for the deviations listed in the PR.
- Slip: an unquoted heredoc ran a backticked word in a card note; fixed, and memory updated.

## 2026-12-05 21:47 ET · NIS-51 (split a Deploy lane off Platform) · Platform, nisource-interview-7a
- John's "yes" (relayed by the Coordinator): Deploy owns infra/, azure.yaml and the deploy workflow; status Deploy after Platform; NIS-25, 26, 28, 34, 27, 30 moved to Deploy in this PR, order kept. Also the nis-pickup lane list (it refused unknown lanes) and ready.sh usage text.
- NIS-45 follow-up (its review round 2 gap): NIS-45 also gave services/messaging/ (NIS-14) to Services and pointed architecture.md §8 at lanes.md.

## 2026-12-05 21:27 ET · NIS-20 (payment-file ingress: SFTP → blob inbox → watcher → archive, and the Azure job's blob source) · Data, nisource-interview-ad
- Picked up Data from nisource-interview-3a. Re-rated the card to counsel yes and flagged, because the scope note added the Azure job's blob read and archive.
- Counsel (all seven): the Investigator found the watcher could not delete files from atmoz's inbox, which is owned by another uid. Risk found the class-3 partial-upload path. Security found a symlink-to-secrets path in a Java landing loop. The Architect proposed rclone serving SFTP onto Azurite. My spike: rclone works, but an aborted put still commits a partial blob. Plan v2 (John: "1. yes 2. yes"): rclone, plus `.part`-then-rename and the FILE_NAME filter.
- Built PaymentPass (the job's logic, unchanged) and InboxRun (fetch, run, archive on 0), plus a watcher mode and BlobConfig with exactly one credential. 62 tests; 4 guards proven by deletion.
- Driven on upd-data: archive, duplicate run, aborted upload ignored, CIS down → LEFT IN INBOX → archived when it is back.
- Found: expect one-line blocks are one literal pattern (60 s stalls). Docker Desktop port forwarding was 5–7 s per round trip under load. rclone's healthcheck log noise.

## 2026-12-05 20:41 ET · NIS-14 (Account Service: service requests API, outbox relay, results consumer, activity feed) · Services, nisource-interview-4c
- Picked up Services from nisource-interview-45. Counsel (L, flagged, plus the security seat) found two gaps before code. /me read roles from two claim paths, and the portal shows the ops console from them (class 2; John: fix here). A decided request could flip on a second, different decision. Both are fixed and tested.
- NIS-19's relay is lifted into a new shared module, services/messaging. The module also holds the quiet producer listener, the dead-letter handler (Spring's default suffix is `.DLT`, ours is `.dlt`) and the tolerant reader. payment-processor switched to it (51/0).
- Found by test: a nested query inside an open result set takes a second pooled connection outside a transaction. Six concurrent same-key replays exhausted the pool of 5, so each waited 30 s and got a 500. The row is now read first.
- Found: the worktrees share ~/.m2, so another branch's `install` replaced this branch's contracts-java and test-support snapshots mid-session. Always test with `-am`.
- The card's "GET list" is not in the ratified contract, so it was not built. The seed row fixes are NIS-37's (Data); this card adds only the SEED switch.

## 2026-12-06 00:09 ET · NIS-17 (Mock CIS: work-queue consumer, confirm and reject, auto-confirm, results publisher, ops read APIs) · Services, nisource-interview-60
- Picked up Services from nisource-interview-4c; it was live, and every claim in its doc checked out. Counsel (core four plus Operator and Security) found five problems before code.
  - Two class-4 leaks: the Postgres driver quotes the failing row; the lookup's exceptions quote its body.
  - A retry classifier that would never match: Spring hands the error handler ListenerExecutionFailedException, so the transient type must be found down the cause chain.
  - A guard proof that proved nothing: deleting the /api matcher falls through to denyAll, still 403.
  - A V2 migration that would collide with NIS-37's.
  John: "1. yes" (the dead-letter summary split into NIS-57), "2. yes" (fix the leaks here; NIS-58 for the other services).
- The order number is derived from the request id (CIS-8 + digits), so there is no migration. A 404 is poison only when it is account-service's own not-found problem type; any other 404, 401, 403, 5xx, timeout or token failure retries forever (1/10/60 s) and never dead-letters.
- DeadLetters now drops the exception message, cause and stack-trace headers from every DLT record, for every consumer.
- Found: ServiceTokens caches the token, so a test of "the token endpoint is down" must first get a 401 from the lookup to evict it.
- Platform agreed the compose lines. Deploy has the Azure env names and minReplicas: 1 for NIS-25.

## 2026-12-06 00:11 ET · NIS-52 (payment-processor: Azure SDK off mixed Netty; blob error codes in logs) · Data, nisource-interview-ad
- A follow-on from NIS-20's review F1 (John: "1. yes"). Excluded azure-core-http-netty from azure-storage-blob and azure-identity, and added azure-core-http-jdk-httpclient 1.3.0. The dependency tree now has no io.netty at all.
- Blob failures log status and error code (BlobInbox.describe), never the message (a URL that can hold a SAS). The new test was proven by planting class-name-only logging.

## 2026-12-06 00:14 ET · NIS-48 (payment processor is a job: drop its gateway health route, direct port, README lines) · Platform, nisource-interview-03
- Picked up Platform from nisource-interview-7a (live handoff). NIS-20 and NIS-14 had both merged, so no compose rebase was needed; compose's job service had already lost its ports line.
- Dropped payment-processor from the gateway health route, with a test that it is now 404. Against the old template that test gets 502, so it bites. Offset 13 in ports.sh is now reserved, never reused (the file's never-renumber rule).
- Found: test-gateway's GATEWAY_TEMPLATES needs every file of the templates dir (api-cors.inc too); missing one, nginx exits and the script shows only "No public port '80/tcp'".
- Gap found at pickup: no card holds "compose creates the Kafka topics" (NIS-19 and NIS-14 both routed it to Platform); asked John.

## 2026-12-06 00:50 ET · NIS-61 (payment-processor: identity and transport failures in a blob fetch) · Data, nisource-interview-ad
- A follow-on from NIS-52's review (John: "1 yes"). fetch now catches every RuntimeException, so transport and identity failures become an IOException and the pass still drains and logs its summary. describe walks the cause chain and gives the status of any HttpResponseException.
- Found with no-network fakes (a failing HttpClient or TokenCredential): the SDK wraps both in a plain RuntimeException, and its own logger prints a credential failure's message. Plant 2 confirmed the exception message is the service's `RequestId` error body, not a URL.

## 2026-12-06 00:06 ET · NIS-38 (portal auth hardening: renew on an expired reload, single-flight renewal, mock worker out of the production build) · UI, nisource-interview-59
- Picked up UI from nisource-interview-e2 (live handoff). Banded S, so no counsel.
- Single-flight renewal sits in the oidc adapter, not the API client: the 401 path and the expired-reload read both go through `renewUser()`, so one refresh-token request serves both.
- `currentUser()` renews an expired user that holds a refresh token instead of reporting signed out.
- The MSW worker moved to `public-dev/`. `vite build` copies no public dir (`publicDir: false`), so dist has no worker (CodeQL #5).
- The notes' items: an R2-1 navigation test (proven by deleting `read.user !== null ||`), StrictMode on signInLanding (code redeemed once), `safeReturnTo` sends `/auth/callback` and `/sign-in` home, gen-api throws on a duplicate example name.
- Found: an unused `mockResolvedValueOnce` leaks into the next test after `vi.clearAllMocks()`, so one deleted guard failed four tests. `mockReset()` in beforeEach keeps each failure on its own guard.
- Found: the chrome-devtools MCP saves screenshots only under the root checkout; move the file into the worktree.
- Review: three rounds, then a fourth on John's word. Each round narrowed one class-4 question (a live token surviving sign-out): a renewal in flight (sign-out awaits it), then the library's timer (now off), then a renewal asked for in the same task (a synchronous latch). Turning the timer off cost the idle tab its 2 h SSO idle limit, so the tab now renews on the library's expiring event, through the shared path.

## 2026-12-06 01:25 ET · NIS-40 (db-schema-tests moves onto test-support's ServiceDatabase; SchemaDatabase deleted) · Data, nisource-interview-10
- Picked up Data from nisource-interview-ad (live handoff). The test-database bootstrap now has one holder. db-schema-tests keeps only its own extras in SchemaFixture: the intruder login, a second bootstrap run, and Flyway as each login. Same 73 tests as main.
- ServiceDatabase (Services agreed on the card): it rethrows the first failure; it has a public runBootstrap(); a later call naming an uncreated extra login throws. A broken bootstrap.sql now reports the psql error in every class, not "role azure_admin already exists".
- Gotcha: `-pl db-schema-tests` without `-am` compiles against the stale test-support jar in ~/.m2 ("cannot find symbol runBootstrap"). Build with `-am`.

## 2026-12-06 01:31 ET · NIS-59 (compose: the data stack posts a payment file; payment-watcher healthcheck) · Platform, nisource-interview-03
- John: "1. yes", with the --wait fix found in NIS-48 folded in. payment-watcher now has a "running" healthcheck (kill -0 1: PID 1 is java), so Compose v5's up --wait accepts it; lane-stack up platform exits 0 again.
- The data profile gains keycloak, mock-cis and payment-watcher: up --wait exit 0, and drop-file.sh posted PAY-20261204.csv (posted=1842 quarantined=3, ARCHIVED). 7 containers, about 1.26 GiB (1287 MiB) measured.
- Drove the data profile under the upd-platform project (my own volumes), not upd-data: the data stack's database is Data's.

## 2026-12-06 01:40 ET · NIS-49 (portal polling and ops-console follow-ups, plus four auth gaps from NIS-38) · UI, nisource-interview-59
- A follow-on from NIS-38 (John: "yes"). The four auth items made the card flagged. At 67 code lines it banded S, so no counsel.
- Auth: renewals time out (10 s), renew() is refresh-token only (no iframe fallback), the pre-expiry renewal is tried once per access token (getUser() re-arms the library's event every second), and sign-in does nothing while signing out.
- Polling: one `isPermanent` (401/403/404) stops both the status page and the ops queue. An open request slows to 30 s after 100 polls.
- Ops: the reject dialog stays open while in flight; the auto-confirm inputs are disabled while saving. guard.test's 50 ms settle became act() plus "no query fetching", with a control that fails if settle does not wait.
- Found: a disabled button drops focus to the body, so Escape never reaches an MUI Dialog in a test. The first deletion proof passed vacuously until the test focused inside the dialog.

## 2026-12-06 01:47 ET · NIS-37 (DB: V2 checks to the API enums; SR-10311 seed conforms; quarantined_row.reason_text dropped) · Data, nisource-interview-10
- One V2 per schema. payment_run: started_at NOT NULL; status_reason exactly when REJECTED and in [BAD_HEADER]; amount_posted numeric(18,2) (a class-3 overflow). account: correlation_id 32 hex; reject code in the enum; a PAYMENT feed row needs file_name. work_item: reason code in the enum; rejection exactly when REJECTED; order number exactly when CONFIRMED.
- Counsel (five seats) added the CIS seed copy of SR-10311, an enum drift test against the openapi, and fixes for the broken and masked tests. It swapped the automated upgrade test for a recorded run. John said yes to dropping reason_text (a value split).
- Found: every refusal test asserted only SQLSTATE, so a new CHECK could mask an old one. assertRefused now names the guard; 15 of 15 deletion plants fail exactly their own test.
- Drove V2 on upd-data after putting main's account-service on it first: V2 applied in all 3 schemas, SR-10311 served with a 32-hex correlationId and meterAccess to a real token, and a quarantining file reached NEEDS_REVIEW.
- A note to every lane at merge: rebuild your stack, and never run a pre-NIS-37 payment-watcher on a volume that has run V2.

## 2026-12-06 11:00 ET · NIS-62 (compose creates the Kafka topics and .dlt topics from topics.json) · Platform, nisource-interview-4b
- Picked up Platform from nisource-interview-03 (live handoff); took NIS-62 first on John's "yes".
- kafka-init: a one-shot on the Kafka image that reads topics.json with Jackson and the AdminClient; creates the six (3 partitions, .dlt retention 7 days), raises a narrower stale topic, fails on a wider one. Broker auto-create off (events.md: nothing is auto-created). account-service, payment-watcher and the payment-processor job wait for it.
- Re-plan mid-build: the Kafka image's JRE cannot run a .java source file (no jdk.compiler), so local/kafka/Dockerfile compiles it in a temurin JDK stage.
- Driven on the platform lane stack: fresh wipe + lane-stack up exit 0 (13 containers, kafka-init Exited 0); second up a no-op; a hand-made 1-partition payments raised to 3; a 4-partition topic fails with the wipe line; a producer to an unknown topic times out and nothing is created.

## 2026-12-06 11:34 ET · NIS-58 (Postgres driver detail off in account-service and payment-processor, plus NIS-17's review follow-ups) · Services, nisource-interview-60
- Taken as a follow-on to NIS-17. `logServerErrorDetail: false` is now set in all three services that have a datasource. Each is proven through the app's own datasource: a test-only CHECK plus a marker; the message names the constraint, never the row. Data agreed to the payment-processor lines.
- NIS-17's review gaps are closed here:
  - the KB now says EX_CAUSE is KEPT. This reverses counsel Risk F1's "exclude EX_CAUSE": the cause class is the only "why" and holds no data;
  - resetStateOnExceptionChange is spring-kafka's default, pinned;
  - the "refused" log line reads per attempt;
  - a requestId outside `^SR-[0-9]{5,}$` is refused before the lookup;
  - the compose comment says the data profile has no lookup target;
  - PaymentRunsTest applies every payment-processor migration (NIS-37's V2 dropped reason_text).

## 2026-12-06 11:44 ET · NIS-43 (payment-file contract wording: the run's business date, the file-name rule, two ops texts) · Data, nisource-interview-01
- Picked up Data from nisource-interview-10 (live handoff); took NIS-43 on John's "yes" to "Wrap up now? The fresh agent takes NIS-43".
- No behaviour change: the processor already pinned the date to started_at and refused bad names before a run. The contract now says so, as outcomes only (exit codes and logs stay in the processor README, which now says a bad name is fixed by renaming, not re-running).
- Texts: "Duplicate payment ID" (an in-file repeat never posted, so "already posted" was false) and "Account ID is malformed or not in billing system". UI agreed and restated on the card; Data edited display.ts and the ops page test.
- Counsel (five seats): the Investigator caught "nothing is read" (both job paths read the bytes first). The Architect added PaymentRunServiceFileNameTest, which ties the processor's FILE_NAME and the event schema to the contract, the rule's home. 7 of 7 deletion plants fail.
- Correction to the NIS-37 entry above: its header says 01:47 ET; that work started at 10:06 ET (board commit d8ae31f). Appended here rather than rewritten (lanes.md: the journal is appended to, never rewritten).

## 2026-12-06 00:08 ET · NIS-25 (Azure infrastructure as code: Bicep and azd, managed identities, budgets) · Deploy, nisource-interview-a4
- First Deploy holder: a new lane, split off Platform by NIS-51. Counsel (all seven seats) caught four problems before any code:
  - The subscription is Pay-As-You-Go with no spending limit, not free trial credit, so I re-asked John on cost.
  - An azd env named `dev` would give `rg-upd-dev`, the fallback's Service Bus, and `azd down` would delete it. The group is now `rg-upd-app-<env>`.
  - Splitting `disableLocalAuth` out of the Service Bus module would have turned SAS off on the dev namespace.
  - The usual Container Apps log wiring reads a workspace key, which CI check 1a rejects.
- John: external ingress for account-service and mock-cis; Postgres passwords in Key Vault; a Services card for Kafka managed-identity sign-in (NIS-60, due Mon noon). All recorded in ADR-009, the one table of how each workload signs in to each Azure resource.
- Built `azure.yaml`, `infra/main.bicep` (subscription scope, subscription budget), `resources.bicep` and the modules (roles, identities, eventhubs, storage, postgres, apps). The Event Hubs hubs and every Send/Receive grant are derived from `contracts/events/topics.json`.
- `infra/tests/test-arm.sh` checks the compiled template. All 23 guards were proven by deletion (`docs/evidence/NIS-25/guard-proofs.out`). `az deployment sub what-if` on the real subscription: 64 creates, 13 Event Hubs grants matching topics.json.
- (12:50 ET) The first provisions landed on the CLI's existing sign-in (john@skymill.com, Pay-As-You-Go), which isn't this project's account; I had not checked whose it was. John set up a Free Trial (nisource@appsincorporated.com, spending limit On). Provisioned there, then deleted the Skymill copy. A resource-group budget outlived its group and needed a REST delete.
- Review: 4 rounds (round 4 on John's word). The payment job's 'keep the deployed image' mechanism drew a finding in rounds 1-3 (reset to the placeholder, a stale flag, the wrong subscription). It is replaced by one azd value, PAYMENT_PROCESSOR_IMAGE, which NIS-28 writes. Guards 31/31 proven.
