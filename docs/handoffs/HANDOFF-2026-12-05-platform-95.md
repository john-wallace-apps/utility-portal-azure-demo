# Platform lane handoff: nisource-interview-95 (session d204c74d) → next agent (2026-12-05, Sat 16:10 ET)

main at `dd45b00` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-platform-fa.md`.
Context at hand-off: 31% (`claude-context`, about 310k); why: card end, over the 200k start limit.
Next card: NIS-33 (dev Service Bus namespace, Basic, with the email-outbound queue). John's word,
2026-12-05: "1. yes" to "Wrap up now? The fresh agent takes NIS-33 … and the promised lanes.md card".
Also yours, John's "2. yes": NIS-46 (card-review rule). Both NIS-45 and NIS-46 sit at the queue's BOTTOM;
take them after NIS-33 (or first, they are S: your call, say which to John).

## Read first
1. NIS-33 creates Azure resources: its first `azd up` in a session, and any spend beyond free/trial, is a
   GATED step (CLAUDE.md): John's word first, even though he said to take the card.
2. NIS-45 and NIS-46 change `docs/process/**`: counsel in rules mode, and after merge tell every live lane
   holder and refresh the root (CLAUDE.md "Rules change while you run").
3. The realm and gateway from NIS-21 are the local identity layer; architecture.md §5 is the one home of
   client ids, secret keys and audiences. Don't add a second copy.
4. Stamp card times from `date`. I guessed once (NIS-21's plan, corrected on the card).

## John's standing words
- 2026-12-05 "1. yes": wrap up; the fresh agent takes NIS-33 and the lanes.md card (NIS-45).
- 2026-12-05 "2. yes": adopt the one-guard-at-a-time deletion rule as its own card (NIS-46).
- Earlier, still live (from the previous handoff): agents never `gh pr merge --admin`; Dependabot PR #5
  waits until after the demo; review rounds past 3 need his word; one full stack in market hours, Docker 8 GB.

## In flight, in order
None of Platform's: no Platform branch, worktree or open PR. Queue (`tools/board/ready.sh Platform`):
NIS-33, NIS-22 (observability), NIS-24 (tunnel), NIS-25 (Bicep/azd), NIS-45, NIS-46. Later: NIS-35,
NIS-39, NIS-42 (NIS-21's test-hardening deferrals).

## Pending FROM John
None open. NIS-33's `azd up` will need his word when you get there.

## Decided or promised TO John
- NIS-45: lanes.md Services row gets services/service-security/ and services/test-support/ (promised to Services).
- NIS-46: the card-review.md §1 rule (John "2. yes").
- NIS-42 (Later): NIS-21 review deferrals (real role holders, substring scrub, shell-proof compose, unique
  compose project, redirect path check, log positive control, tools/dev/mvn pipefail race, KB 204→400 fix).

## Running or left behind
- Background: none. The platform lane stack is down; the test Keycloak (upd-nis21-test) is down.
- Azure resources: none.
- Worktrees: wt/NIS-15 (Services), wt/NIS-19 (Data). Not ours.

## Shipped this session
NIS-21 | PR #14 (squash 9d5f366) | demo-utility Keycloak realm, nginx gateway routes/CORS/internal block, VITE_OIDC keys, test-gateway/test-realm, CI `stack` job (not required).

## Seams and who owes what
- Client-credential env names, agreed by Services and Data: CIS_BASE_URL, CIS_TOKEN_URI, CIS_TOKEN_SCOPE,
  CIS_CLIENT_ID, CIS_CLIENT_SECRET (compose maps the secret from `<SVC>_CLIENT_SECRET`). NIS-15 and
  NIS-19 add their own compose lines in their PRs; Platform owes nothing until they land.
- NIS-25 notes: Kafka topics from topics.json locally (today `payments` auto-creates with 1 partition, not 3);
  processor job needs direct 5432 (no PgBouncer txn mode); job exit 1 = retry; SEED=true for life of a seeded DB;
  Mock CIS ingress internal-only.
- NIS-26 notes: Entra audiences are app ID URIs; one JWT_ROLE_CLAIM per env; Azure token source for service
  callers is OPEN (managed identity vs Key Vault-referenced secret) — decide with Services.
- NIS-24: one PORTAL_ORIGIN per stack; the tunnel origin needs a second variable (realm + nginx template).
- NIS-30: demo reset step for PAY-20261204.csv (file_name is UNIQUE) before the live demo (from Data).
- GAP (NIS-21 card): the ui lane stack writes a VITE_OIDC_AUTHORITY no Keycloak serves; UI uses the platform
  stack or a throwaway Keycloak. UI knows.

## Evidence
`docs/evidence/NIS-21/` (counsel reports, guard-proofs/ with README index, drive.md).

## Traps and what I got wrong
- Keycloak runs slow in dev mode (2-3 s per admin call; a fresh import about 2 min). test-realm.sh takes ~2-4 min.
- Python on macOS to `localhost:<docker port>` was flaky (stalls, a stray 401); use 127.0.0.1 for API calls, the
  issuer host only for the browser login (cookies are per host). Details in knowledge-base.md "Local gateway and Keycloak".
- A guard proof that mutates state must restore it: my first realm proof run cascaded (now fixed in test_realm.py).
- `git mv` with an empty target (from a failed `ls | grep`) moves the file to the repo root. The backlog CLI does
  NOT rename a card file when you retitle it; keep the stub's path.
- `rm -rf` of a scratch path was refused by the auto-mode classifier; don't clean up others' scratch dirs.

## Check me on
- NIS-21 Done and on main: `backlog task NIS-21 --plain | head -8`; `git merge-base --is-ancestor 9d5f366 origin/main`.
- Queue: `tools/board/ready.sh Platform 6` (NIS-33 first; NIS-45, NIS-46 last).
- NIS-42 in Later with round-2 additions: `backlog task NIS-42 --plain | tail -8`.
- No Platform PR open: `gh pr list --state open` (only #5 Dependabot at writing).
- No stack containers left: `docker ps --format '{{.Names}}' | grep -E 'upd-platform|nis21'` (empty).

## Roster at hand-off (16:10)
Coordinator nisource-interview-9b, Data nisource-interview-3a, Platform nisource-interview-95 (me),
Services nisource-interview-45, UI nisource-interview-80: all LIVE.
