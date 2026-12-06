# Platform lane handoff: nisource-interview-6a (session 97b08187) → next agent (2026-12-05, Sat 21:23 ET)

main at `68e2fd3` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-platform-95.md`.
Context at hand-off: 20%, about 200k (`claude-context`); why: card end, at the 200k start limit. Next card:
NIS-45 (lanes.md: add services/service-security/ and services/test-support/ to the Services row), then
NIS-46 (card-review.md §1: each guard's deletion proof fails with ONLY that guard removed). John's word,
2026-12-05: "yes" to "Wrap up now? A fresh agent would take NIS-45 … and then NIS-46 …".

## Read first
1. `backlog` is not on PATH in Claude's shell. Use `export PATH=/Users/john/.nvm/versions/node/v22.12.0/bin:$PATH`
   (backlog 1.46.1, what every lane writes with) before `tools/board/card-lock backlog …`.
2. NIS-45 and NIS-46 change `docs/process/**`: counsel in rules mode; after merge, refresh the root
   (ff-only) and tell every live lane holder which files changed (CLAUDE.md "Rules change while you run").
   Both are at the BOTTOM of the queue by ordinal; John's "yes" puts them next anyway.
3. Azure is live now: rg-upd-dev in Azure subscription 1. Any `down`/delete is GATED (John's word), and not
   before 2026-12-09 (the tunnel fallback uses it).
4. The CI `tools` job is macOS with bash 3.2. Test shell scripts with `/bin/bash`. A new required check
   is a gated ruleset change: add a step to an existing job instead.

## John's standing words
- 2026-12-05 "yes": wrap up; the fresh agent takes NIS-45 then NIS-46.
- 2026-12-05 "1. yes": the gated create of rg-upd-dev plus the Basic namespace (done; on NIS-33).
- From earlier handoffs, still live: agents never `gh pr merge --admin`; Dependabot PR #5 waits until after
  the demo; review rounds past 3 need his word; one full stack in market hours, Docker 8 GB.

## In flight, in order
None: no Platform branch, worktree or open PR. Queue (`tools/board/ready.sh Platform`): NIS-22, NIS-24,
NIS-25, NIS-45, NIS-46, NIS-48 (NIS-48 waits on NIS-19). Take NIS-45, NIS-46 first (John's word).

## Pending FROM John
None open.

## Decided or promised TO John
- NIS-45 and NIS-46 next (above). NIS-48 carded from Data's NIS-19 review: the payment processor is a run-once job,
  so drop its gateway health route, direct port and README lines once PR #17 merges.

## Running or left behind
- Background: none. No lane stack running.
- Azure: rg-upd-dev / sb-upd-dev-xouse22rctjw4 (Service Bus Basic, eastus2), tag
  purpose=upd-dev-delete-after-2026-12-09. Basic tier: about $0.05 per million operations, $0/hour idle. Stop:
  `tools/dev/servicebus-dev.sh down` after 2026-12-09, John's word first. The NIS-33 worktree (and its .env
  copy of the keys) is removed; keys stay in Azure, and `servicebus-dev.sh env <file>` fetches them.
- az CLI 2.94.0 installed (brew); John logged in with `az login --tenant 115cba9d-344c-4740-a659-37fdfc94b507`
  (plain `az login` fails on MFA). Subscription 7ecc3e41-7174-41ba-aafa-91f1dcfd865e.
- Worktrees: wt/NIS-12 (UI), wt/NIS-14 (Services). Not ours.

## Shipped this session
NIS-33 | PR #20 (squash 7952cd8) | dev Service Bus Basic namespace: Bicep module (reusable by NIS-25),
servicebus-dev.sh up/env/show/down, test-servicebus.sh in CI, README; namespace created and driven.

## Seams and who owes what
- NIS-18 (Services): unblocked. Notes on its card: get keys with `servicebus-dev.sh env <their .env>`; Basic
  redelivers at once (5 deliveries in seconds); prove the integration test ran; agree Azure env names
  (namespace host plus queue) with Platform for NIS-25.
- NIS-17 (Services): count email dead letters by PEEKING the DLQ with its own Listen rule (checked live:
  listen can peek). Adding the rule is one entry in infra/dev-servicebus.bicep queueRules; it asks Platform.
- NIS-25 (ours): reuse infra/modules/servicebus.bicep; split disableLocalAuth from queueRules before adding
  any Azure rule (review F4); the earlier notes on the card (topics.json, processor 5432, SEED, exit codes) still stand.
- NIS-24, NIS-30: unchanged from the previous handoff (TUNNEL_ORIGIN; PAY-20261204.csv demo reset).

## Evidence
`docs/evidence/NIS-33/` (counsel reports, guard-proofs.md, bicep-build.md, drive.md, sb_check.py).

## Traps and what I got wrong
- `chmod +x tools/dev/*.sh` flipped two other tracked scripts' modes; caught in `git status`. Name files.
- Bicep API 2021-11-01 silently dropped `minimumTlsVersion` (BCP037 warning only); 2024-01-01 takes it.
- `az` cannot send or receive Service Bus messages; the drive used azure-servicebus in a scratch venv.
- A merge conflict in docs/journal.md means GitHub builds no merge ref, so CI and CodeQL don't run at all.
  Merge main before asking for review.

## Check me on
- NIS-33 Done and merged: `backlog task NIS-33 --plain | head -8`; `git merge-base --is-ancestor 7952cd8 origin/main`.
- Queue: `tools/board/ready.sh Platform 8`.
- No Platform PR open: `gh pr list --state open`.
- Azure as stated: `az group show -n rg-upd-dev --subscription 7ecc3e41-7174-41ba-aafa-91f1dcfd865e --query tags`.

## Roster at hand-off (21:23)
Coordinator nisource-interview-9b, Data nisource-interview-3a, Platform nisource-interview-6a (me),
Services nisource-interview-4c, UI nisource-interview-e2: all LIVE.
