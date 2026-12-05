---
id: NIS-33
title: >-
  Dev Service Bus namespace (Basic) with the email-outbound queue, for local
  runs
status: In Progress
assignee:
  - platform
created_date: '2026-12-05T06:20:06Z'
updated_date: '2026-12-05 21:20'
labels:
  - sat
dependencies: []
priority: medium
ordinal: 3500
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-18.
Lane: Platform. Risk flag: flagged (a secret: the connection string). Counsel: yes (Operator, Compliance and security). Plan on this card before code. GATED: creating the namespace spends money (pennies); John's word before the first create.

Replaces the Service Bus emulator for local runs (John, 2026-12-05: Docker Desktop stays at 8 GB; the emulator needs 8 GB or more on its own).

- A small Bicep module `infra/modules/servicebus.bicep` (namespace, Basic tier, queue `email-outbound` with max delivery count 5 and dead-lettering on expiry), deployed on its own now as a "dev" namespace and reused by NIS-25 for the Azure environment.
- Two shared access policies on the queue only: `send` for the Notification Worker's sender side and `listen` for its receiver side; no namespace-level `RootManageSharedAccessKey` in any config.
- The connection strings go in `.env` (gitignored), with placeholders in `.env.example`. In Azure (NIS-25) the worker uses managed identity instead.
- README: how to create, where the connection strings go, and how to delete the dev namespace after the demo.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 infra/modules/servicebus.bicep deploys a Basic namespace with the email-outbound queue (max delivery 5, dead-lettering on)
- [ ] #2 Only queue-scoped send and listen policies are used; no namespace root key in any config or doc
- [ ] #3 Connection strings live only in .env; .env.example has placeholders; secret scanning shows nothing
- [ ] #4 README documents create, configure and delete
- [ ] #5 John gave his word before the first create (on the card)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan, 2026-12-05 16:20 ET (Platform, nisource-interview-6a). Risk flag: flagged (secrets). Counsel: yes (core four + Operator + Compliance and security), as the card says.

Still wanted? Yes. NIS-18 (Notification Worker) depends on it, and the emulator can't run in 8 GB. If we do nothing: the Services lane has no local queue, so NIS-18 can't run its integration test or demo email delivery.

Scope (smallest version): one Bicep module plus a small dev script that creates the dev namespace, writes the two queue-scoped connection strings into .env without printing them, and deletes it again. README updated. One live check: send with `send`, receive with `listen`, and a message abandoned 5 times lands in the dead-letter queue. Done = the acceptance criteria, plus the drive evidence in docs/evidence/NIS-33/.

Goal it serves: Azure hands-on (goal one), and the NIS-18 path to the Monday demo. NIS-25 reuses the module for the Azure Standard namespace.

Approach:
- infra/modules/servicebus.bicep. Params: namespaceName, location, sku ('Basic'|'Standard', default Basic), queueName (default email-outbound), sasPolicies (bool, default true; NIS-25 sets it false and uses managed identity with disableLocalAuth). Queue properties are the same as local/servicebus-emulator/config.json: maxDeliveryCount 5, deadLetteringOnMessageExpiration true, lockDuration PT1M, defaultMessageTimeToLive PT1H. Two queue-level authorizationRules: send [Send], listen [Listen]. minimumTlsVersion 1.2. Outputs: names only, NEVER a key or a listKeys() (deployment history would keep it).
- infra/dev-servicebus.bicepparam (or inline params) for the dev namespace: resource group rg-upd-dev, eastus2, name sb-upd-dev-<uniqueString(rg id)>, tag purpose=nis-dev-delete-after-demo.
- tools/dev/servicebus-dev.sh up | env | down. up: az group create plus az deployment group create (the gated step). env: az servicebus queue authorization-rule keys list for send and listen, written into the given .env (default: this checkout's) through a temp file, mode 600, never echoed; rerunnable; it changes only the two SERVICEBUS_*_CONNECTION lines. down: az group delete (gated, John's word).
- tools/dev/test-servicebus-bicep.sh (static guard test, runs in CI): az bicep build to ARM JSON, then assert: (a) no output contains listKeys or a key; (b) the only authorization rules are queue-scoped Send and Listen, never Manage, never namespace-level; (c) queue maxDeliveryCount 5 and dead-lettering on; (d) no file in git ls-files matches 'SharedAccessKey=' or 'RootManageSharedAccessKey'. Wired into ci.yml if the runner has az (ubuntu-latest does).
- README "Service Bus" paragraph: prerequisites (az CLI, az login), create, configure (env), delete; the cost.

Reversibility: everything here can be undone. down deletes the resource group, and the module is new. Rotating a key (az servicebus queue authorization-rule keys renew) revokes a leaked connection string. The only hard-to-undo thing is a key pushed to git history; push protection plus guard (d) cover it.

What already knows this:
- Queue properties: local/servicebus-emulator/config.json holds them for the emulator. The module copies the values, a second holder. The test asserts the module's values; the emulator file is the optional profile. Recorded as debt, below.
- Env names SERVICEBUS_SEND_CONNECTION and SERVICEBUS_LISTEN_CONNECTION: already in .env.example, README and docker-compose.yml (notification-worker). Kept unchanged; this card fills them, decides none.
- architecture.md §4 (Basic dev, Standard in Azure) and implementation-handoff.md: obeyed. Rule inherited: no connection strings in Azure config (managed identity, NIS-25). The sasPolicies switch exists for that.
- Forest tool: not adopted in this project (no tools/forest), so no signals were measured. Grade by judgement: MINOR (two holders of the queue properties).

Debt: adds a second holder of the queue properties (emulator config.json and the Bicep module). If we do nothing: someone changing one copy misses the other. Small, because the emulator is optional and off. Removes the need for the emulator.

NOT DOING:
- Managed identity locally. If we do nothing: local runs use SAS keys from .env, which the architecture allows; Azure uses managed identity (NIS-25).
- Key Vault for the dev keys. If we do nothing: they live only in a gitignored .env on John's Mac, the same as the Keycloak secrets.
- The Standard namespace, budget alert, azd. If we do nothing: NIS-25 does them.
- Sharing .env across worktrees automatically. If we do nothing: Services runs `tools/dev/servicebus-dev.sh env <their .env>` once in their worktree (the script takes a path).
- Automatic key rotation. If we do nothing: a manual renew command is in the README.

The way out: none needed. Nothing refuses a user.
Other handlers on the same event: none; no input handling.

Conflicts with principles: none. It is a real Azure service (goal one), configured from the environment, with no secret in the repo.

For the implementer: never-exempt 1 (no secret in code, logs, repo or history): the env step never echoes, the script runs without set -x, no listKeys output, no command output containing a key goes into evidence (redact before writing). Same image locally and in Azure: the worker reads only the env names. Fake brand: resource names upd-*, no utility name.

Prerequisites (on John's Mac): Azure CLI is not installed (`brew install azure-cli`), and `az login` is interactive: John runs `! az login` and picks the subscription.

GATED: the first `up` (creates resource group and namespace; Basic is about $0.05 per million operations, no hourly charge, so pennies) and any `down` need John's word, recorded on the card.

Size band: S (about 80-110 lines of Bicep plus shell; the test, README and evidence counted beside it). Re-plan trigger: about 200 code lines, or review round 3.
<!-- SECTION:PLAN:END -->
