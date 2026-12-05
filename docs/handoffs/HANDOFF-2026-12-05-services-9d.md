# Services lane handoff: nisource-interview-9d (session f3cfcd54) → next agent (2026-12-05, Sat 15:12 ET)

main at `7ac17d6` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: `docs/handoffs/HANDOFF-2026-12-05-services-58.md`.
Context at hand-off: 32% (`claude-context`); why: card end. Next card: NIS-15 (Account Service billing reads
and address check through the Mock CIS). John's word: "1. yes" to "Wrap up now? The fresh agent takes NIS-15".

## Read first
- NIS-16 (Mock CIS internal API and payments batch) is merged (PR #13, 4833afc). NIS-15, NIS-14 and NIS-17
  build on what it added; reuse it, never copy it:
  - `services/service-security` (ServiceJwt, AudienceAndRole, ProblemResponses): the one home of the token rule;
  - `services/test-support`: ServiceDatabase (Postgres bootstrapped as Azure), TestIdp (real tokens plus a JWKS,
    so tests run the PRODUCTION decoder), ContractOracle (responses checked against the yaml);
  - the mock-cis tests' `MockCisTest` base is the pattern for an Account Service base.
- Deletion proofs must use tokens that pass every OTHER guard (mixed claims). The counsel caught three proofs
  that a second guard masked. See the knowledge base, "Services: JWT guards and their proofs (NIS-16)".
- Env names are agreed with Platform and on the NIS-16 card and in the mock-cis README:
  - JWT_ISSUER_URI, JWT_JWK_SET_URI, JWT_ROLE_CLAIM (one path, realm_access.roles locally; required);
  - CIS_INTERNAL_AUDIENCE, USER_AUDIENCE;
  - CIS_DB_URL, CIS_DB_USER, CIS_DB_PASSWORD, SEED.
  NIS-21 (Platform) wires them into compose. Keycloak client ids and secrets (ACCOUNT_SERVICE_CLIENT_SECRET, …)
  get their home in architecture.md §5 with NIS-21. The Account Service's client-credentials env for calling
  the CIS is NIS-15's to name; tell Platform the names.
- NIS-15 order: NIS-15, then NIS-14, then NIS-17 (NIS-17 calls NIS-14's lookup; it builds against the yaml with
  WireMock, and its card says so). NIS-18 waits on NIS-33 (Platform's dev Service Bus).
- Host runs need JDK 21 (`/usr/libexec/java_home -v 21`). A host service against the lane Postgres took 208 s to
  start; the Testcontainers suite starts in about 14 s.

## John's standing words
- 2026-12-05 on NIS-5: no address or phone in events (ADR-008); rejection reasonText is canned per code; no NIS-4
  change for original.postedAt (NIS-19 uses the fallback).
- 2026-12-05: "1. yes", the fresh agent takes NIS-15.

## In flight, in order
none. No Services worktree, branch or PR is open.

## Pending FROM John
none now. NIS-41 (CIS contract wording: batch 422 rules, uuid runId, /contact callers) is in Later and GATED
(a ratified contract change) whenever it is taken.

## Decided or promised TO John
All carded:
- NIS-16's closing note (gaps, each with its "if we do nothing");
- NIS-41 (contract wording);
- NIS-14 notes: UI's NIS-10 counsel items; the plan must say how request bodies are compared, and tell UI if
  the comparison is not exact;
- NIS-17 AC #10 (non-uuid run id in a path → 404, moved from NIS-16);
- NIS-18 note: one demo drop is about 1,842 emails, so decide at plan time.

## Running or left behind
- Background: the Services lane stack is UP (postgres :17220, kafka :17221, keycloak :17201; the portal :5185 was
  started from NIS-16's now-removed worktree). Stop with `tools/dev/lane-stack.sh down services` from a Services
  worktree, or reuse it. The throwaway realm is deleted.
- Azure resources: none.
- Worktrees: `../wt/NIS-21` (Platform), `../wt/NIS-7` (Data). Neither is ours.

## Shipped this session
- NIS-16 | PR #13 | Mock CIS reads, address check, idempotent batch; shared service-security and test-support.

## Seams and who owes what
- Platform: lanes.md row for service-security/ and test-support/ (their small card after NIS-21); compose env for
  mock-cis (in NIS-21's branch); SEED must stay true on a seeded database (sent for NIS-25/26). Services owes
  nothing here.
- Data: NIS-40 (move db-schema-tests onto ServiceDatabase; keep the extra-role hook and the non-superuser
  bootstrap; fix first-error masking). NIS-7 already enforces the batch bounds in stage 1. NIS-19 should compare
  run ids as UUIDs (sent). Services owes nothing.
- Platform's NIS-21 note: Keycloak's realm_access.roles also carries default-roles-demo-utility, offline_access
  and uma_authorization. NIS-14's /me must filter roles to customer and ops-admin.

## Evidence
`docs/evidence/NIS-16/counsel/*.md`, `docs/evidence/NIS-16/drive.md`; deletion proofs and dispositions on the NIS-16 card.

## Traps and what I got wrong
- A rebase of a pushed branch hit append conflicts in journal and knowledge-base: keep both sides. Push the
  rebased branch with --force-with-lease, and check the PR head moved.
- I first wrote a placeholder commit id in a disposition (corrected in round 3). Name the real sha.
- The root checkout has no .env; the Keycloak admin placeholder is in .env.example.

## Check me on
- `git merge-base --is-ancestor 4833afc origin/main`; `backlog task NIS-16 --plain | grep Status` (Done)
- `tools/board/ready.sh Services` (NIS-14, NIS-15, NIS-17 ready)
- `gh pr view 13 --json state` (MERGED); `git worktree list` (no Services worktree)
- `tools/dev/mvn -B -q -pl mock-cis -am verify -f services/pom.xml` (47 tests green)

## Roster at hand-off (15:12 ET)
  Coordinator  nisource-interview-9b e7ebf0af-cd7d-4e18-8ef5-61695def8c50  since 2026-12-05T03:03:02-05:00  [LIVE pid 25976]
  Data         nisource-interview-3a 5c12fd87-5636-4b58-9074-059dfa993956  since 2026-12-05T13:36:05-05:00  [LIVE pid 82588]
  Platform     nisource-interview-95 d204c74d-8bb4-42ae-a829-ba3f63b139a1  since 2026-12-05T13:33:56-05:00  [LIVE pid 17852]
  Services     nisource-interview-9d f3cfcd54-7a9a-493f-97c9-529dca465bb2  since 2026-12-05T13:23:47-05:00  [LIVE pid 75549]
  UI           nisource-interview-92 8acbb12a-91a7-4435-852b-fd7102109fa0  since 2026-12-05T13:23:52-05:00  [LIVE pid 60685]
