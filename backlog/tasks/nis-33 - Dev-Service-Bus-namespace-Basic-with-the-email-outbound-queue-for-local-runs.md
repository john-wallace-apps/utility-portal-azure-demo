---
id: NIS-33
title: >-
  Dev Service Bus namespace (Basic) with the email-outbound queue, for local
  runs
status: Done
assignee:
  - platform
created_date: '2026-12-05T06:20:06Z'
updated_date: '2026-12-06 01:59'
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
- [x] #1 infra/modules/servicebus.bicep deploys a Basic namespace with the email-outbound queue (max delivery 5, dead-lettering on)
- [x] #2 Only queue-scoped send and listen policies are used; no namespace root key in any config or doc
- [x] #3 Connection strings live only in .env; .env.example has placeholders; secret scanning shows nothing
- [x] #4 README documents create, configure and delete
- [x] #5 John gave his word before the first create (on the card)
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

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
## Senior Counsel — plan (2026-12-05 16:25 ET)
Seats: Investigator; core four; Operator (Azure resource, cost); Compliance and security (secrets). Reports: docs/evidence/NIS-33/counsel/ (ride in the PR). Plan read at 34e8bb1.
Facts that changed things (Investigator): the CI script tests run in the required `tools` job on macos-latest, not ubuntu, and a new required check is a gated ruleset change. The ratified contract's GET /ops/dead-letters/summary returns emails.count (NIS-17), a second reader of the queue. No doc owns region or naming. NIS-25 doesn't mention reusing this module. The repo is PUBLIC; push protection is on, but nobody has checked whether it catches Service Bus strings. Azure facts are UNCHECKED (no web access, no az).
Agreement: right tier and right lane; no ADR; flat slope; only never-exempt class 1 (a secret) is in play; no new required CI job; the module stays reusable by NIS-25.
Splits: none on values. FACT, checked at drive time: whether Listen can peek $DeadLetterQueue (believed yes) and whether Basic accepts the queue properties and disableLocalAuth.
Recommendation (adopted into the revised plan):
1. env step (Risk, Security): refuses a target that `git check-ignore` does not ignore; asks az for each queue rule's primaryConnectionString by name only (never the namespace root key) via --query into a variable; writes with printf under umask 077 to a mktemp file beside .env (matched by .env.*), then mv; no sed, no set -x, never echoed. Proven by a stub-az test asserting the fake key never reaches stdout or stderr, the file is mode 600 and other lines are unchanged.
2. up and down (Operator, Risk): up runs only against AZURE_SUBSCRIPTION_ID from .env and prints the subscription name first. down refuses anything but rg-upd-dev carrying the purpose tag, waits, and shows `az group exists` false.
3. Module (Architect, Risk, Security): queue rules are a parameter (array of name+rights; default empty, so disableLocalAuth=true by default); the dev params pass send and listen. Guard: queue-scoped, Send or Listen only, never Manage. Output the namespace host name (not a secret). The module is the one home of TTL and lock; cite architecture §3.3 for max delivery 5.
4. Static guard (Pragmatist, Security): source-level checks plus a key-VALUE-shape grep (SharedAccessKey=<43 base64>=) over tracked files, not the policy name; added as a step in the existing tools job; no az in CI. One local `az bicep build` kept as evidence.
5. Live check (Pragmatist, Operator): read back the deployed sku, TLS version, queue properties and rule names with az (no keys); one send-and-receive from a scratch SDK script (not committed), with the message cleaned up. Abandon-5-times is left to NIS-18's integration test.
6. Wording (User advocate): tag purpose=upd-dev-delete-after-2026-12-09; README says delete after 2026-12-09 (the tunnel fallback uses it); one worker per queue at a time; how to peek or purge the DLQ before a rehearsal; on a leak, rotate first.
Seam notes to post: NIS-17 (count the email DLQ by peeking with its own Listen rule; never Manage or root); NIS-18 (Basic redelivers at once, so 5 deliveries go in seconds; show the integration test ran rather than skipped; Azure env name for the namespace host); NIS-25 (reuse infra/modules/servicebus.bicep; managed identity; pick the env name with NIS-18).
Re-band: M (about 130-170 code lines); re-plan trigger 300.
Dropped: delete the emulator profile (Architect's cheaper option; John kept it on purpose); a CI Bicep build with a pinned CLI (the source grep covers it at no runner cost); abandon-5 live (NIS-18 owns it); a third DLQ-reader rule now (NIS-17 decides; it's one array entry).
Mechanism: nothing new. The "CI runs on macOS" trap is worth a knowledge-base line.
changed:
- kind: risk · else: nobody · seat: counsel-risk · env refuses a non-gitignored target (class-1 prevention before push)
- kind: test · else: nobody · seat: counsel-security · stub-az test proves no key reaches stdout/stderr; .env mode 600
- kind: defect · else: code review · seat: investigator · CI guard goes in the macOS tools job; no new required check (gated)
- kind: scope-add · else: user · seat: counsel-architect · queue rules become a parameter; NIS-17's dead-letter reader planned for, not borrowed
- kind: risk · else: nobody · seat: counsel-operator · up pins AZURE_SUBSCRIPTION_ID; down refuses an untagged or wrong group
- kind: scope-cut · else: nobody · seat: counsel-pragmatist · live abandon-5 left to NIS-18; read-back with az plus one SDK send/receive
- kind: wording · else: user · seat: counsel-user-advocate · tag and README say delete after 2026-12-09; no "nis" in Azure names
became: knowledge-base line (CI tools job is macOS)
counsel paid: yes — the env guard (refuse non-ignored target, no echo) and the stub-az test shaped the build; the Listen-peek DLQ question became a checked fact for NIS-17 at drive; the macOS-CI fact avoided a gated ruleset change.

