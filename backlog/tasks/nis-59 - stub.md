---
id: NIS-59
title: >-
  Compose: a lane stack that can post a payment file without the full stack
  (data profile or a payments profile)
status: Done
assignee:
  - platform
created_date: '2026-12-06 05:33'
updated_date: '2026-12-06 15:12'
labels:
  - mon
dependencies: []
priority: medium
ordinal: 38000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Platform. Risk flag: unflagged. Counsel: no (S). Plan on this card before code.
From the Coordinator (nisource-interview-9b, 2026-12-06), for Data: the `data` compose profile that tools/dev/lane-stack.sh starts (postgres, kafka, azurite) cannot post payments, because payment-watcher (NIS-20) needs keycloak (token) and mock-cis (the batch API). So Data ran `docker compose -p upd-data` with profile `all` instead (7 containers), outside lane-stack.sh.
Options: add keycloak and mock-cis to the `data` profile, or add a `payments` profile (postgres, kafka, azurite, keycloak, mock-cis, sftp, payment-watcher) that lane-stack.sh can start for data. Mind memory: Docker is 3.9 GiB and 2 CPUs (John), and keycloak is about 460 MiB.
Related, found in NIS-48 (asked John): `compose up --wait` exits 1 on any profile that includes payment-watcher ("has no healthcheck configured", Compose v5). A profile that adds the watcher hits it too, so do the two together or after that fix.
If we do nothing: Data keeps bypassing lane-stack.sh with a bigger stack than it needs, on a Docker already near its memory limit.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 lane-stack.sh up data (or a named payments stack) starts what a payment-file drop needs, and tools/dev/drop-file.sh posts a sample file to an outcome on it
- [x] #2 That stack's memory is measured (docker stats) and written on the card; nothing beyond what posting needs
- [x] #3 README's lane-stack section says which stack posts payments
- [x] #4 compose up --wait succeeds on profile all and on the data stack (payment-watcher has a healthcheck)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (2026-12-06 01:25 ET, Platform, nisource-interview-03). S, unflagged (compose and a dev script; no auth, payment or customer-data code). Counsel: no (S, no contract, no .claude/ or docs/process/).
Still wanted? Yes: README's start command and lane-stack up main/platform exit 1 today, and Data bypasses lane-stack.sh to post a file.
Scope:
1. docker-compose.yml payment-watcher: a healthcheck that holds for a worker with no web server: test ["CMD-SHELL", "kill -0 1"] (PID 1 is java: the image's ENTRYPOINT execs it), interval 10s. It says "running", not "posting"; a comment says so. This makes up --wait accept it.
2. Data profile: add data to the profiles of keycloak, mock-cis (override of the x-service default) and payment-watcher, so lane-stack up data = postgres, kafka, azurite, sftp, keycloak, mock-cis, payment-watcher: what a drop needs, nothing else (no account-service, notification-worker, gateway, jaeger, mailpit).
3. lane-stack.sh header comment (what each lane starts) and README lane-stack section: the data stack posts payment files.
Options weighed: a separate payments profile (Data pays keycloak's ~460 MiB only when posting) vs adding to data. Chosen: data. Posting a file is the Data lane's own pipeline, Docker is now 6 GB / 4 CPUs (John, via the Coordinator), and a second profile means a lane-stack flag nobody remembers. Measure and write the stack's memory on the card.
Tests: tools/dev/test-ports.sh (compose container_name guard) under /bin/bash; docker compose config for each profile. Drive: lane-stack up data from this worktree (exit 0 is the --wait proof), drop-file.sh posts local/sample-files PAY-20261204.csv to an outcome, docker stats for memory, then down; lane-stack up platform (exit 0), then down. One stack at a time (Coordinator).
Out of scope: Kafka topics (NIS-62); compose's "Docker Desktop has 8 GB" comment is stale (now 6 GB) — fixed in passing, one line.
Band: under 20 lines of code.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-06 01:24 ET (Platform, 03): John, 2026-12-06: "1. yes" to taking NIS-59 next with the payment-watcher healthcheck fix (compose up --wait exits 1 on any profile with the watcher, found in NIS-48) folded in.

Built (6894d5d). Tests: test-ports all pass; compose config --services per profile (data = postgres, kafka, azurite, sftp, keycloak, mock-cis, payment-watcher).
Driven: data profile under project upd-platform (my volumes, not Data's DB): up -d --build --wait exit 0, payment-watcher Healthy; drop-file.sh --stack platform PAY-20261204.csv -> ARCHIVED; watcher "result=FINISHED ... posted=1842 quarantined=3 events_published=1842 exit=0". Memory (docker stats): mock-cis 151, watcher 168, sftp 26, postgres 42, kafka 356, keycloak 462, azurite 82 MiB = ~1.29 GiB. lane-stack up platform -> exit 0 (watcher Healthy; was "has no healthcheck configured"). Stack down after.

## Review dispositions — round 1 (a03f715..6894d5d), reviewer agent type
Never-exempt: none (the host-run vs watcher race is held by run.file_name UNIQUE and cis payment_id PK; dropped).
- F1 README profile table and compose watcher comment contradict the change: FIXED — 63f1ebc (table row, comment "Profiles all and data").
- F2 knowledge base not updated: FIXED — 63f1ebc (data-profile memory, Compose v5 --wait trap).
- F3 AC1 names lane-stack up data, but the drive ran the data profile under upd-platform: GAP — AC1 is proven on the data profile under the platform project, not on upd-data itself; Data asked to confirm its first lane-stack up data (message sent). If we do nothing: a drifted upd-data volume could fail a migration on Data's first up, seen at once.
- F4 kill -0 1 healthy before Spring fails fast: GAP — if we do nothing: up --wait exit 0 proves the watcher started, not that it posts; drop-file.sh shows the failure (NO OUTCOME). Planned on purpose; KB says so.
- F5 watcher depends_on lacks keycloak, mock-cis, kafka (pre-existing on all): GAP — if we do nothing: a file already in the inbox at start is left and retried until keycloak is up (log noise; it still gets an outcome).
- F6 lane-stack hides keycloak URL for data; memory note says 8 GB: FIXED — 63f1ebc (folded in: 2 lines in this card's file). Also README prerequisite now 6 GB / 4 CPUs.
- F7 services/payment-processor/README.md:68 says watcher profile all: ROUTED Data (message sent).
- F8 raw platform profile lacks the watcher (never used; lane-stack maps platform to all): DROPPED — the reviewer's reason.
- CodeQL: [] at read time, java-kotlin then pending; re-read before merge.
- Re-driven after fixes: lane-stack up platform -> exit 0, no memory note, keycloak URL printed; down.
- examined: (reviewer's list) the diff; docker-compose.yml profiles, anchors, depends_on, resolved config; lane-stack.sh in full; ports.sh; drop-file.sh 1-80; services/Dockerfile; payment-processor and mock-cis V1 migrations; payment-processor README:68; README 50-80; lanes.md; reviewer.md, code-review.md, card-review.md, nis-implement §3, the card; test-ports, compose config x4, docker info, CodeQL api, gh pr checks, /code-review high.

## Review dispositions — round 2 (6894d5d..63f1ebc), reviewer agent type
Never-exempt: none. Round-1 fixes checked correct.
- F1 PR conflicts with main (journal), so CI and CodeQL never ran on 63f1ebc: FIXED — 7a2d55d merges main, journal entries kept in time order (NIS-38 00:06, then NIS-59).
- F2 memory total is a sum error (1287 MiB = 1.26 GiB, not 1.29): FIXED in 7a2d55d (KB, journal). A DEFER, fixed because it rode the merge needed for F1.
- F3 docs/implementation-handoff.md:63 still says 8 GB: FIXED in 7a2d55d (6 GB and 4 CPUs). A DEFER, same reason.
- Inner nits 2-6 (platform raw profile, kill -0 1, platform row wording, heap list, mock-cis URL): DROPPED — the reviewer's reasons (repeat of R1 F8/F4, pre-existing, beyond the plan).
- CodeQL: not run on 63f1ebc (no merge ref while conflicting); to be read at 7a2d55d.
- examined: the card, reviewer.md, code-review.md, card-review.md, the range diff, compose header 1-30, lane-stack.sh 41-48 and 105-125, README 60-67; gh pr view (mergeable), git diff/log/status, 8 GB grep, docker info, test-ports, compose config x4, bash -n, code-scanning and check-runs APIs, merge-tree in a scratchpad clone, /code-review high.

## Review dispositions — round 3 (63f1ebc..7a2d55d, the merge of main with the R2 fixes), reviewer agent type
Verdict: clean; converged (8 -> 3 -> 0 blocking). Author's own delta (remerge-diff): journal resolution, KB total, handoff memory line.
- F1 this card's drive note says ~1.29 GiB: FIXED here — the measured total is 1287 MiB = about 1.26 GiB (the earlier note's sum was wrong).
- Inner nits (double blank line, line wrap, edits inside the merge commit, merge subject): DROPPED — the reviewer's reasons (formatting; remerge-diff read; squash subject is the PR title).
- CodeQL: java-kotlin and javascript-typescript analysed at this head; open alerts on refs/pull/33/merge: 0. CI at 7a2d55d: all green.
- examined: reviewer.md, code-review.md, card-review.md, nis-implement §3, the card; journal tail, KB NIS-59 lines, handoff:63 at 7a2d55d; gh pr view x2, diff --stat, log --graph, remerge-diff, merge-tree vs origin/main, git grep for markers / 8 GB / 1.29, test-ports, compose config x3, bash -n, code-scanning and run APIs, gh pr checks x2, /code-review high.

2026-12-06 01:47 ET (Platform, 03): merge refused again: NIS-40 (#34) appended to docs/journal.md after round 3. Merged main again (72601ed); git diff origin/main HEAD = the 6 NIS-59 files, journal only +NIS-59's entry. A review of 72601ed would be round 4 (gated): WAITING on John — round 4 (journal-only check) or merge on the self-check above.

Closing (PR #33, squash 65ed4ff). John, 2026-12-06: "merge" (to: round 4 on the journal-only merge commit 72601ed, or merge on my self-check) — merged on the self-check; CI and CodeQL green at 72601ed, 0 open alerts.
Shipped: payment-watcher healthcheck (kill -0 1: running, not posting), so compose up --wait exits 0 on profile all again; the data profile adds keycloak, mock-cis, payment-watcher (7 containers, ~1.26 GiB measured); README profile table and lane-stack section, lane-stack.sh keycloak URL and 6 GB memory note, KB (data-profile memory, Compose v5 --wait trap), implementation-handoff and README now say 6 GB / 4 CPUs.
AC1 left UNCHECKED on purpose: proven on the data profile under the upd-platform project (drop-file ARCHIVED, posted=1842), not on lane-stack up data itself, which runs on Data's volumes. Data (nisource-interview-10) agreed to run it once and report; tick AC1 on its word.
Size: planned S (<20 code) -> actual about 16 code lines of compose and script (card-size reported no breakdown); prose README, KB, journal, handoff.
Review: 3 rounds, reviewer agent type: R1 2 FIX NOW fixed (README table/compose comment; KB) + F6 folded, 3 GAPs, 1 routed to Data; R2 1 FIX NOW (merge conflict) fixed + 2 one-line DEFERs fixed in the merge; R3 clean. Then a second journal-only merge of main, merged on John's word without a round 4.

2026-12-06 10:12 ET (Platform, 03): AC1 checked on Data's word (nisource-interview-10): lane-stack.sh up data at 10:11 exited 0 on Data's upd-data volumes, all 7 containers healthy, then down. The drop itself was proven on the same profile under upd-platform (ARCHIVED, posted=1842); Data did not repeat the drop.
<!-- SECTION:NOTES:END -->
