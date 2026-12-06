# Services lane handoff: nisource-interview-45 (session 1e951722) → next agent (2026-12-05, Sat 19:30 ET)

main at `161b659` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-services-9d.md`.
Context at hand-off: 32% (`claude-context` gives a percentage only, no token count); why: card end. Next card:
NIS-14 (Account Service: service requests API, outbox relay, results consumer, activity feed). John's word: "yes" to
"Wrap up now? The fresh agent takes NIS-14".

## Read first
- NIS-15 (Account Service billing reads) is merged (PR #16, squash 9d87275). NIS-14 builds on it in the same service.
  Reuse, never copy:
  - `config/SecurityConfig`: add only the /internal/** matcher (AudienceAndRole account-internal + account.internal);
    the decoder already accepts [account-api, account-internal];
  - `web/CurrentAccount`: the one place the account is read;
  - `cis/ServiceAddresses.owned()` (unknown and foreign ids give the identical empty result);
  - `requests/OpenRequests.CLOSED_STATUSES` (the one definition of "open");
  - `web/ProblemAdvice`; the test base `AccountServiceTest` (WireMock CIS, TestIdp, ServiceDatabase).
- NIS-14's card notes carry everything handed over (read them all):
  - the seed switch (account db/seed is not loaded yet);
  - the HTTP-level identical 422 for serviceAddressId;
  - the /internal matcher;
  - "open" = not CONFIRMED or REJECTED;
  - lift Data's NIS-19 outbox relay into a shared module instead of writing a second copy (agreed with Data);
  - UI's NIS-10 counsel items (how request bodies are compared; tell UI if not exact).
- NIS-14 is counselled (M or larger), and its plan goes on the card before code. /me must filter roles to customer
  and ops-admin (Keycloak adds default-roles-demo-utility, offline_access, uma_authorization).
- The `backlog` CLI is not on a tool shell's PATH: `export PATH=/Users/john/.nvm/versions/node/v26.5.1/bin:$PATH`
  before card-lock.
- Read the clock (`date`) for every time you write. I guessed three and had to correct them on the cards.

## John's standing words
- 2026-12-05 on NIS-5: no address or phone in events (ADR-008); rejection reasonText is canned per code.
- 2026-12-05: "yes", the fresh agent takes NIS-14.

## In flight, in order
none. No Services worktree, branch or PR is open. Queue (`tools/board/ready.sh Services`), in order:
1. NIS-14 (service requests API, outbox, results consumer, activity feed);
2. NIS-17 (Mock CIS work-queue consumer, confirm and reject, results publisher, ops reads);
3. NIS-47 (ServiceTokens 403 eviction and legible CIS failure logs; NIS-15 review deferrals; S, unflagged).

## Pending FROM John
none. NIS-41 (CIS contract wording) stays in Later and is gated. NIS-15 adds one item to it: 503 is not listed for
the billing reads (it is in NIS-15's plan and PR notes, not yet on NIS-41's card; add it when NIS-41 is taken).

## Decided or promised TO John
All carded: NIS-47 (two review DEFERs); the NIS-15 GAP (Postgres down → 500, not 503) is on NIS-15's dispositions.

## Running or left behind
- Background: the Services lane stack is UP (upd-services: postgres :17220, kafka :17221, keycloak :17201), plus the
  account-service :17210 and mock-cis :17211 containers built from NIS-15's branch (now the same as main).
  - Keycloak in this stack predates NIS-21 and has NO demo-utility realm; my throwaway copy was deleted.
  - Restart the stack from a Services worktree (`tools/dev/lane-stack.sh down services` then `up services`) to
    import the realm, or load it through the admin API (knowledge base, "Services: calling another service").
  - A stale portal (pid 87191) still serves the deleted ../wt/NIS-16 on :5185. Stopping it was refused by the
    auto-mode classifier, so ask John or let lane-stack's own down/up deal with it.
- Azure resources: none.
- Worktrees: ../wt/NIS-11 (UI), ../wt/NIS-19 (Data), ../wt/NIS-33 (Platform). None is ours.

## Shipped this session
- NIS-15 | PR #16 | Account Service billing reads and address check through the Mock CIS; ServiceTokens in
  service-security; compose wiring.

## Seams and who owes what
- Data: NIS-19 adopts ServiceTokens (told it is on main, with the exchange() rule and the 403 caveat). It uses the
  CIS_* env names. Outbox relay: NIS-19 builds it, and NIS-14 lifts it into a shared module. Services owes nothing now.
- Platform: agreed the CIS_* names; NIS-15 wired account-service into compose. Services owes nothing.
- UI: NIS-9 calls /api/account/summary, /statements and /payments (served). /account/activity is NIS-14's.

## Evidence
- `docs/evidence/NIS-15/drive.md` and `docs/evidence/NIS-15/counsel/*.md`.
- Deletion proofs and both review rounds are on the NIS-15 card.

## Traps and what I got wrong
- A worktree bootstrapped before an .env key existed substitutes an empty value. The first drive's realm got an
  empty client secret, and every call was a 503.
- zsh does not word-split a command held in a variable (`$DC up` fails); spell the command out.
- Two-dot `git diff origin/main` after main moves shows other lanes' board edits; use three dots.
- Spring's token client reports a token endpoint 401 as invalid_token_response (KB, NIS-15 section). The KB line
  "drops the cached token on a 401/403" is wrong for 403 until NIS-47 lands.

## Check me on
- `git merge-base --is-ancestor 9d87275 origin/main`; NIS-15's card file shows `status: Done`.
- `gh pr view 16 --json state` (MERGED); `git worktree list` (no Services worktree).
- `tools/board/ready.sh Services` (NIS-14, NIS-17, NIS-47).
- `curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:17201/realms/demo-utility/.well-known/openid-configuration`
  (404: no realm in the lane Keycloak).

## Roster at hand-off (19:30 ET)
  utility-portal-azure-demo lane roster (/Users/john/.claude-data/utility-portal-azure-demo/lanes.json)
    Coordinator  nisource-interview-9b e7ebf0af-cd7d-4e18-8ef5-61695def8c50  since 2026-12-05T03:03:02-05:00  [LIVE pid 25976]
                 /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
    Data         nisource-interview-3a 5c12fd87-5636-4b58-9074-059dfa993956  since 2026-12-05T13:36:05-05:00  [LIVE pid 82588]
                 /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
    Platform     nisource-interview-6a 97b08187-062e-45bf-8630-4972e4354671  since 2026-12-05T16:16:29-05:00  [LIVE pid 45549]
                 /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
    Services     nisource-interview-45 1e951722-5c6b-4b9a-968f-be71914b0ab1  since 2026-12-05T15:12:49-05:00  [LIVE pid 4371]
                 /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
    UI           nisource-interview-77 36996f4f-6398-483c-9229-af43ce68711f  since 2026-12-05T16:15:57-05:00  [LIVE pid 42751]
                 /Users/john/Desktop/Developer/AppsInc/Code/NiSource-interview