2026-12-05 16:28 ET (Platform, nisource-interview-6a): built in wt/NIS-33 at 55719f2 (branch NIS-33-dev-servicebus, not pushed): module, dev entry, servicebus-dev.sh, test-servicebus.sh (CI tools step), README, journal, KB. test-servicebus and test-ports pass under /bin/bash 3.2; every guard proven by deletion (docs/evidence/NIS-33/guard-proofs.md). Size so far M: 137 code / 15 comment / 63 test (the plan re-banded to M by counsel).
WAITING ON JOHN: (1) brew install azure-cli + az login + AZURE_SUBSCRIPTION_ID in the worktree's .env; (2) his word for the GATED first 'up' (rg-upd-dev + one Basic namespace in eastus2, about $0.05 per million operations, no hourly charge). Then: az bicep build evidence, up, show read-back, env, one SDK send/receive, PR, review.

2026-12-05 20:41 ET: John's word for the gated first create, verbatim: "1. yes" (to: create resource group rg-upd-dev in East US 2 with one Basic Service Bus namespace, email-outbound queue, send and listen rules, in Azure subscription 1).

2026-12-05 20:48 ET: created (John's word above): rg-upd-dev / sb-upd-dev-xouse22rctjw4 (Basic, eastus2). Read back from Azure: matches the template. env wrote both strings to wt/NIS-33/.env (mode 600, checked by count). Live: send/receive OK; send can't receive and listen can't send; listen can PEEK the DLQ (NIS-17's read, no Manage needed); test messages cleaned (0/0). Evidence: docs/evidence/NIS-33/drive.md. PR #20 opened at 7b34138; reviewer round 1 running. Services (NIS-18) can now run: tools/dev/servicebus-dev.sh env <their .env>.

