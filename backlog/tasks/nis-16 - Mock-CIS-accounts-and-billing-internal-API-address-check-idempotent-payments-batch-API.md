---
id: NIS-16
title: >-
  Mock CIS: accounts and billing internal API, address check, idempotent
  payments batch API
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-05 18:32'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-6
priority: medium
ordinal: 5000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: flagged. Counsel: yes. Plan on this card before code.

The legacy system of record stand-in. Internal endpoints only (client-credentials auth, not routed by the gateway). `POST /internal/payments:batch` takes up to 500 rows and returns POSTED or DUPLICATE per row; the ledger's primary key on payment_id is the guard (never-exempt class 3).
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 The same batch posted twice posts each payment once; the second call reports DUPLICATE for every row (test, guard proven by dropping the key)
- [ ] #2 Partial failure in a batch leaves no half-posted row (transaction test)
- [ ] #3 Internal endpoints reject a customer token
- [ ] #4 Balance (amountDue) = sum of all statements minus sum of all posted payments (running ledger; 128.47 for the demo account). Test with the seed.
- [ ] #5 Batch results per NIS-4's cis-internal.openapi.yaml: exactly one result per row, POSTED | DUPLICATE (with original runId/postedOn) | ACCOUNT_NOT_FOUND; >500 rows is 422 for the whole batch
- [ ] #6 Internal endpoints accept only audience cis-internal + role cis.internal; a user token on /internal/** is 403 and an internal token on /api/** is 403 (guards proven by deletion)
- [ ] #7 Batch: a non-positive amount, or the same paymentId twice in one request, is 422 for the whole batch, with nothing posted (NIS-4 review F1/F2)
- [ ] #8 A non-uuid runId in a batch is 422 and a non-uuid run id in a path is 404, never 500; every postedOn (payments, lastPayment, a DUPLICATE's original) is the America/New_York business date (NIS-4 review R2-F4/F7)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
**Still wanted?** Yes. If we do nothing, NIS-15 (billing reads), NIS-17 (work queue) and NIS-7's payment processor have no system of record to call, and the demo's balance and payment-posting story has no backend. It is the lane's next card by John's word ("1. yes", 2026-12-05).

**Scope.** The Mock CIS serves the six `cis-internal.openapi.yaml` operations (summary, statements, payments, service-addresses, contact, address check) plus `POST /internal/payments:batch`, over the `cis` schema NIS-6 ratified, behind JWT validation that admits only `cis-internal` + `cis.internal` on `/internal/**`. Done means: AC #1–#8 are checked (AC #8's path half moves to NIS-17, below); Testcontainers tests pass, with each guard proven by deletion; and the endpoints have been driven on the Services lane stack with a real Keycloak client-credentials token.

**The goal it serves.** The Monday demo's billing and payment-posting path (PRD: balance, payment history, the nightly payment file). It is the class-3 core: a payment posts once and every row gets an outcome.

**Approach.**
- `services/service-security` (new library module; Account Service reuses it in NIS-14/15):
  - a `JwtDecoder` from `JWT_ISSUER_URI` / `JWT_JWK_SET_URI`, validating the issuer, expiry and that `aud` holds one of the service's configured audiences;
  - roles read from configurable claim paths (`JWT_ROLE_CLAIMS`, default `realm_access.roles,roles`: Keycloak and Entra);
  - an `AuthorizationManager` "audience X AND role Y";
  - problem+json 401/403 handlers.
- `services/mock-cis` security chain:
  - `/internal/**` requires aud `CIS_INTERNAL_AUDIENCE` (default `cis-internal`) and role `cis.internal`;
  - `/api/**` requires aud `USER_AUDIENCE` (default `account-api`) and is otherwise denied until NIS-17 adds the ops endpoints;
  - `/actuator/health/**` is open; anything else is denyAll.
- Persistence: `spring-boot-starter-jdbc` + `JdbcClient`, explicit SQL, no JPA.
  - Flyway as `cis_svc` per database.md: `schemas=cis`, `create-schemas=false`, and `db/seed` added when `SEED=true`.
  - Env: `CIS_DB_URL`, `CIS_DB_USER`, `CIS_DB_PASSWORD`; Hikari max 5.
