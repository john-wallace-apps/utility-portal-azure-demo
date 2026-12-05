# Card review: this project's local half

The protocol is the shared `docs/process/shared/code-review.md`: one independent reader per change,
every finding with a failure scenario, a price and a verdict (FIX NOW / DEFER / DROP; only FIX NOW
blocks), written dispositions per round, rounds past 3 only on John's word. This page holds what is
local.

## 1. The never-exempt class and the flagged paths

One occurrence is ruinous, so likelihood never defers it. A finding qualifies by a concrete mechanism,
reachable step by step. At plan time it goes to John (fix in this card, or card it at high); in review,
CONFIRMED with a small fix is FIX NOW, otherwise escalated to John, and nothing lands until he chooses.

1. **A secret** in code, logs, the repo or its history.
2. **Authorization bypass**: a customer reaching another account's data (any endpoint that takes an
   account id from the path, body or query instead of the token), or a non-`ops-admin` reaching an ops
   endpoint or screen.
3. **A payment posted twice, or a row lost without an outcome**: the ledger's unique key, the batch
   API's idempotency, the run's count invariant.
4. **Customer data leaking**: names, addresses or emails across accounts, into logs, or into events.

**Flagged paths** (tests before or alongside the code, guards proven by deletion):

| Path | Why |
|---|---|
| JWT validation, role checks, account scoping in every service | class 2 |
| `services/payment-processor/**`, `POST /internal/payments:batch`, `cis.payment` | class 3 |
| outbox and `processed_event` handling in every service | events lost or applied twice |
| anything that reads or writes `cis.customer_account` or logs request bodies | class 4 |
| `infra/**` identity, Key Vault and network rules; `.github/workflows/**` permissions | classes 1, 2 |

## 2. The reviewer

`.claude/agents/reviewer.md`, spawned by `/nis-implement` step 7. It cannot edit code. It reviews against the card's plan:
code beyond the plan is a finding, a gap listed under NOT DOING is not (unless it is never-exempt).

## 3. Where to look first

- The seam: does the change match the ratified contract exactly (field names, enums, status codes)?
- The flagged paths above.
- **CodeQL**: `gh api "repos/{owner}/{repo}/code-scanning/alerts?ref=refs/pull/<N>/merge&state=open"`.
  Each alert gets a disposition. A real high or critical in the never-exempt class is FIX NOW; a false
  positive is dismissed on GitHub with the reason, and the reason is copied to the card.
- Dependabot alerts the change introduces (a new dependency).
- Local vs Azure: does anything assume localhost, a fixed port, a file path or a connection string?

## 4. Where the record lives

Findings and dispositions go on the card as a dated note per round (the PR links to the card). The
PR's description carries a one-line review summary.

## 5. When it runs

Every PR, including docs-only PRs that change a contract or a rule. Board-only commits are not
reviewed.
