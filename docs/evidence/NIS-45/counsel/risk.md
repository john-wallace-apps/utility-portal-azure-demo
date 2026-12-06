# NIS-45 counsel: Risk steward (rules mode)

Material: card NIS-45 plan, commit cc7ad31 (lanes.md Services and Data rows, journal append), the
Investigator's report. Read 2026-12-05.

## Position

**Proceed as committed.** No never-exempt finding. The change is a docs line, trivially reversible, and
it reduces risk: three modules that anyone could edit without asking now each need one lane's agreement.

## How it could malfunction (walked)

1. **A class-2 module changes owner.** `services/service-security/` holds the shared audience-AND-role
   check and the problem+json 401/403. Today it is in no row, so by the letter of lanes.md any lane could
   edit it with no one's agreement. After this change, Services owns it and another lane needs Services'
   agreement on the card. Ownership tightens; nothing loosens. The flagged-paths table in
   `card-review.md` §1 already covers it by kind ("JWT validation, role checks ... in every service"),
   so flagged-path rigour (tests with the code, guards proven by deletion) applies whoever owns it.
2. **A Data module depends on a Services-owned module.** `services/payment-processor/` (Data, flagged
   class 3) uses `ServiceTokens.clientCredentials` from service-security for its outbound call to
   `POST /internal/payments:batch` (ProcessorConfig.java:47), and test-support in tests (Investigator,
   "What the material leaves out"). Failure: Services changes ServiceTokens and the payment run starts
   failing auth. Walked through: that fails closed (401, run stops, rows unposted but recoverable by
   rerun under the batch API's idempotency); it does not post twice or lose a row. Data's build and
   tests would fail on the same `services/` reactor build in CI. No finding; recorded so the synthesis
   knows the dependency is cross-lane.
3. **Test keys.** test-support contains `TestIdp` (a test JWKS server). Checked: no `PRIVATE KEY` block
   is committed anywhere under `services/`. Pre-existing and out of scope; noted only because the
   module is now named.
4. **Irreversible parts.** None. No contract, payment, event or secret is touched; a wrong line in a
   table is undone by a commit.

## Ceremony

- **Root refresh** (in the card's Done): CLAUDE.md asks it for `.claude/` changes; lanes.md is under
  `docs/process/`, which sessions read from disk on demand, not at load. A ff-only refresh is cheap
  and harmless; keep it, but it is not a safety step.
- **Telling live holders**: required by CLAUDE.md "Rules change while you run" and cheap; one line to
  Services and Data. Data especially, since its row gained a path it may not know is now written down.
- Counsel itself on an S docs line: the counsel.md tension the Investigator noted (line 38 vs "Not on
  S cards") is the Pragmatist's / Architect's to weigh; from risk, one reader would have been enough.

## NOT DOING

The unaudited paths (`services/.dockerignore`, `services/mvnw`, `.mvn/`, and outside `services/`:
`docs/contracts/`, `docs/adrs/`, `setup/`, `backlog/`) hold no never-exempt mechanism I can reach
step by step: an unowned path risks a collision, not a secret, a bypass, a double post or a leak.
Note: `docs/contracts/` unowned is covered separately by the gated rule that changing a ratified
contract is its own card with John's word. No escalation to John needed.