- Reads (one controller and one repository):
  - an unknown or malformed account id is 404;
  - `amountDue` = sum(statement.amount) − sum(payment.amount), two places (negative = credit);
  - `postedOn` = `(posted_at AT TIME ZONE 'America/New_York')::date` in SQL, in every place it appears;
  - lists are newest first.
  - Summary rules the contract leaves open (CIS behaviour, not contract):
    - `serviceAddress` is the lowest-id active address, else the lowest-id address;
    - `service.status` is ACTIVE when the account is ACTIVE and an active address exists;
    - `dueDate` is the newest statement's due date when amountDue > 0, else null;
    - `lastPayment` is the newest by `posted_at`, else null.
- Address check: validates `Address` per the schema (422 with pointers, never echoing values); serviceable when the 5-digit postal prefix is in `serviceable_area`.
- Batch (`PaymentBatchService`):
  1. **Validate the whole request first.** 422 for the whole batch, nothing posted, when: rows > 500 or 0; `runId` is not a uuid; a row breaks the schema (paymentId pattern, accountId, Money, currency USD, date, method); the amount is ≤ 0; or a paymentId repeats in the request. The body is malformed JSON → 422 too. `errors[]` pointers look like `/payments/3/amount`.
  2. **Then each row in its own transaction** (`TransactionTemplate`):
     - account missing → `ACCOUNT_NOT_FOUND`;
     - else a plain `INSERT`. A `DuplicateKeyException` on `payment_pkey` → read the original's `run_id` and NY `postedOn` → `DUPLICATE`, ledger untouched.
     - **The primary key is the guard, not a pre-check**, so a concurrent resend cannot double-post.
     - One result per row, in request order.
  3. **A failure mid-batch** (a DB error on row k) is a 5xx with rows < k committed and row k onward not written. The contract says each row commits on its own and a resend is safe, so AC #2's "no half-posted row" holds: a row is one INSERT, and the resend turns earlier rows into DUPLICATE with the caller's own runId.
- `services/test-support` (test-scope library):
  - `ServiceDatabase`: Postgres 16 Testcontainer prepared as database.md's Bootstrap (logins, then the real `local/postgres/bootstrap.sql`);
  - `TestTokens`: an RSA key, and minting tokens with chosen iss/aud/roles/exp.
  - The app's decoder is swapped for one built from the test key but **with the same service-security validators**, so the guards under test are the real ones.
- Docs: the env names in `.env.example` (a Platform path) and in mock-cis's README section. Platform is told the env names for the compose service (below). Plus the journal and the knowledge base.

**Options considered.**
1. Security inline in mock-cis, extracted when the Account Service needs it. Rejected: the Account Service needs the same rule within days, and extracting later is moving a guard on a flagged path (a re-proof).
2. **Shared `service-security` now.** Chosen: one holder of the claim normalisation and audience rule.
3. `ON CONFLICT DO NOTHING` for the batch insert. Rejected for a plain INSERT + catch: with ON CONFLICT, dropping the key makes the insert error rather than double-post, so "prove the guard by dropping the key" would not show the class-3 failure it guards against.

