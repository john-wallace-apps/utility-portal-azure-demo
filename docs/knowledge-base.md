# Knowledge base

Learnings that will help later: techniques, gotchas, Azure quirks, communication preferences. Add
during implementation; group by topic.

## GitHub

- Code scanning (CodeQL) and branch protection/rulesets are free on public repositories; on a free
  private repository neither is enforced. That is why this repo is public.

## Azure (from planning; verify as you go)

- Event Hubs speaks the Kafka protocol on 9093 (Standard tier and up); producer/consumer APIs only.
- The Service Bus and Event Hubs emulators run in Docker; Service Bus needs SQL Edge and lots of RAM.
- APIM self-hosted gateway needs a Developer or Premium instance; not useful for local dev here.
- Blob SFTP is billed hourly while enabled.

## Azure: Kafka sign-in to Event Hubs (NIS-60)
- **Talk track:** Event Hubs takes Entra sign-in only; no key exists to leak. Each service signs in as its own managed identity and holds Send on one hub (plus Receive and its `.dlt`), so account-service cannot write payments even if its code tried (ADR-009).
- **How:** `com.demoutility.messaging.EntraOAuthBearerLoginCallbackHandler` (services/messaging), named by env. Every Kafka app in Azure sets `KAFKA_BOOTSTRAP_SERVERS=<ns>.servicebus.windows.net:9093`, `AZURE_CLIENT_ID`, and `SPRING_KAFKA_PROPERTIES_SECURITY_PROTOCOL=SASL_SSL`, `..._SASL_MECHANISM=OAUTHBEARER`, `..._SASL_JAAS_CONFIG=org.apache.kafka.common.security.oauthbearer.OAuthBearerLoginModule required;`, `..._SASL_LOGIN_CALLBACK_HANDLER_CLASS=<the class>`. Relaxed binding maps them to `spring.kafka.properties.*`, which reach producer, consumer and admin alike (tested in `EventHubsSignInConfigTest`).
- **Token scope** is `https://<namespace host>/.default`, derived from the one bootstrap host; the handler refuses any protocol but SASL_SSL and any host outside `*.servicebus.windows.net`.
- **Where to look in Azure:** each app logs `Event Hubs sign-in by managed identity: scope …, identity <client id>` at start and `Event Hubs token acquired, expires …` per token. A token failure at start fails the app (consumer construction), so a missing identity is a crash loop, not a silent stall. `/actuator/health` does not cover Kafka.
- **Gotchas:** Kafka resolves bootstrap DNS before it signs in (drive a fake namespace with `-Djdk.net.hosts.file`). An `OAuthBearerToken` as a record would print the token in `toString()`. Never decode the JWT for `principalName()`; Kafka logs it on every refresh. `spring.kafka.listener.auth-exception-retry-interval` keeps a listener retrying while a new role assignment applies.

## Local stack (NIS-2)

- Measured 2026-12-05, `docker stats` of the capped main stack, idle about 1 minute after healthy
  (Docker Desktop then still at 4 GB): keycloak 459 MiB of 700, kafka 249 of 900, mock-cis 72,
  notification-worker 66, payment-processor 60, account-service 59 (each of 320), azurite 35,
  jaeger 21, postgres 15, sftp 10, mailpit 8, gateway 4. Total about 1.06 GB; no OOM kills, no
  restarts. Cold build and start (images pulled, Maven cache cold): about 3.5 minutes. The `data`
  lane stack (then postgres, kafka, azurite) started beside it in about 25 seconds.
- NIS-59, measured 2026-12-06 (Docker 6 GB, 4 CPUs), the `data` profile after posting
  PAY-20261204.csv: keycloak 462 MiB, kafka 356, payment-watcher 168, mock-cis 151, azurite 82,
  postgres 42, sftp 26. Total about 1.26 GiB (1287 MiB) for the 7 containers that post a dropped file.
