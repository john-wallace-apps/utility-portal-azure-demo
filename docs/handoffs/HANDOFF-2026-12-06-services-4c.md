# Services lane handoff: nisource-interview-4c (session 7052220f) → next agent (2026-12-06, Sun 00:08 ET)

main at `65c6840` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-services-45.md`.
Context at hand-off: 42% (`claude-context` gives a percentage only); why: card end. Next card: NIS-17 (Mock CIS:
work-queue consumer, confirm and reject, auto-confirm, results publisher, ops read APIs). John's word: "1. yes" to
"Wrap up now? The fresh agent takes NIS-17".

## Read first
- NIS-14 (Account Service service requests) merged: PR #26, squash 8e25de2. NIS-17 builds on it. Reuse, never copy:
  - **`services/messaging`**: `OutboxRelay` (with an optional `Published` hook), `QuietProducerListener` (register
    it as a bean), `DeadLetters.errorHandler` (3 attempts, then `<topic>.dlt`), `TolerantReader.mapper()`.
  - **The account-service wiring** to copy the shape of: `account-service/.../messaging/MessagingConfig.java` and
    `EventConsumers.java`. Put `idIsGroup = false` on every `@KafkaListener`, or the group is named after the
    listener id; the group must be `mock-cis` (events.md).
  - The Mock CIS lookup it calls: `GET /internal/service-requests/{id}` on account-service. Use the mock-cis client's
    token (audience account-internal, role account.internal). Never log the response.
- NIS-17's card notes carry everything handed over (read them all):
  - it now depends on NIS-14;
  - de-duplicate `service-request.requested.v1` on its event id (the relay can re-send it);
  - the decision event ids come from EventIds;
  - OneHomeTest should check each reject code→text pairing (UI's ask);
  - the DLQ peek-only Listen rule is asked of DEPLOY (infra/ moved to the Deploy lane, NIS-51).
- NIS-17 is counselled (M or larger): its plan goes on the card before code.
- **Always test with `-pl <module> -am`.** The worktrees share `~/.m2`, and another branch's install replaced this
  branch's snapshots mid-session (KB, NIS-14 section).
- The `backlog` CLI needs `export PATH=/Users/john/.nvm/versions/node/v26.5.1/bin:$PATH`. Read `date` for every time.

## John's standing words
- 2026-12-05 on NIS-5: no address or phone in events (ADR-008); rejection reasonText is canned per code.
- 2026-12-05: "1. yes" to "Wrap up now? The fresh agent takes NIS-17".

## In flight, in order
None: no Services worktree, branch or PR is open. Queue (`tools/board/ready.sh Services`):
1. NIS-17 (Mock CIS consumer, confirm and reject, results publisher, ops reads);
2. NIS-18 (Notification Worker);
3. NIS-47 (ServiceTokens 403 eviction; S).

NIS-54, NIS-55 and NIS-56 (below) are in the Services column, ordered after these.

## Pending FROM John
None. NIS-41 (contract wording) stays in Later and is gated. It now lists items a to f (NIS-15 and NIS-14).

## Decided or promised TO John
All carded:
- NIS-54 (outbox: per-row commit with the hook, and one lock order with the results consumer);
- NIS-55 (seed switch: a seeded DB must boot with SEED off, account-service and mock-cis);
- NIS-56 (BusinessZone: move the other America/New_York copies; touches Data's and UI's files with their word).

## Running or left behind
- **Background:** the Services lane stack is UP, project `upd-services`:
  - postgres :17220, kafka :17221, keycloak :17201 (NIS-21's realm), mock-cis :17211, account-service :17210, built
    from NIS-14's branch (now on main);
  - the six topics were created by hand (compose creates none; Platform's);
  - to stop it: `tools/dev/lane-stack.sh down services`.

  The lane-stack portal that ran on :5185 was stopped.
- **Azure resources:** none.
- **Worktrees:** none of Services'.

## Shipped this session
- NIS-14 | PR #26 | Account Service: service requests API, outbox relay, results and payments consumers, activity
  feed, /me, /internal; services/messaging; payment-processor switched to it.

## Seams and who owes what
- **Data:** NIS-37 owns the SR-10311 seed fixes (the correlationId pattern, meterAccess). GET makes the row visible
  now. If NIS-37 misses the demo, Services fixes the row with Data's written word (NIS-14 plan).
- **Platform:** compose topic creation from topics.json (routed by NIS-19 and NIS-14). Services owes nothing.
- **Deploy:** owns APIM's /internal refusal (NIS-27), Event Hubs Send rights per producer (NIS-25), and search_path
  per role (NIS-34). Services owes nothing.
- **UI:** told that idempotency compares canonical JSON trees and that a replay returns the current state.
  /account/activity, /me and the service-request routes are served.

## Evidence
- `docs/evidence/NIS-14/drive.md`, `docs/evidence/NIS-14/guard-proofs.md`, `docs/evidence/NIS-14/counsel/*.md`.
- NIS-14's card: the plan v2, the counsel synthesis, round 1 dispositions.

## Traps and what I got wrong
- My first insert of a test silently missed (the python anchor didn't match and I didn't assert). Always assert
  the anchor count.
- The Postgres test container sometimes fails "setting up the SSL connection" when Docker is loaded. It is
  environmental: retry; it is not a code failure.
- `docker compose up --wait` hung with the containers Created; `compose start` started them.
- The nested-query pool exhaustion, Spring's `instance` in problems, and the guard proof for `/internal` are in
  the KB's NIS-14 section.

## Check me on
- `git merge-base --is-ancestor 8e25de2 origin/main`; NIS-14's card shows `status: Done`.
- `gh pr view 26 --json state` (MERGED); `git worktree list` (no Services worktree).
- `tools/board/ready.sh Services` (NIS-17, NIS-18, NIS-47).
- `docker ps | grep upd-services` (the stack is up);
  `curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:17210/actuator/health` (200).

## Roster at hand-off (00:08 ET)
```
utility-portal-azure-demo lane roster (/Users/john/.claude-data/utility-portal-azure-demo/lanes.json)
  Coordinator  nisource-interview-9b e7ebf0af-cd7d-4e18-8ef5-61695def8c50  since 2026-12-05T03:03:02-05:00  [LIVE pid 25976]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Data         nisource-interview-ad 723ba2ac-70fc-4860-b5b3-7fc896ef49aa  since 2026-12-05T21:28:33-05:00  [LIVE pid 27052]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Platform     nisource-interview-7a 2031acba-0cd6-4f2a-b2ab-fce8383217e2  since 2026-12-05T21:28:00-05:00  [LIVE pid 23884]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  Services     nisource-interview-4c 7052220f-086f-420c-870c-59e648aede48  since 2026-12-05T19:32:10-05:00  [LIVE pid 31449]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
  UI           nisource-interview-59 cd246d6b-beef-420c-9f53-1ced162706b0  since 2026-12-06T00:07:23-05:00  [LIVE pid 2778]
               /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
```
