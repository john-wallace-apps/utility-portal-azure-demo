# utility-portal-azure-demo

A thin, working slice of a utility customer self-service platform on Azure: a React + MUI portal, Java
Spring Boot services, event-driven integration with a (mock) legacy billing system, and a nightly
SFTP payment-file pipeline. Built in four days as interview prep. **"Demo Utility Co." is invented;
all data is sample data.**

- What and why: [`docs/product/prd.md`](docs/product/prd.md)
- How: [`docs/architecture/architecture.md`](docs/architecture/architecture.md) and the
  [ADRs](docs/adrs/README.md)
- Starting work on it: [`docs/implementation-handoff.md`](docs/implementation-handoff.md)

## Run it locally

### Prerequisites

- **Docker Desktop with 6 GB and 4 CPUs** (Settings → Resources). The stack is capped to fit: every container has
  a `mem_limit` and every JVM a capped heap (the four services `-Xmx192m -XX:+UseSerialGC`, Kafka
  512m, Keycloak 384m). Measured use is in `docs/knowledge-base.md` ("Local stack"); the limit is
  raised only on evidence (an out-of-memory kill or swapping).
- **JDK 21**, for this repo only: `brew install --cask temurin@21`. Your global Java default is not
  changed: `tools/dev/mvn` selects JDK 21 for each run and uses the committed Maven wrapper, so Maven
  itself needs no install. The parent pom refuses any other JDK with a message saying so.
- **Node 20.19+ or 22.12+** for the portal.

### The main stack

```bash
tools/dev/bootstrap-worktree.sh        # .env from .env.example, portal packages, Maven cache
docker compose up -d --build --wait    # every container, healthy (COMPOSE_PROFILES=all in .env)
npm --prefix apps/portal run dev       # the portal on http://localhost:5183/
tools/dev/mvn verify                   # the services' build and tests
npm --prefix apps/portal test          # the portal's tests
```

Health through the gateway: `curl http://localhost:17000/account-service/actuator/health` (also
`mock-cis`, `notification-worker`; the payment processor is a job with no web server). Stop with
`docker compose down` (`-v` also deletes the data).
Run bare `docker compose` only in the root checkout: a worktree's `.env` also names `upd-main`, so
in a worktree use `tools/dev/lane-stack.sh` instead.

### Lane stacks

Each lane runs its own copy of the stack, so lanes never share a database, topics or cookies:

```bash
tools/dev/lane-stack.sh up <lane>      # ui | services | data | platform (also: main)
tools/dev/lane-stack.sh status <lane>
tools/dev/lane-stack.sh down <lane> [--wipe]
tools/dev/lane-stack.sh env <lane>     # the lane's ports, to run a service from the host
```

A lane stack is the same `docker-compose.yml` under its own compose project (`upd-<lane>`), on its
own port block and hostname (`http://<lane>.localhost:<port>`; cookies are per host). No container
has a fixed `container_name`. `up` refuses if any port in the block is taken, and names what holds
it. Run it from the lane's own worktree: it builds and serves that checkout. The `data` stack is
the smallest that posts a dropped payment file (sftp, keycloak, mock-cis, payment-watcher on top of
postgres, kafka, azurite; `tools/dev/drop-file.sh`).

**Profiles** (what each stack starts):

| Profile | Containers |
|---|---|
| `ui` | none (the portal uses MSW); `lane-stack.sh up ui` runs only the portal |
| `data` | postgres, kafka, azurite, sftp (rclone onto Azurite), keycloak, mock-cis, payment-watcher: posts a dropped payment file (about 1.3 GiB) |
| `services` | postgres, kafka, keycloak |
| `platform`, `all` (main) | everything: also sftp, mailpit, jaeger, the gateway and the four services |
| `servicebus-emulator` | the Service Bus emulator and its SQL Server; off by default, it needs 8 GB+ on its own |

**Service Bus.** Locally the Notification Worker uses a real Azure Service Bus Basic namespace (NIS-33):
its queue-scoped connection strings go in `.env` (`SERVICEBUS_SEND_CONNECTION`,
`SERVICEBUS_LISTEN_CONNECTION`), never in a commit. The emulator profile stays for anyone with the
memory to spare. The namespace is `infra/dev-servicebus.bicep` (resource group `rg-upd-dev`, eastus2),
built on `infra/modules/servicebus.bicep`, the one home of the `email-outbound` queue's settings (NIS-25
reuses it in Azure). Basic bills per operation (about $0.05 per million), with no hourly charge.

- **Once:** `brew install azure-cli`, `az login`, and `AZURE_SUBSCRIPTION_ID=<id>` in `.env`
  (`az account list -o table`). Every command prints the subscription it uses first. A first deploy
  that fails with `MissingSubscriptionRegistration`: `az provider register -n Microsoft.ServiceBus`.
