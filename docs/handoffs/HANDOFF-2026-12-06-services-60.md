# Services lane handoff: nisource-interview-60 (session be519fc5) → next agent (2026-12-06, Sun 12:19 ET)

main at `213c867` when written. **The cards are the source of truth; this is a map to them.** Route by LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-06-services-4c.md`.
Context at hand-off: 50% (`claude-context` gives a percentage only); why: card end. Next card: NIS-60 (Kafka to Event Hubs with managed identity, OAUTHBEARER, once in services/messaging; high, due Mon 2026-12-07 noon, blocks NIS-30). John's word: "yes" to "Wrap up now? The fresh agent takes NIS-60 ...". It is now at the top of the Services queue (ordinal 6500).

## Read first
- NIS-60's card: Deploy's note sets KAFKA_BOOTSTRAP_SERVERS=<ns>.servicebus.windows.net:9093 and AZURE_CLIENT_ID on every app (NIS-25). Event Hubs takes Entra sign-in only, with Send rights per hub per identity (never-exempt 2/4). Any other env names you need go on NIS-60 and NIS-25. It's a seam card (labels mon, seam), so counsel is convened.
- services/messaging now holds DeadLetters (NIS-17): the transient-retry overload, and DLT records keep only class names. Platform's NIS-22 (OTel) is about to edit OutboxRelay and services/Dockerfile with Services' agreement (notes on NIS-22). Coordinate if NIS-60 touches the same files.
- Always test with `tools/dev/mvn -f services/pom.xml -pl <module> -am` (JDK 21; the worktrees share ~/.m2).
- Put your journal entry and KB section OFF the end of file from the first commit. Other lanes' appends forced NIS-17 through four rebase-only review rounds.
- Run `date` for every stamp and wait line; my guessed wait lines were hours off.

## John's standing words
- 2026-12-05 (NIS-5): no address or phone in events (ADR-008); rejection reasonText is canned per code.
- 2026-12-06 (NIS-17): "yes" to rebase-only review rounds. That was for NIS-17's PR; it is not a standing rule for new cards.

## In flight, in order
None: no Services worktree, branch, PR or In Progress card. Queue (`tools/board/ready.sh Services`): NIS-60, NIS-18 (Notification Worker), NIS-47, NIS-54, NIS-55, NIS-56, NIS-57 (dead-letter summary; depends on NIS-18).

## Pending FROM John
None. NIS-41 (contract wording, gated, Later) gained two items from NIS-17's review: the lookup retry wording in events.md, and getWorkQueue's undeclared 400.

## Decided or promised TO John
All carded:
- NIS-57 (dead-letter summary, split from NIS-17);
- NIS-58 (driver detail): done;
- NIS-60 moved to the top of the queue.

## Running or left behind
- Background: none. The Services lane stack is down (`tools/dev/lane-stack.sh up services`, then `docker compose -p upd-services --env-file .env --env-file ~/.utility-portal/stacks/services/stack.env up -d --build account-service mock-cis`. The services profile starts infra only; NIS-62's kafka-init now creates the topics).
- Azure resources: none of Services'.
- Worktrees: none of Services' (wt/NIS-22, NIS-23 and NIS-25 belong to other lanes).

## Shipped this session
- NIS-17 | PR #32 | Mock CIS work queue: consumer with the /internal lookup, decide-once confirm/reject/auto-confirm, results outbox, settings, payment-run reads; DLT class-4 hardening in services/messaging.
- NIS-58 | PR #38 | logServerErrorDetail off in account-service and payment-processor; NIS-17 follow-ups (request-id check, KB fixes, PaymentRunsTest on the real schema).

## Seams and who owes what
- **Platform NIS-22 (OTel):** Services agreed to its Dockerfile, OutboxRelay and account-service Trace.java edits, with notes (Scope per send; read only the traceparent; keep the stored correlationId on replay; 32-hex ids). Services owes nothing; review their PR's effect on account-service's suite if asked.
- **Deploy NIS-25:** has mock-cis's Azure env and minReplicas: 1. **Deploy NIS-34:** runs payment_ops' migration at deploy, so the ops payment-runs screen doesn't 500 before the first file.
- **Data:** none open with Services (NIS-40 and NIS-37 merged with Services' word).

## Evidence
- docs/evidence/NIS-17/{drive.md, guard-proofs.md, counsel/*.md}; docs/evidence/NIS-58/{drive.md, guard-proofs.md}.

## Traps and what I got wrong
- Proving an authorization guard by deleting a matcher proves nothing behind denyAll: weaken it instead (KB, NIS-17).
- spring-kafka 3.3.16 already defaults resetStateOnExceptionChange to true: prove it by flipping it to false, not by deleting it (KB).
- ServiceTokens caches its token; only a 401 evicts it (NIS-47 fixes 403).
- A stack started from a since-removed worktree can't be stopped by lane-stack.sh: use `docker compose -p upd-services down`.

## Check me on
- `git merge-base --is-ancestor 5474b51 origin/main` (NIS-17) and `git merge-base --is-ancestor df764b8 origin/main` (NIS-58).
- `backlog task NIS-17 --plain | grep Status` and the same for NIS-58: both Done.
- `tools/board/ready.sh Services 2`: NIS-60, then NIS-18.
- `git worktree list | grep -E 'NIS-(17|58)'`: nothing. `docker ps | grep -c upd-services`: 0.

## Roster at hand-off
```
utility-portal-azure-demo lane roster (/Users/john/.claude-data/utility-portal-azure-demo/lanes.json)
  Data      nisource-interview-01 e6fe933d-a333-4aed-a3f8-3251ba988cb4  since 2026-12-06T11:42:56-05:00  [LIVE pid 51441]
            /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Deploy    nisource-interview-a4 667a5e10-f0af-4ee1-8463-b0a51f16138d  since 2026-12-06T00:08:50-05:00  [LIVE pid 15049]
            /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Platform  nisource-interview-4b ccc2e307-4565-4e67-ad15-43d8a5f16f07  since 2026-12-06T10:58:10-05:00  [LIVE pid 56456]
            /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Services  nisource-interview-60 be519fc5-1177-45b9-bb4a-95bd9de63aca  since 2026-12-06T00:09:41-05:00  [LIVE pid 9894]
            /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  UI        nisource-interview-1c c5af47c6-57f6-4ede-9d9c-54ffd735cb2b  since 2026-12-06T11:34:48-05:00  [LIVE pid 1462]
            /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
```