## Review dispositions — round 1 (0c37d09..7b34138)
- F1 PR conflicts with main (docs/journal.md), so CI and CodeQL never ran: FIXED — merged main, kept both lanes' journal entries; 312ef7d; PR now MERGEABLE; CI and CodeQL to be read before merge.
- F2 no .env, so servicebus-dev.sh exits 1 silently (sed fails under pipefail before die): GAP — if we do nothing: a fresh worktree gets a silent exit 1 instead of the "set AZURE_SUBSCRIPTION_ID" hint (README says to set it first).
- F3 docs/evidence/NIS-33/sb_check.py acts on every message in the queue, and the plan said it would not be committed: GAP — if we do nothing: someone rerunning an evidence script while NIS-18's worker has messages queued could complete or dead-letter them (dev sample data only; nobody is told to run it). Kept as the drive's reproducible record.
- F4 module: rights values unchecked on multi-line arrays; disableLocalAuth tied to empty(queueRules), so one reader rule turns SAS on in Azure: CARDED as a seam note on NIS-25 (Azure Bicep), which owns the Azure-shaped use.
- F5 error paths: a failed az account show prints an empty name and carries on; down says "lacks tag" when the group is gone or the token expired; a quoted AZURE_SUBSCRIPTION_ID keeps its quotes: GAP — if we do nothing: a confused minute; it cannot hit the wrong group (tag check, every call pins --subscription).
- F6 the mode-600 check uses stat -f first, which is wrong on GNU/Linux: GAP — if we do nothing: a false red only if the tools job moves off macOS.
- F7 subscription id and namespace name in public evidence: DROPPED — the reviewer's reason: not a credential, already in history.
- F8 export-prefixed .env lines; compiled JSON as a third copy: DROPPED — the reviewer's reasons: no such lines exist; a dated snapshot, not a source.
- CodeQL: no analysis existed (the merge ref was never built); to be read on 312ef7d.
- examined: infra/modules/servicebus.bicep, infra/dev-servicebus.bicep, tools/dev/servicebus-dev.sh, tools/dev/test-servicebus.sh, .github/workflows/ci.yml, .env.example, .gitignore, README.md, docs/journal.md, docs/knowledge-base.md, docs/evidence/NIS-33/{drive.md, sb_check.py, guard-proofs.md, bicep-build.md}, docker-compose.yml Service Bus env lines, the card, reviewer.md, code-review.md, card-review.md, nis-implement §3; counsel reports and compiled JSON grepped for secrets only. Commands: gh pr view, git diff --stat/--numstat, git log -p key-shape grep, git check-ignore -v, git merge-tree, git ls-remote, gh pr checks, gh run list, code-scanning and secret-scanning APIs, both test scripts, a no-.env probe in a scratch copy. .env never read; worktree unchanged.

## Review dispositions — round 2 (7b34138..312ef7d)
- Delta: the merge of main only; non-journal patch identical to round 1; journal a pure addition. Converged; no FIX NOW.
- R2-F1 servicebus-dev.sh:50: a failed chmod (exempt from set -e in &&) skips mv but still prints "wrote": GAP — if we do nothing: a near-impossible chmod failure on a fresh mktemp file prints a false "wrote" and the worker fails loudly on empty strings.
- R2-F2 test-servicebus.sh:59: ls | grep -q under pipefail could SIGPIPE-pass the leftover-temp check: GAP — if we do nothing: a theoretical silent pass on a gitignored temp file.
- Inner /code-review nits 1-3, 5-7: same as round-1 F2, F4, F5, F6 (already dispositioned); not re-raised.
- CodeQL: java-kotlin 0, javascript-typescript 0 on merge ref; 0 open alerts. Secret scanning: 0 open.
- Checks: CI green on 312ef7d (tools incl. test-servicebus.sh on macos-26-arm64, portal, services, stack, CodeQL).
- examined: reviewer.md, code-review.md, card-review.md, the card (and main's copy at 590e52e), the merge's journal diff, main's docker-compose.yml/.env.example/ci.yml changes, servicebus-dev.sh 1-8 and 40-56, README env lines; git log --graph, diff --stat both ranges, merge-base, patch-identity compare, merge-tree vs 590e52e, ls-remote, key-shape grep, both tests under both bash versions, gh pr view/checks, gh run view, tools job log, code-scanning and secret-scanning APIs, /code-review high. .env never read; worktree unchanged.

Closing (2026-12-05, Platform, nisource-interview-6a). Shipped in PR #20 (squash 7952cd8):
- infra/modules/servicebus.bicep: the one home of the email-outbound queue settings; queue rules as a parameter (Send or Listen only); empty rules turn SAS off for NIS-25; outputs names and host only.
- infra/dev-servicebus.bicep: rg-upd-dev, eastus2, rules send and listen, tag purpose=upd-dev-delete-after-2026-12-09.
- tools/dev/servicebus-dev.sh (up, env, show, down), pinned to AZURE_SUBSCRIPTION_ID.
- tools/dev/test-servicebus.sh, in the CI tools job; every guard proven by deletion.
- README, .env.example, journal, KB, evidence.
LIVE: sb-upd-dev-xouse22rctjw4 in rg-upd-dev (Azure subscription 1). Delete after 2026-12-09 with `servicebus-dev.sh down` (gated: John's word).
Review: 2 rounds, converged; F1 (merge conflict) FIXED; the rest GAP, DROPPED, or carded as a note on NIS-25. CI green, CodeQL 0, secret scanning 0.
Size: planned M (130-170) -> actual 137 code / 15 comment / 63 test / 23 prose.
<!-- SECTION:NOTES:END -->