- **Compose v5 `up --wait` fails on a container with no healthcheck** ("has no healthcheck
  configured"), including `healthcheck: { disable: true }`. A worker with no web server needs a
  check of its own: payment-watcher uses `kill -0 1` (PID 1 is java), which proves RUNNING, not
  posting; a broken config still shows up at `drop-file.sh` (NO OUTCOME), not at `up`.
- Compose interpolates `${VAR:?}` across the whole file, inactive profiles included, so `.env` must
  carry every required variable (the emulator's SQL password too).
- MSW 3 renamed `onUnhandledRequest` to `onUnhandledFrame` (`server.listen({ onUnhandledFrame: 'error' })`).
- Health checks without curl: Keycloak's image has only bash (`/dev/tcp` to the management port
  9000, `/health/ready`); Kafka, Azurite, SFTP have `nc`; Jaeger v2 serves `:13133/status`; Mailpit
  has `/mailpit readyz`.
- apache/kafka writes to `/tmp/kafka-logs` unless `KAFKA_LOG_DIRS` is set: a volume on
  `/var/lib/kafka/data` alone stays empty and topics vanish on recreate (NIS-2 review).
- Topics (NIS-62): the one-shot `kafka-init` creates the six from `contracts/events/topics.json` and
  broker auto-create is OFF, so a producer to an unlisted topic times out ("not present in metadata")
  instead of making a 1-partition topic. A stale volume's narrower topic is raised to 3; a wider one
  fails kafka-init with a `down --wipe` line. Compose v5's `up --wait` accepts a one-shot that exits 0
  (`Exited`, exit 0 overall), and a second `up` re-runs it as a no-op.
- apache/kafka's JRE is jlinked without `jdk.compiler`: `java Foo.java` fails ("Module jdk.compiler not
  in boot Layer"). `--list-modules | grep compiler` matches `java.compiler`, which is not it. Compile in a
  JDK stage against `/opt/kafka/libs` (local/kafka/Dockerfile).
- atmoz/sftp: a named volume on the user's upload dir arrives owned by root; a script in
  `/etc/sftp.d/` runs at start and can `chown` it.
  *Superseded by rclone (NIS-20): the local SFTP server is now `rclone serve sftp` onto Azurite, with no
  volume or chown.*
- Vite reads `.env` from its own root; `envDir: '../..'` points the portal at the repo-root `.env`.
- Compose: values exported in the shell beat `--env-file`; `lane-stack.sh` unsets the stack's
  variables before calling compose.
- Installing a newer JDK on macOS moves the global default (`java_home` picks the newest when
  `JAVA_HOME` is unset). To keep an older default: `export JAVA_HOME=$(/usr/libexec/java_home -v 11)`
  in the shell profile.
- Homebrew's `temurin@21` cask needs sudo (a pkg installer), so an agent cannot install it; John runs
  it. Until then `docker run eclipse-temurin:21-jdk ./mvnw verify` proves the build.

## Tracing and JSON logs (NIS-22)

- The OTel Java agent 2.x defaults to OTLP **http/protobuf**; Jaeger's 4317 is gRPC. Set
  `OTEL_EXPORTER_OTLP_PROTOCOL=grpc` or Jaeger stays empty with no error worth noticing.
- Jaeger v2's query API: `/api/traces/<id>` works, `/api/services` is 404; search is
  `/api/v3/traces?query.service_name=…&query.start_time_min=…&query.start_time_max=…` and
  `/api/v3/services`.
- Turning off `OTEL_INSTRUMENTATION_SPRING_SCHEDULING_ENABLED` is not enough: SQL run outside any span
  becomes a root trace of its own (the relays made about 5 a second each). Run polling under a valid but
  UNSAMPLED parent (`TraceFlags.getDefault()`): the default parent-based sampler drops its spans, and a
  `Scope` on the event's own traceparent still traces the send (OutboxRelay.drain).
- `Span.current()` with only `opentelemetry-api` on the classpath (no agent, as in tests) is a no-op, but
  a remote `SpanContext` made current is still visible: tests can assert which trace a send ran under.
- A Dockerfile `ADD <url>` writes the file 0600: add `--chmod=0644` for a non-root `USER`. Pin it with
  `--checksum=sha256:…` from Maven Central's `.sha256`. Dependabot does not watch it.
- The agent adds 60 to 100 MiB per JVM: account-service 168 -> 270 MiB under a move; the watcher 251 of
  256 on a payment run. Limits now 384m (watcher 320m).
- Spring Boot 3.5 JSON logs need no code: `LOGGING_STRUCTURED_FORMAT_CONSOLE=logstash`; the agent puts
  `trace_id`/`span_id` into the MDC, which that format prints.

## Local gateway and Keycloak (NIS-21)

- **Keycloak realm import resolves `${ENV}` placeholders** (26.8: client secrets, user passwords,
  redirect URIs). So a realm file can hold no secret. Never commit an *export*: it carries the realm's
  private signing key (KeyProvider components) and password hashes as bare base64, which push
  protection does not catch. Hand-write the realm; Keycloak makes fresh keys on import.
- **Keycloak marks its login cookies `Secure`** even over http. Browsers send them to `localhost` (a
  secure context). Python's `http.cookiejar` drops them, so a scripted login needs its own jar. Start
  the login at the issuer's host (KC_HOSTNAME), not 127.0.0.1: cookies are per host.
- **`loginWithEmailAllowed: false` does not stop someone typing an email into the username box.**
  Keycloak's `jboss-logging` listener logs failed logins with the typed username, even with
  `eventsEnabled: false`. Set `eventsListeners: []` to keep sample emails out of the log.
- **The user profile decides who edits an attribute.** `account_id` with `edit: [admin]` makes the
  account REST API silently ignore a user's change (204, value unchanged). A protocol mapper still
  puts it in the token even when the user cannot view it.
- **nginx regex in a quoted `map` string**: a literal `\\` does not survive the config parser. Use
  PCRE hex (`\x5c` backslash, `\x3b` semicolon). With `proxy_pass http://$var:8080` (no URI part)
  the upstream gets the raw request URI, so check `$request_uri` itself for `..`, `%2e`, `%2f`, `;`
  (Tomcat resolves `/api/ops/..;/..;/internal/x` to `/internal/x`).
- **nginx image templates**: `/etc/nginx/templates/*.template` is rendered to `conf.d/` by envsubst at
  start, replacing only variables set in the container's env. Mount templates, not `conf.d`, which
  must stay writable.
- **Proving a gateway route change against the old template** (NIS-48): `GATEWAY_TEMPLATES=<dir>
  tools/dev/test-gateway.sh`, where `<dir>` holds EVERY file of `local/nginx/templates` (the default
  template includes `api-cors.inc`, or nginx fails to start and the script dies at `docker port`
  with only "No public port '80/tcp'", never showing nginx's error).
- **A guard-deletion test that mutates state** (here: a user's attribute) must restore it, or one
  failed run taints every later one.

## Service Bus dev namespace (NIS-33)

- The CI `tools` job (the required check that runs `tools/dev/test-*.sh`) runs on **macos-latest**,
  with bash 3.2 and BSD tools. Test shell scripts with `/bin/bash`. A new CI job is a new required
  check only if the ruleset names it; adding one is a gated ruleset change, so add a step instead.
- `mktemp` always creates mode 0600, so a `.env` written through `mktemp` then `mv` is 0600 without
  `umask`. A guard proof that removes only `chmod 600` passes for that reason.
- The `az` CLI cannot send or receive Service Bus messages; use an SDK or the portal's Service Bus
  Explorer. `az servicebus queue authorization-rule keys list` prints keys: always `--query
  primaryConnectionString -o tsv` into a variable, never to the terminal.
- A Service Bus namespace always has `RootManageSharedAccessKey`; fetch keys by queue rule name only.
  `disableLocalAuth: true` turns all SAS off (the Azure path, managed identity).

## Process

- John: messages follow `.claude/rules/messages-to-john.md`; card ids always with a parenthetical
  summary; questions last, numbered, each with a recommendation.
- Lane tools run by path (`tools/lanes/claude-lane`), never from `~/.local/bin`: those links serve
  Stocker. The roster is `~/.claude-data/utility-portal-azure-demo/` (NIS-1).
- `tools/board/card-lock` takes a kernel flock (`lockf(1)` on an open fd) on `.git/nis-card.flock` in the
  git common dir, so the root checkout and every worktree share it; a busy lock refuses after 30 s
  with exit 75: run it again. A crashed holder frees it by itself (NIS-36); a SIGKILLed card-lock frees it even if its edit is still running, so kill the whole process group, not the wrapper. **Never delete
  `nis-card.flock`, and never run `lockf <it> <cmd>` without `-k`** (the file form deletes the file):
  a flock belongs to the inode, so a deleted lock file lets a second editor in. The old
  `.git/nis-card.lock` is inert since NIS-36.
- NIS-36: a pid-file lock with stale reclaim (shlock plus rename-aside and put back) cannot be made
  safe cheaply: the put-back leaves the path empty, macOS shlock also removes a dead-pid or empty
  lock by itself after about 1 s, and a `ps` liveness check can misread a live holder under load. A
  kernel lock (flock, lockf, fcntl) needs no reclaim at all. `tools/lanes/lanes.py` already locks the
  roster this way. Run the command with the lock fd closed (`9>&-`), or a detached child keeps it.
- `tools/board/ready.sh <Lane>` treats a dependency id with no card file as not Done and names it on
  stderr; empty output means nothing in the lane is unblocked.
- A session started before `.claude/agents/*` landed does not have those agent types; spawning one
  silently becomes general-purpose. Spawn general-purpose with "follow .claude/agents/<name>.md".
- Board commits: `tools/board/board-commit.sh "<message>" <file>` from the root checkout, chained after
  the card edit with `&&`. `PUSHED` means verified on origin; `STOPPED:` means the change is NOT on
  origin (read the reason). Three hand-written confirmation lines failed review in turn because the
  flow went on after a failed step (NIS-1 rounds 1-3); one script with `set -euo pipefail` fixed it.
- GitHub rulesets (NIS-3): a branch ruleset applies to the whole branch; it cannot exempt file paths.
  Layer two rulesets to give rules different bypass lists (history rules with no bypass, merge gate
  with admin bypass). Pin required checks to GitHub Actions with `integration_id: 15368`. `evaluate`
  mode is Enterprise-only. Every agent pushes as the one admin, so a merge gate with admin bypass binds
  Dependabot and outsiders, not agents: the process is their gate (`docs/process/ruleset.md`).
- CI (NIS-3): the process tools run in a `macos-latest` job (BSD lockf, `sed -i ''`, `ps` formats);
  services and portal on ubuntu. Required check names are the job names: renaming one blocks merges.
- CodeQL (NIS-3): `pull_request` runs upload SARIF without `security-events: write`. Push and schedule
  runs need it, and fail with "Resource not accessible by integration" otherwise. To prove that guard,
  use a push run, not a PR. `build-mode: none` for Java still catches `java/sql-injection`.
- APIM import (Microsoft Learn "API import restrictions", 2025-09-26): OpenAPI 3.1 is import-only
  (3.1 constructs ignored or downgraded), 3.0.x gets full fidelity; `security`/`securitySchemes` are
  ignored, extensions dropped, external `$ref` unsupported. Write 3.0.3 and enforce roles by policy.
- OpenAPI 3.0 examples: `$ref` inside an example `value` is literal, not resolved. Share nested
  example data with YAML anchors (`&name` / `*name`, anchor before alias in file order). A nullable
  field needs `type` beside `nullable` (no bare `allOf` + `nullable`), and a nullable enum lists
  `null`. Redocly's `no-invalid-media-type-examples` catches all three.
- Redocly configurable rules: `rule/<name>` with `subject: {type: Operation, property: x-...}` and
  `assertions: {defined: true, enum: [...]}` makes a custom field mandatory on every operation.

## Portal: proving a redirect guard by deletion (NIS-8)
- Two overlapping checks (a prefix test and a same-origin test) can't each be proven by deleting it:
  either one alone still passes the suite. Keep the one that is authoritative (`new URL(v, origin)`
  plus an origin comparison; WHATWG treats `\` as `/`, so `/\host` is caught) and test it with
  path-carrying values like `//evil.example/overview`. A bare `//evil.example` passes even without
  the check, because the function returns only a path (`/`).

## Portal: TanStack Query cache across users (NIS-8)
- `queryClient.clear()` empties the cache, but a component already mounted keeps rendering the data it
  holds. To make sure user B never sees user A's data without a page reload, use `resetQueries()`, which
  resets every query to its initial state and refetches the active ones. `clear()` is fine just before a
  full-page redirect (sign-out).

## Portal: OIDC callback races (NIS-8)
- A session hook that reads the stored user on /auth/callback sees "signed out", because the token
  exchange is still in flight. If the route guard trusts that reading after the navigation to the
  return path, it redirects to /sign-in. Treat a "signed out" reading as valid only for the path it was
  taken on, and decide that during render, not in an effect: a child `<Navigate>`'s effect runs before
  the parent's.
- A test only catches this if the fake `completeSignIn` takes time (a 30 ms delay). With an instant fake,
  the race never happens.
- JSON Schema 2020-12 in Java (NIS-5): networknt json-schema-validator 1.5.x. Give each schema an
  `$id` under one prefix (`https://demoutility.example/events/`) and map it with
  `schemaMappers(m -> m.mapPrefix(prefix, "classpath:contracts/events/"))`; relative `$ref`s then
  resolve offline. Turn on `formatAssertionsEnabled` for `date`/`date-time`. A sibling
  `additionalProperties: false` ignores properties declared inside `allOf`/`if-then`, so keep every
  property in the object's own `properties`.
- Files outside the Docker build context (repo-root `contracts/`) can be Maven TEST resources: a
  missing `testResource` directory is skipped, so the image build (`-DskipTests package`) still works.
- Deterministic event ids: UUID v5 (SHA-1 of namespace bytes + name). Java has no built-in v5; Python's
  `uuid.uuid5` gives the same value, a cheap second implementation to pin fixtures with.
## Data: schema, seed and sample files (NIS-6, NIS-7)
- Postgres 16 roles (NIS-6): a CREATEROLE non-superuser (Azure Flexible Server's admin) can only
  `CREATE SCHEMA … AUTHORIZATION r` after it can `SET ROLE r`. Grant it `WITH SET TRUE, INHERIT FALSE`
  so it creates the schema without gaining r's table rights. PG 16 already denies CREATE on `public`,
  but PUBLIC still has CONNECT and TEMP on the database; revoke those. `ALTER ROLE r SET search_path = s`
  puts each login in its own schema.
- Flyway (NIS-6): a versioned seed numbered above the schema (`V1000__seed`) makes every later
  `V2__` fail validation ("resolved migration not applied"). Use an idempotent repeatable `R__seed.sql`
  in a separate location that env switches on. Flyway's `schemas` puts its history table in that
  schema, so a broad `GRANT SELECT ON ALL TABLES` there also exposes it.
- Postgres image (NIS-6): `/docker-entrypoint-initdb.d` runs only on an empty data volume. An existing
  volume never picks up new init scripts; remove the volume once.

- Sample data (NIS-7): a generated sample that names seeded rows keeps its copies honest with a test
  that checks the committed files against the seeded database, not with a second hand-typed list.
  Read expected counts from the OpenAPI example when one exists, so the mock and the live run cannot
  disagree. A deterministic generator needs a fixed-seed PRNG (mulberry32) and an exact total
  spread a cent at a time. A unique `file_name` means a demo file can be dropped once per database:
  plan the rehearsal reset.
- Evidence scripts (NIS-7): a guard-proof script must name the assertion that has to fail. "Any test
  error" counts a container crash as a proven guard (review round 1 caught exactly that).
- Seams (NIS-7): read the other side's validator, not just its schema. The CIS batch's Money is
  `^-?\d+\.\d{2}$` and it 422s the WHOLE batch on one bad row, so anything the file allows but the
  CIS refuses must be decided (or normalised) before sending.

- Payment job (NIS-19): make a resumable batch job deterministic before making it fast. Pin the
  business date to the run's start, key the run by name + content hash, write counts once at finish,
  and treat every row outcome already recorded as final. Then a crash anywhere is just "run it again".
- Guard proofs (NIS-19): run each plant's NAMED test method alone (`-Dtest=Class#method`); a whole
  class mixes in sibling errors. On a shared 4 GB Docker, re-run setup errors on their own rather than
  counting them.
- zsh does not word-split a command held in a variable (`$DC up` is "command not found", exit 127).
  Use bash -c, or an array.
- **A refusal test must name the guard it expects (NIS-37).** SQLSTATE 23514 is every CHECK, so once a
  table has several checks, a row built to break one can be refused by another and the test still
  passes; deleting its own guard then proves nothing. `SchemaFixture.assertRefused(login, sql, state,
  guard)` compares the constraint (or, for NOT NULL, the column) from PSQLException's
  ServerErrorMessage. Inline V1 checks are auto-named `<table>_<column>_check`; UNIQUE is `_key`, FK `_fkey`.
- **Flyway runs every versioned migration before any repeatable one.** A `V2__` that adds a CHECK an
  old seed value breaks must repair that row itself (NIS-37: `md5(correlation_id)`); the changed
  `R__seed.sql` re-runs only afterwards. Seed rows the fix corrects use `ON CONFLICT (<key>) DO UPDATE`
  of just those columns, or a database seeded earlier keeps the old values.
- To drive an upgrade, put the OLD images on the lane volume first (from the root checkout at main,
  `--env-file <worktree>/.env`: the root has no .env), then `up --build` the branch.

## Portal: tests and driving (NIS-10)

- **Local Node must be 22.15 or later.** Undici (via MSW and jsdom) calls `zlib.createZstdDecompress`, so
  vitest fails to start on Node 22.12 ("Cannot read properties of undefined (reading 'bind')"). CI reads
  `.nvmrc` (22, the latest). Locally: `nvm install 22`, or prefix `PATH` with its bin directory.
- **Testing a double-click guard:** `fireEvent.click` twice re-renders between the clicks, so a
  `disabled` button alone passes the test even with the in-flight ref deleted. Put both
  `button.click()` calls inside ONE `act()`: React does not re-render between them, so only the ref
  can stop the second.
- **Driving a date input with chrome-devtools `fill`:** the DOM value changes but React's onChange
  does not fire, so the next render clears it. Click the month segment and type `MMDDYYYY` instead.
  Playwright's `fill` on `type=date` does fire it (NIS-23).
- **The generated `respondWith`** serves a fixed example and records nothing. To count calls or read
  a header (Idempotency-Key), add your own `http.post(`${API_BASE}/...`)` handler in the test.
- **MUI 9** has no `fontWeight` prop on `Typography`; use `sx={{ fontWeight: 500 }}`.
## Portal: account screens (NIS-9)

- **Times show in America/New_York, not the viewer's zone** (John, 2026-12-05, "1. fixed Eastern
  time"): a deliberate change to NIS-4's "browser's time zone". It agrees with Payment.postedOn (a New
  York business day) and keeps tests stable on a UTC runner. The formatters are in
  `apps/portal/src/format/display.ts`. Calendar days (`format: date`) are formatted at UTC midnight in
  UTC, so they never shift.
- **Money is the contract's decimal string end to end**: `formatMoney` groups the string; nothing
  calls `Number()` on an amount. Compare a balance with `nothingOwed()`, never `< 0`.
- **One source per displayed fact:** Billing's CURRENT BILL and LAST PAYMENT come from
  `/account/summary`, like Overview's, so the balance agrees on both screens after the nightly file
  posts a payment. The newest statement supplies only its month label (counsel, NIS-9).
- **A worktree made before a merge keeps its old `.env`:** after `git merge origin/main`, compare
  `.env` with `.env.example`. A missing `VITE_*` key shows the portal's "isn't configured" page.
- **The real realm on the ui stack:** the ui profile runs no Keycloak. NIS-21's realm runs in a
  throwaway container on 127.0.0.1:17101 with `KC_HOSTNAME=http://ui.localhost:17101` and
  `PORTAL_ORIGIN=http://ui.localhost:5184` (the compose service's other variables at their local-only
  defaults), mounted from `local/keycloak`. Count a client's sessions with `kcadm.sh get
  clients/<id>/user-sessions` to prove a sign-out.

## Portal: query defaults (NIS-44)

- **Retry policy lives in `apps/portal/src/api/queryClient.ts`**: a 4xx `ApiError` is never retried,
  a 5xx or network failure once. A bare `new QueryClient()` retries 3 times with backoff, so a 404
  took about 7 s to show and a 401 called `signIn` again on each retry. A query that needs something
  else sets its own `retry` (the `/me` query sets `false`).
- **TanStack's `retry(failureCount, error)` gets 0 on the first failure** (query-core `retryer.js`
  asks, then increments). So `failureCount < 1` is one retry. A unit test that calls the function
  with the count you assume proves nothing; count real queryFn calls through a `QueryObserver` on the
  real client (`queryClient.test.ts`). Found by driving: the gaps between calls were 1 s and 2 s.
- **TanStack v5 keeps `data` when a refetch fails, and sets `isError` anyway.** Check
  `isError && data === undefined` for an error state; with data, show it under a notice.
  `QueryPanel` does this; a screen that checks `isError` itself (the wizard's DetailsStep) does not.
- **Tests build on the production client** (`renderApp` calls `createQueryClient()` and turns retries
  off), so every other default is the one production runs.

## Portal: request status page (NIS-11)

- **Polling is `refetchInterval` as a function** (`pollInterval` in `apps/portal/src/requests/queries.ts`):
  it stops at a final status and on an error with nothing shown, and keeps going while a request
  is on screen, so a failed poll heals itself under QueryPanel's refresh notice.
- **Testing a poll on real timers:** an MSW handler that answers with the next body on each call,
  `findByText(..., { timeout: 5000 })` for the step, then wait one more interval and assert that the
  call count did not move. No fake timers (TanStack, MSW and fake timers fight).
- **Driving the timeline live on MSW:** patch `window.fetch` in the page to serve the next status for
  the request's URL; the page's own poll picks it up within 3 s. `history.pushState` plus a
  `popstate` event changes route without a reload, so the patch survives.
- **The generated contract examples are `as const`** (read-only tuples), so typing one as
  `ServiceRequest` needs `as unknown as ServiceRequest`.

## Portal: ops work queue (NIS-12)

- **A table-driven guard test cannot prove its own guard.** `guard.test.tsx` builds its route lists from
  `sections`, so a route moved out of the ops section moves its tests too and they stay green. Pin a
  sensitive screen's path literally, and assert that no `/ops/` request is sent (every ops mock answers
  200, so only a recorder sees a leak): `server.events.on('request:start', …)`. Let a screen's requests
  start inside its own test (await a short settle), or they land in the next test's recorder.
- **The customer nav also says "Service requests"** (to `/requests/new`): check link targets, not labels.
- **Reject reason texts are generated** (`api/generated/rejectReasons.ts`) from the rejected event's
  `properties.data.allOf`. gen-api fails the build if a code lacks a text, has two, uses a text outside
  the event's enum, or the event's codes differ from the API's `RejectReasonCode`.
- **The ops sign-in on MSW shows not-authorised**: the `getMe` mock answers `customer`. To drive an ops
  screen, patch `fetch` for `/api/me` with the contract's `opsAdmin` example (navigate with an
  initScript), or sign in and see the guard refuse.
- **TanStack's `isPending` disables a button in time for a double click** (userEvent and real clicks); a
  separate in-flight ref added nothing, proven by deleting it.
- **MUI 9:** `TextField` takes `slotProps={{ htmlInput: … }}`, not `inputProps`; `Stack` takes
  `justifyContent` only through `sx`.

## Portal: ops payment file runs (NIS-13)

- **Quarantine reason texts have three holders:** payment-file.md, `PaymentReason.java`, and
  `QUARANTINE_REASON_TEXT` in display.ts. Both copies are tested against the doc's table with the same row
  pattern (`` ^\| QUARANTINED \| `CODE` \| text \|$ ``). A wording change edits all three, or a test fails.
- **Intl truncates seconds:** 07:06:43Z formats as "2:06 AM" Eastern. The design's 2:07 rounded.
- **Bank-file fields are attacker-controlled** (account id, raw amount, file name): render them as React
  text only, and show `amountRaw` raw in mono, so "12O.50" is visibly wrong.
- **The pinned guard tests are now `OPS_SCREENS`** in guard.test.tsx: one literal entry per ops screen
  (path, heading, first request, a value from its example). A new ops route must be added there, or the
  table-driven heading test fails with "add <path> to OPS_SCREENS".
- **The design artifact is unreadable to subagents:** copy an artboard to the scratchpad with
  `read_file paths` and give them the path.

## Services: JWT guards and their proofs (NIS-16)

- **A deletion proof can pass with the guard deleted.** Each guard's test must use a token that passes EVERY other guard: aud `account-api` + role `cis.internal` proves the /internal audience check; aud `cis-internal` with no role proves the role check. A user token fails both, so it proves neither.
- **A blanket `denyAll` makes a per-path audience check unprovable.** Give the path its real rule, and test a valid token on a path with no endpoint: it gets 404 when it passes security, 403 when refused.
- **Test the production decoder.** `test-support`'s `TestIdp` serves a JWKS over the JDK HttpServer. Point `JWT_JWK_SET_URI` at it, so a lost issuer or audience validator fails a test.
- **Keycloak client-credentials tokens carry `aud: [<mapped audience>, "account"]`** and the realm's default roles. The audience rule is "contains", never "equals".
- **Jackson's `HttpMessageNotReadableException` messages quote the input.** Never build a problem `detail` or a log line from them. `ProblemAdvice` maps the JSON path to a pointer and logs only the cause's class.
- **Postgres checks the primary key before a foreign key on INSERT**, so a duplicate id with a missing parent raises 23505 on the key (tested in mock-cis).
- **After a constraint violation inside a transaction, Postgres refuses further statements.** The batch's rows are single autocommitted INSERTs, so the follow-up read of the original is a fresh statement.
- **Running a service on the host:** use JDK 21 (`/usr/libexec/java_home -v 21`); the default `java` may be older. Host startup against a lane stack's Postgres measured 208 s (Flyway 55 s) on 2026-12-05.

## Services: calling another service (NIS-15)

- **Use `ServiceTokens.clientCredentials(...)` from service-security for every /internal call.** It fixes the token
  cache's principal to the service; the default `OAuth2ClientHttpRequestInterceptor` keys it by the user in the
  security context (one token per customer). Its failure handler drops the cached token on a 401/403, so the next
  call fetches a fresh one.
- **Read a downstream response with `RestClient...exchange(...)`, not `retrieve()`.** The default status handler's
  exceptions carry the response BODY in their message, which a log line or a problem detail would then leak.
- **Spring's token client reports a token endpoint 401 as `invalid_token_response`,** with the real status in a
  `HttpClientErrorException` two causes down. Log that status (walk the chain), never the message (it quotes the
  body). The configured `OAuth2ErrorResponseErrorHandler` did not run in Spring Security 6.5.11's
  `RestClientClientCredentialsTokenResponseClient`.
- **A relayed problem+json keeps the downstream's `instance`,** which names an internal route. Strip it.
- **A guard behind a second fail-closed check cannot be proven on a real endpoint.** Probe it on a path with no
  endpoint: refused is 403, passed is 404 (the account-claim guard in SecurityConfig vs `CurrentAccount.of`).
- **The lane stack's Keycloak keeps the realm it started with** (no volume, imported only at container start).
  To drive against a newer realm without a restart, POST the realm file through the admin API with the
  placeholders substituted (never committed), and delete it afterwards. Check the worktree's `.env` has every key
  first: a worktree bootstrapped before a key existed silently substitutes an empty secret.

## Data: payment file ingress (NIS-20)

- **An aborted SFTP upload commits a partial blob under its final name.** This holds for rclone's
  `serve sftp` (measured: a killed client left 32 KB of 116 KB), and an upload closed early is all
  committed. Guard: upload as `.NAME.part`, rename when complete, and have the processor take only
  `PAY-YYYYMMDD.csv` names. NIS-29's Event Grid filter needs the same name rule.
- **The file-name rule's home is payment-file.md "The name rule" (NIS-43).** Its copies (the processor's
  `FILE_NAME`, the payment.posted.v1 schema) are held to it by `PaymentRunServiceFileNameTest`;
  `drop-file.sh` and NIS-29's Event Grid filter are not tested against it, so change them by hand with it.
- **A contract states outcomes, not mechanisms.** Exit codes and logging live in the component's README;
  the contract says what ops and the ledger see. NIS-43's counsel caught "nothing is read" for a bad
  name: both job paths read the bytes before the name check. Promise only what the code does.
- **expect: a one-line `expect { pat {} timeout {exit 1} }` is ONE literal pattern.** A single braced
  argument is read as a pattern list only if it spans lines. Each step then silently waits out its
  timeout, and the failure branches never run. Write multi-line blocks.
- macOS has no `sshpass`, and its curl has no sftp. `/usr/bin/expect`, with the password passed through
  the environment (`$env(X)`), drives `sftp` without putting it on a command line.
- A `nc -z` healthcheck on an SSH server is a half-open login that rclone logs at ERROR every probe. Use
  `start_interval: 2s` with a long `interval`.
- Docker Desktop port forwarding on this Mac can add seconds per round trip under load (5–7 s first byte
  on every forwarded port, 2026-12-05), while inside the network the reply is instant. Time it from inside
  (`docker exec … nc <svc> <port>`) before blaming the service.
- Azure SDK: pin `azure-storage-blob`/`azure-identity` at the azure-sdk-bom's versions rather than importing
  the BOM, so Boot keeps managing Jackson, Netty and Reactor. `BlobServiceClientBuilder` logs "Invalid
  connection string." at ERROR (without the value) before throwing.
  *Corrected (NIS-52): Boot does NOT keep Netty consistent. azure-core-http-netty 1.17.0 is built on Netty
  4.2 and pulls 4.2 jars (netty-codec-base, http3, QUIC) beside Boot's 4.1 pins; the SDK warns
  "azure-netty-version … mismatch" at startup. Exclude azure-core-http-netty and use
  azure-core-http-jdk-httpclient (java.net.http): no Netty in the image.*
- Log a storage failure as `BlobStorageException status=<n> code=<ErrorCode>` (BlobInbox.describe), never
  the exception's message: it quotes the request URL, which can carry a SAS token (NIS-52).
  *Corrected (NIS-61): the message carries the service's raw error response (`RequestId:…`, time,
  detail), not the URL; still never logged. The SDK wraps transport and identity failures in a plain
  RuntimeException (`RuntimeException <- IOException`, `<- ClientAuthenticationException`), so describe
  walks the cause chain. On a token failure the SDK's own logger (com.azure.*) prints the credential's
  message itself; that is outside our code.*


## Services: the Mock CIS work queue (NIS-17)

- **Retry-forever vs dead-letter in Spring Kafka.** `DefaultErrorHandler.setBackOffFunction((record, e) -> …)` receives the ROOT cause (spring-kafka 3.3.16's FailedRecordTracker calls `ErrorHandlingUtils.findRootCause` first); `DeadLetters.causedBy` walks the chain anyway, which is harmless. A BackOff whose `nextBackOff` never returns STOP is never recovered to the DLT. `resetStateOnExceptionChange` is already true by default in 3.x: a record that turns from "dependency down" to "poison" gets its 3 attempts. DeadLetters sets it explicitly to pin that, and its test fails if the flag is flipped to false (deleting the line proves nothing) (corrected by NIS-58).
- **DLT headers leak.** `DeadLetterPublishingRecoverer` copies the exception message and stack trace into `kafka_dlt-exception-message` and `-stacktrace` by default; a message can quote customer data. `excludeHeader(EX_MSG, EX_STACKTRACE)` drops those two and KEEPS `kafka_dlt-exception-fqcn` (Spring's listener wrapper) and `kafka_dlt-exception-cause-fqcn` (the root cause's class name, e.g. Refused): the cause class is the only header that says why, and a class name holds no data (corrected by NIS-58; NIS-17 round 1 F1).
- **Postgres quotes rows.** PgJDBC's `logServerErrorDetail` (default true) puts "Failing row contains (…)" into SQLException messages. Turn it off per datasource: `spring.datasource.hikari.data-source-properties.logServerErrorDetail: false`. Set in mock-cis (NIS-17), account-service and payment-processor (NIS-58). Each is proven with a test-only CHECK and a marker, inserted through the app's own datasource.
- **A misrouted URL is a 404 too.** Telling account-service's own not-found from a proxy's 404 needs the body: `application/problem+json` with type `https://demoutility.example/problems/not-found`. Anything else waits instead of dead-lettering.
- **Proving an authorization guard.** With `.anyRequest().denyAll()` behind the matchers, deleting a matcher still answers 403. Prove the guard by WEAKENING it (drop the role half of AudienceAndRole) and watching the ops-admin-only tests fail.
- **Cached service tokens in tests.** ServiceTokens caches the client-credentials token; a 401 evicts it, a 403 does not (NIS-47). To exercise a failing token endpoint, answer the lookup with 401 first.

## Services: service requests, outbox and consumers (NIS-14)
- **Shared Kafka plumbing is `services/messaging`**: `OutboxRelay` (with an optional `Published` hook run in the
  publish transaction; a hook must be idempotent, because a failed batch rolls back and re-sends rows the broker
  already acked), `QuietProducerListener` (register it as a bean; Spring's default logs the key and payload on a
  failed send), `DeadLetters.errorHandler` (3 attempts, then `Topics.deadLetter`; Spring's own default suffix is
  `.DLT`, which no topic exists for), `TolerantReader.mapper()`. Never copy them into a service.
- **A query nested in an open ResultSet takes a second pooled connection** when no transaction binds one. Under
  concurrency (Hikari pool 5) that deadlocks for the 30 s connection timeout and answers 500. Read the row into
  a record first, then run the next query.
- **Worktrees share `~/.m2`**: another worktree's `mvn install` replaces your SNAPSHOT of a sibling module.
  `cannot find symbol` for a class you just added there is this. Build and test with `-pl <module> -am`.
- **Spring fills `instance` in a ProblemDetail** with the request path when it is null, so two 404s for
  different paths differ by `instance` only. Compare problems without it.
- **Idempotency compares canonical bodies**: the validator rebuilds the body from the contract's fields (no
  defaults applied) and compares JSON trees. Postgres `jsonb` reorders keys, so never compare stored text.
- **Decided stays decided**: confirmed and rejected event ids differ (type + requestId), so processed_event
  alone lets a CONFIRMED be followed by a REJECTED. The decision UPDATE is guarded by "status still open" and
  the account.
- Proving a guard on `/internal/**` by deleting its matcher proves nothing: the request falls through to
  `denyAll` and is still 403. Weaken the matcher to `authenticated()` instead.
- **`vi.clearAllMocks()` keeps `mockResolvedValueOnce` queues**: a once-value the code under test never consumed
  is served to the NEXT test. To prove a guard by deletion cleanly, `mockReset().mockImplementation(<default>)`
  in beforeEach (NIS-38).
- **oidc-client-ts does not dedupe `signinSilent()`**: two concurrent calls make two refresh-token requests,
  which a provider with refresh-token rotation can punish. The portal's adapter shares one in-flight promise
  (`renewUser()` in `oidcClient.ts`). The library's `automaticSilentRenew` timer is OFF: it renewed outside that
  path, so sign-out could not wait for it (NIS-38 review round 2). The `accessTokenExpiring` event still fires
  with the timer off (`getUser()` loads it), so the adapter renews on it through `renewUser()`, which keeps an idle
  tab's session alive. Sign-out sets a latch synchronously before its first await, so a renewal asked for in the
  same task never starts.
- **Library-level races need a real-library test**: a mocked UserManager cannot show that `_useRefreshToken`
  calls `storeUser` after `removeUser`. The NIS-38 reviewer proved the sign-out races against real
  oidc-client-ts, with MSW serving the token endpoint, in a scratch test.
- **Dev-only static files in Vite**: `publicDir: command === 'build' ? false : 'public-dev'` serves them in
  dev and copies nothing into dist. The MSW worker lives there (NIS-38).
- **chrome-devtools MCP screenshots** save only under the root checkout (its workspace root); write there,
  then `mv` into the worktree's `docs/evidence/` (NIS-38).
- **Escape in an MUI Dialog test needs focus inside the dialog**: MUI listens for keydown on the modal, not the
  document. When the clicked button becomes disabled, focus drops to the body, and `{Escape}` reaches nothing,
  so a deletion proof passes vacuously. Focus an element in the dialog first (NIS-49).
- **A "no request was sent" check needs a positive settle**: `await act(async () => {})` flushes the effects
  where queries start, then wait for `queryClient.isFetching() === 0`. Pair it with a control that a screen
  which DOES fetch is seen by the same settle (guard.test.tsx, NIS-49).
