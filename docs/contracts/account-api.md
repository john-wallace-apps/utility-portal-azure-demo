# HTTP API contracts

**Status:** RATIFIED by NIS-4 (2026-12-05). The UI lane restated it on the card, the Senior Counsel
reviewed it, and John decided. **The source of truth is the yaml:**

- [`contracts/account-api.openapi.yaml`](../../contracts/account-api.openapi.yaml): everything the
  gateway publishes under `/api` (customer operations on the Account Service, ops operations on the
  Mock CIS). APIM imports this file (NIS-27); the portal generates its types and mocks from it.
- [`contracts/cis-internal.openapi.yaml`](../../contracts/cis-internal.openapi.yaml): the Mock CIS's
  service-to-service endpoints under `/internal`. Never imported into the gateway or read by the
  portal; the file boundary is the publication boundary.

A change to either is its own card, a gated step, with the same restatement and counsel review.
This page explains the rules; where it and the yaml differ, the yaml wins and this page is the bug.

## Why OpenAPI 3.0.3, not 3.1

APIM imports 3.1 as "import-compatible only" (3.1 constructs are ignored or downgraded); 3.0.x gets
full fidelity (Microsoft Learn, "API import restrictions", checked 2026-12-05). APIM also **ignores
OpenAPI `security` on import**, so roles are written as `x-required-role` on every operation (a lint
rule enforces it), enforced by an APIM policy in Azure and by every service itself.

## Rules every operation obeys

- **Account from the token.** Customer operations act on the account in the validated token's account
  claim: default name `account_id`, set by configuration (`ACCOUNT_CLAIM`), because Entra may emit it
  under another name. An administrator sets it in the identity provider; users can never edit it. If
  Entra cannot carry it, the Account Service maps `oid` to the account server-side, never from a
  client value. No path, query or body field carries an account id on a customer operation.
- **Fail closed.** No account claim, or no `customer` role: 403 on customer operations. No
  `ops-admin`: 403 on ops operations. Another account's resource, or a malformed id: **404**, never
  403, so ids cannot be probed.
- **Audiences.** User tokens carry audience `account-api`; service tokens carry an internal audience
  (`cis-internal`, `account-internal`). A user token on `/internal/**` is 403; a service token on
  `/api/**` is 403. The table of audiences, roles and the clients holding them is architecture.md §5.
- **Idempotent submit.** `POST /api/service-requests` needs an `Idempotency-Key` (UUID), scoped per
  account: the same key and body returns the original 202 and body; the same key with a different
  body is 409; a missing or malformed key is 400. The portal makes one key per reviewed body.
- **Errors** are RFC 9457 problem details; 422 carries `errors[]` of `{pointer, message}` with an RFC
  6901 pointer into the request body. `detail` and messages never echo submitted values.
- **Formats.** Money is a decimal string with two places. Calendar dates are `YYYY-MM-DD`
  (`format: date`), never timestamps; timestamps are RFC 3339 UTC.
- **Correlation.** Every response carries `traceparent`; a request's `correlationId` is its W3C trace
  id, shown as the support reference.

## What the screens call

| Screen | Operations |
|---|---|
| App bar | `GET /me` (name, givenName, email from token claims; roles normalised; accountId null for ops users) |
| Overview | `GET /account/summary`, `GET /account/activity` (a `oneOf` on `kind`: REQUEST, PAYMENT, BILL; data, no display copy) |
| Billing | `GET /account/summary`, `GET /account/statements`, `GET /account/payments` |
| Wizard | `GET /account/service-addresses`, `POST /addresses/check`, `POST /service-requests` |
| Status | `GET /service-requests/{id}`: four timeline steps, the last CONFIRMED or REJECTED; the stop address is echoed resolved |
| Ops work queue | `GET /ops/work-queue`, `POST /ops/work-queue/{id}/confirm`, `.../reject` (409 once decided), `GET`/`PUT /ops/settings` |
| Ops payment runs | `GET /ops/payment-runs`, `GET /ops/payment-runs/{runId}/quarantine`, `GET /ops/dead-letters/summary` |

`amountDue` is the account balance as `database.md` defines it (all statements minus all posted
payments). There is no request-list endpoint and no paging cursor (`limit` only).

## Internal endpoints

| Path (under `/internal`) | Caller |
|---|---|
| `GET /accounts/{id}/summary`, `/statements`, `/payments`, `/service-addresses` | Account Service |
| `POST /addresses/check` | Account Service |
| `GET /accounts/{id}/contact` | Notification Worker (name and email; never logged) |
| `POST /payments:batch` | Payment Processor |

**The payments batch (class 3)** returns exactly one result per row: `POSTED`, `DUPLICATE` (the ledger
is never touched; `original` names the posting's run, null for seeded history, and date) or
`ACCOUNT_NOT_FOUND`. The processor removes repeats within the whole file before batching
(quarantined as `DUPLICATE_PAYMENT_ID`), so a `DUPLICATE` naming its own run can only be a resend of
a row it already sent (a lost response) and counts as posted; the same id twice in one request is
422. More than 500 rows, or a malformed row, is 422 for the whole batch with nothing posted. Each row
commits on its own, so a 5xx or timeout is safe to resend. Run ids are opaque (uuids).

## Generated portal code

`apps/portal/scripts/gen-api.mjs` (run by `predev`, `prebuild`, `pretest`, `pretypecheck`) writes
`src/api/generated/schema.ts` (openapi-typescript) and `mocks.ts`: every operation's named examples,
one MSW handler per operation answering its default example (the example named `default`, else the
first-listed 2xx example: `getMe` serves `customer`, `checkAddress` serves `serviceable`; the order
in the yaml is part of the contract), and `respondWith(op, name)` for tests.
The output is gitignored. `npm run lint:api` (Redocly, `contracts/redocly.yaml`) runs in `prebuild`,
so CI's portal job lints every PR.