**Reversibility.** No contract or schema change; the `cis` schema is NIS-6's, untouched. The ledger rows written in the demo are append-only and seeded data is idempotent. The service-security module's env names become a cross-card convention (Account Service, Platform's compose and Container Apps settings), so they are chosen once here and written in `.env.example`.

**What already knows this.**
- Sources: `cis-internal.openapi.yaml` and `account-api.openapi.yaml` (shapes, status codes, batch rules); `database.md` (balance rule, postedOn rule, Flyway wiring); architecture §5 (audiences, roles, one client per audience); `payment-file.md` (the caller removes in-file repeats; its effect on DUPLICATE).
- Holds or decides:
  - `cis.payment` PK (double posting);
  - `cis.payment` CHECKs (amount > 0, id pattern, method);
  - the FK to `customer_account` (account existence);
  - the seed header (pinned values, 128.47).
  - The batch's pre-validation repeats the CHECKs on purpose, so a bad row is a whole-batch 422 and never a mid-batch 5xx; the DB constraints stay as the backstop.
- Inherited rules:
  - the never-exempt class 2/3/4;
  - "malformed id is 404";
  - "detail never echoes submitted values";
  - Flyway as the owning login;
  - log ids only.

**Forest signals and grade.** The forest tool is not adopted here. By hand: mock-cis has only scaffold commits, so there is no hotspot. Concerns:
- the audience/role rule: held by architecture §5 and the new service-security (Account Service will reuse it, not copy it);
- the payment-duplicate rule: the PK, plus the caller's in-file check (payment-file.md, NIS-7).

Grade MINOR (several holders of the identity rule, with no measured half). Answered here by one module.

**Debt.**
- Adds: summary-selection rules that live only in the CIS code (named in the plan and in a code comment); and a second copy of the DB bootstrap steps in test-support beside db-schema-tests' `SchemaDatabase` (Data's test-only module). If we do nothing: two test bootstraps to change together if bootstrap.sql's calling convention changes; both run the same real bootstrap.sql, so drift shows as a test failure.
- Removes: the need for NIS-14/15/17 to write their own JWT and Testcontainers setup.

**NOT DOING.**
- AC #8's "non-uuid run id in a path → 404": the only run-id path is `/api/ops/payment-runs/{runId}/quarantine`, which NIS-17 builds. I add it to NIS-17 as an AC. If we do nothing: nothing in this card; NIS-17 carries it.
- The `/api/ops/**` endpoints (NIS-17). Here `/api/**` only gets the audience gate.
- Compose env for the mock-cis container (`docker-compose.yml` is Platform's path). I drive on the host against the Services lane stack's Postgres and Keycloak, and send Platform the env names. If we do nothing: the all-profile mock-cis container does not reach its DB until Platform wires it.
- The Keycloak realm and clients (NIS-21). For the drive I create a throwaway client in the lane's Keycloak through its admin API, never committed. If we do nothing: the drive uses a hand-made client, and NIS-21 makes the real one.
- An account with no service address at all: a 500 problem (not reachable with the seed). If we do nothing: a summary for such an account fails visibly, never with wrong data.
- Rate limiting and payload-size limits beyond the 500 rows (APIM's job in Azure; this API is internal only).

**The way out.** Not user-facing. A refused batch is a 422 whose pointers name every bad field, with nothing posted, so the caller fixes and resends. A 5xx is safe to resend unchanged (per row). A refused token is a problem+json 401/403.

**Other handlers on the same event.** None: no input handling.

**Conflicts with the project's principles.** None found:
- Azure: the same image runs locally and in Azure, with the JWKS/issuer/audience from env, so Entra works by configuration.
- Brand: fake brand and seed data only.
- Contracts: no contract change.

**For the implementer.**
- class 3: the PK is the guard (plain INSERT, catch the duplicate on `payment_pkey` only, never a broad catch); one result per row, in request order; whole-batch 422 posts nothing.
- class 2: audience AND role, both; a user token on /internal is 403; an internal token on /api is 403; no token is 401; fail closed on a missing claim.
- class 4: never log request or response bodies; contact and address payloads are never logged (a test on captured log output); `detail` never echoes input.
- Secrets: no secret literal (DB and Keycloak secrets from env; test passwords random per run).
- Prove by deletion, recording each on the card: drop `payment_pkey` → AC #1 test fails; remove the audience check → user-token test fails; remove the role check → role test fails; remove the whole-batch pre-validation → the 422-nothing-posted test fails.

**Size band.** L (301–1,000 code lines). Estimate about 600: service-security ~150, mock-cis ~350, test-support ~120. Tests are reported beside the band.

**Re-plan trigger.** 1,200 code lines (about 2x the estimate, within the L band's gate), or review not converging by round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-58): AC #4 replaced with the ledger balance rule (John, 2026-12-05, via Data on NIS-6). Added the batch-result and caller-identity criteria from NIS-4's counsel (class 2 and 3; John agreed 2026-12-05).
<!-- SECTION:NOTES:END -->