- **Create** (costs money: John's word first): `tools/dev/servicebus-dev.sh up`.
- **Configure:** `tools/dev/servicebus-dev.sh env [path/to/.env]` writes both connection strings into
  that `.env` (default: this checkout's; it refuses a file git does not ignore) and prints no key. Run
  it once in each worktree that runs the worker. Check a line is there with `grep -c`, never by reading it.
- **Check:** `tools/dev/servicebus-dev.sh show` reads back the tier, TLS, queue settings, counts and
  rule names (no keys).
- **One worker at a time** on the queue: two stacks with the `listen` string compete for messages.
- **Before a rehearsal:** messages live one hour, then dead-letter; `show` gives the dead-letter count.
  Empty it in the Azure portal's Service Bus Explorer (queue `email-outbound`, dead-letter sub-queue).
- **A leaked key** (in a commit, a log, a transcript): rotate first, then rewrite `.env`:
  `az servicebus queue authorization-rule keys renew -g rg-upd-dev --namespace-name <name>
  --queue-name email-outbound -n send --key PrimaryKey --query keyName -o tsv` (and `-n listen`), then
  `servicebus-dev.sh env`. Removing the commit does not un-leak it; the repo is public.
- **Delete** after 2026-12-09, not before (the tunnel fallback, ADR-006, uses it): `tools/dev/servicebus-dev.sh
  down`. It refuses a group without the tag `purpose=upd-dev-delete-after-2026-12-09` and waits until
  the group is gone.

**Port map** (the one home is `tools/dev/ports.sh`; this table and `.env.example` are copies, and
`tools/dev/test-ports.sh` checks `.env.example`). Stack N: main 0, ui 1, services 2, data 3,
platform 4.

| What | Port |
|---|---|
| portal | 5183 + N (main 5183) |
| gateway, keycloak, mailpit UI, jaeger UI | 17N00, 17N01, 17N02, 17N03 |
| account-service, mock-cis, notification-worker (direct) | 17N10 to 17N12 (17N13 reserved) |
| postgres, kafka, azurite blob, sftp, mailpit SMTP | 17N20 to 17N24 |
| Service Bus emulator, OTLP gRPC, OTLP HTTP | 17N25 to 17N27 |

All ports bind to 127.0.0.1 only. The blocks avoid the other projects on this machine (Stocker,
Shoebox, this board on 9505 and the debug Chrome on 9515).

### Drop a payment file (NIS-20)

The bank's nightly file goes in over SFTP, lands in the `payments-inbox` blob container, and the
`payment-watcher` (profile `all`) runs it and moves it to `payments-archive`. The same path the Azure job takes.

```bash
tools/dev/drop-file.sh local/sample-files/PAY-20261204.csv              # the main stack
tools/dev/drop-file.sh --stack platform local/sample-files/PAY-20261204.csv
```

It prints `ARCHIVED <name>` (the run finished, or the file was a duplicate run), `LEFT IN INBOX <name>`
(work left undone, such as the CIS being down: the watcher retries it every 2 s), or `NO OUTCOME`.
It refuses a name that is not `PAY-YYYYMMDD.csv`. A file name that has already finished is a duplicate run
by contract: it is archived without being sent again, so a fresh demo needs a fresh date or a fresh
database (`lane-stack.sh down <stack> --wipe`). Locally the SFTP server is rclone writing straight to
Azurite, standing in for Azure Blob SFTP. Details: `services/payment-processor/README.md`.

### Debug Chrome and the chrome-devtools MCP

`tools/dev/chrome-debug.command` (double-click) starts one debug Chrome on port 9515 with its own
profile and opens the main portal on :5183 (`PORTAL_URL=… ` to open another). Add the MCP once, from
the repo root:

```bash
claude mcp add chrome-devtools --scope local -- npx chrome-devtools-mcp@latest --browser-url=http://127.0.0.1:9515
```

Use `127.0.0.1`, not `localhost`. One debug Chrome serves every lane: each lane opens its pages with
`new_page(url, isolatedContext: "<lane>")` so it keeps its own cookies.

### The board

The Backlog.md board runs as a LaunchAgent, like the other projects' boards. Install it once from the
main checkout (re-run after changing node versions or upgrading backlog.md):

```bash
tools/board/install-board-agent.sh          # http://localhost:9505
tools/board/install-board-agent.sh --uninstall
```

Port 9505 comes from `backlog/config.yml`; 9501-9504 are the other projects' boards.

## Running alongside live trading

John trades live from this machine on weekdays during market hours, and Stocker must not be starved
of CPU or memory. During market hours:

- run **one full stack at most** (main or `platform`); stop extra lane stacks
  (`tools/dev/lane-stack.sh down <lane>`);
- prefer **Testcontainers tests** (`tools/dev/mvn verify`, which start and stop their own containers)
  over keeping a lane stack up;
- check `docker stats` before starting another stack.

## Quality bar for this sprint

Every change goes through a PR with an independent review, GitHub Actions CI, CodeQL, Dependabot and
secret scanning with push protection. Tests follow a risk flag (auth, payments, customer data are
tested first and hardest); the usual 80% coverage target is relaxed for the four-day build.
