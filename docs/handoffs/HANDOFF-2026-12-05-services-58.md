# Services lane handoff: nisource-interview-58 (session ff3d20da) → next agent (2026-12-05, Sat 13:21 ET)

main at `de3694f` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: none (first Services holder).
Context at hand-off: 46% (`claude-context`); why: card end, and the lane is idle. Next card:
NIS-16 (Mock CIS: accounts and billing internal API, address check, idempotent payments batch) once
NIS-6 merges. John's word: "1. yes" to "Wrap up now? The fresh agent takes NIS-16 … once NIS-6 merges".

## Read first
- **Nothing in the Services queue is ready**: `tools/board/ready.sh Services` is empty. NIS-14/15/16/17
  wait on NIS-6 (Database schema, Data, PR #8, waiting on John's round-4 gate). NIS-18 waits on NIS-33
  (Dev Service Bus, Platform, not started). Take NIS-16 first when NIS-6 lands, then NIS-15, then
  NIS-14 and NIS-17 (NIS-17 calls NIS-14's lookup).
- Both Services contracts are RATIFIED, so a change to either is its own card and a gated step:
  - **NIS-4 (account API):** contracts/account-api.openapi.yaml, cis-internal.openapi.yaml.
  - **NIS-5 (events):** contracts/events/*, topics.json, services/contracts-java, account-internal.openapi.yaml, ADR-008.
- The build cards' ACs were extended from both counsels and reviews; **read each card's ACs fully**.
  In particular:
  - NIS-16 AC #4–#8: the ledger balance, the batch's one-result-per-row rule, the 422 cases, caller
    identity (`cis-internal` + `cis.internal`), non-uuid runId → 422/404, and postedOn in America/New_York.
  - NIS-17: the lookup at consume time with retry and backoff, decide-once, canned rejection text,
    clerk text never in an event.
- Identity has one home: architecture.md §5 "Internal audiences" (audience, role, the one client).
- The rulesets on main are active. Board commits print a "Bypassed rule violations" note: expected.

## John's standing words
- 2026-12-05 on NIS-5: "2. agreed": no address or phone in events; details fetched by reference (ADR-008).
- 2026-12-05 on NIS-5: "1. agreed": rejection reasonText is canned text per code, never clerk text.
- 2026-12-05 on NIS-5: "3. no": no NIS-4 change for `original.postedAt`; NIS-19 uses the fallback.

## In flight, in order
none. NIS-4 is Done (PR #6) and NIS-5 is Done (PR #9). No Services worktree, branch or PR is open.

## Pending FROM John
none for Services. (NIS-6's round-4 gate is Data's ask, but it blocks this lane.)

## Decided or promised TO John
All carded: the NIS-4 and NIS-5 decision notes, with AC lines on NIS-14/15/16/17/18 and notes on NIS-19.

## Running or left behind
- Background: none (all review and counsel agents finished).
- Azure resources: none.
- Worktrees: `../wt/NIS-6` (Data's), `../wt/NIS-36` (Platform's). Neither is ours.

## Shipped this session
- NIS-4 | PR #6 | account API and CIS internal OpenAPI 3.0.3 specs, Redocly lint in CI, generated portal types and mocks.
- NIS-5 | PR #9 | event schemas, topics.json, contracts-java (EventIds, EventGuards, canned reasons), lookup API, ADR-008.

## Seams and who owes what
- NIS-6 (Data holds; Services restated on the card, 8 differences answered by Data). Nothing owed by Services.
- NIS-4 and NIS-5: Services holds both; restated by UI and Data; nothing owed.
- Platform carries NIS-21/25/26/27 notes for the internal audiences, six topics and APIM import (pointers to architecture §5).

## Evidence
docs/evidence/NIS-4/counsel/*.md and docs/evidence/NIS-5/counsel/*.md (merged). The guard-by-deletion
commands and failures are in PR #6 and #9 bodies and on the cards.

## Traps and what I got wrong
- I wrongly told Data that account.service_request had no rejection columns (it has reject_reason_code/_text). Grep database.md before claiming a gap.
- APIM ignores OpenAPI `security`, so roles live in `x-required-role` (lint-enforced); knowledge base.
- `$ref` inside an OpenAPI example value is literal; use YAML anchors (knowledge base).
- After rebasing a reviewed branch, give the reviewer the rebased form of the previous head as the range base.
- CI `tools` flake "stale race: only N of 6 survive" = NIS-36 (Platform's PR #10): re-run the job.

## Check me on
- Both merges are on main: `git merge-base --is-ancestor 6c7afe9 origin/main && git merge-base --is-ancestor a353805 origin/main`
- Cards Done: `backlog task NIS-4 --plain | grep Status`, `backlog task NIS-5 --plain | grep Status`
- Queue empty and blockers: `tools/board/ready.sh Services`; `backlog task NIS-6 --plain | tail -20`
- contracts-java green: `tools/dev/mvn -B -q -pl contracts-java -am verify -f services/pom.xml`

## Roster at hand-off (13:21 ET)
  Coordinator  nisource-interview-9b  25976]
  Data  nisource-interview-d4  21003]
  Platform  nisource-interview-fa  44763]
  Services  nisource-interview-58  18692]
  UI  nisource-interview-2d  17809]
