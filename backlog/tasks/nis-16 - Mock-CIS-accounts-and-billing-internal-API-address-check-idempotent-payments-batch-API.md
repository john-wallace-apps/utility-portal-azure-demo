---
id: NIS-16
title: >-
  Mock CIS: accounts and billing internal API, address check, idempotent
  payments batch API
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:54Z'
updated_date: '2026-12-05 19:33'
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
- [x] #1 The same batch posted twice posts each payment once; the second call reports DUPLICATE for every row (test, guard proven by dropping the key)
- [x] #2 Partial failure in a batch leaves no half-posted row (transaction test)
- [x] #3 Internal endpoints reject a customer token
- [x] #4 Balance (amountDue) = sum of all statements minus sum of all posted payments (running ledger; 128.47 for the demo account). Test with the seed.
- [x] #5 Batch results per NIS-4's cis-internal.openapi.yaml: exactly one result per row, POSTED | DUPLICATE (with original runId/postedOn) | ACCOUNT_NOT_FOUND; >500 rows is 422 for the whole batch
- [x] #6 Internal endpoints accept only audience cis-internal + role cis.internal; a user token on /internal/** is 403 and an internal token on /api/** is 403 (guards proven by deletion)
- [x] #7 Batch: a non-positive amount, or the same paymentId twice in one request, is 422 for the whole batch, with nothing posted (NIS-4 review F1/F2)
- [x] #8 A non-uuid runId in a batch is 422 and a non-uuid run id in a path is 404, never 500; every postedOn (payments, lastPayment, a DUPLICATE's original) is the America/New_York business date (NIS-4 review R2-F4/F7)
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

**Amendments from the Senior Counsel (2026-12-05; these supersede the lines above where they differ).**
- A1. **Batch rows: the INSERT decides both outcomes.** No account pre-check.
  - SQLSTATE 23505 on `payment_pkey` → DUPLICATE; 23503 on `payment_account_id_fkey` → ACCOUNT_NOT_FOUND; anything else is rethrown.
  - The original's run id and postedOn are read AFTER the row's transaction rolls back (an aborted transaction refuses further reads).
  - A test asserts both constraint names (`pg_constraint`). Another proves the precedence: an existing paymentId with a missing account comes back DUPLICATE (FACT to confirm on the first run; if the FK fires first, the code catches both and re-reads, and the plan says so).
  - The batch writes `fileName` → `file_name`.
- A2. **Tests run the production decoder unchanged.**
  - test-support serves the test JWKS over the JDK HttpServer, and `JWT_JWK_SET_URI` points at it.
  - The test key is generated at runtime; no PEM is committed.
  - Startup fails when `JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, the audience settings or `JWT_ROLE_CLAIM` is blank (one test).
  - 401 cases: no token, expired, wrong issuer, unknown signing key. The issuer check is proven by deletion too.
- A3. **Deletion proofs use mixed-claim tokens.**
  - aud `account-api` + role `cis.internal` proves the audience check on `/internal/**`; aud `cis-internal` + no role proves the role check.
  - `/api/**` gets its real gate now: aud `account-api` AND role `ops-admin`. The Mock CIS serves only `/api/ops/**` (account-api yaml), so a valid ops token on a path with no endpoint is 404 and a wrong audience is 403. Delete either check and that 403 becomes 404.
- A4. **Roles from ONE claim path per environment.** `JWT_ROLE_CLAIM` is required, with no two-location default: `realm_access.roles` locally, `roles` in Entra. NIS-21 and NIS-26 are told; a client role refuses safely (403).
- A5. **No input in logs or problem detail.**
  - One 422 mapper for the batch and the address check, from Bean Validation property paths to RFC 6901 pointers, with a fixed message per rule.
  - Unreadable or wrong-type JSON → 422, logging only the exception class.
  - `detail` is never built from an exception message.
  - A test sends a marker string in malformed, wrong-type and invalid fields, and asserts neither the response nor the captured log contains it. The contact and address responses are covered too.
- A6. **Address check returns `services`** from `serviceable_area.services`, an empty list when not serviceable.
- A7. **Contract as test oracle.** Every response in the DB-backed tests is validated against cis-internal.openapi.yaml (networknt, as contracts-java's parity test), from test-support so NIS-15 reuses it. Fallback if the cross-file `$ref`s don't resolve within about an hour: per-type checks of enums and required fields.
- A8. **AC #2 test is the resend.** Inject a DB failure at row k → 5xx; resend the same body → one ledger row per paymentId, earlier rows DUPLICATE with the caller's own runId, POSTED from row k on.
- A9. **Build:** `services/Dockerfile` COPY lines for `service-security` and `test-support` (shared file, own lines), landed early.
- A10. **Docs:** the summary-selection rules go in the mock-cis README as well as the code comment. The Azure assumptions are written down and sent:
  - Entra aud is an app ID URI/GUID and MI tokens may carry the v1 issuer (all from env) → NIS-26;
  - the Azure DB password comes from Key Vault → NIS-34;
  - the Mock CIS ingress is internal-only → Platform.
- A11. **Drive hygiene.** Drop `payment_pkey` only in a Testcontainers database, never the lane stack's. Evidence records decoded claims and status codes, never a raw token or the throwaway client's secret. Spring Security logging stays below DEBUG in committed config.
- **NOT DOING, added:**
  - `/contact` readable by all three cis-internal clients (the contract says "Notification Worker only"; one shared role can't enforce it). If we do nothing: a leaked Payment Processor or Account Service credential can read names and emails; scoping in the Account Service (NIS-14, flagged) is the guard against cross-account reads. To be carded with the "opaque runId vs AC #8 uuid" wording, as a later gated contract-wording card.
  - test-support duplicates Data's `SchemaDatabase`: offered to Data as their card (switch over, delete theirs).
- **Size:** estimate revised to 750–950 code lines (still L). Checkpoint at 900 with one line on the card. The re-plan trigger stays at 1,200, which is above the L band's 1,000: crossing 1,000 also gets a card line.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Services, nisource-interview-58): AC #4 replaced with the ledger balance rule (John, 2026-12-05, via Data on NIS-6). Added the batch-result and caller-identity criteria from NIS-4's counsel (class 2 and 3; John agreed 2026-12-05).

## Senior Counsel — plan (2026-12-05)
Seats: Investigator; User advocate, Risk steward, Architect, Pragmatist (core); Compliance and security (trigger: auth, roles, tokens, customer data). Reports: docs/evidence/NIS-16/counsel/*.md (ride the PR). Plan read at 91c342a.
**Facts.**
- No claim was wrong.
- payment-file.md is still DRAFT (NIS-7); the rule cited from it is also in the ratified cis-internal yaml.
- The Dockerfile copies every module's pom, so the new modules need lines.
- The address result requires `services`.
- A read after a key violation fails inside the aborted transaction.
**Agreement (all seats).**
- The class-3 core is right: the PK is the guard, with a plain INSERT, never ON CONFLICT.
- The whole batch is validated before any write, and each row commits on its own.
- Shared service-security is the right one home for the audience+role rule.
- Read the duplicate's original after rollback.
- Dockerfile lines are in scope.
- `services` goes in the address result.
**Splits.**
- test-support module now vs helpers in mock-cis/src/test (Pragmatist, optional): VALUE, decided now, since NIS-15 is the lane's next card and A2/A7 put reusable code there.
- Test decoder: Risk wants one production factory taking the key source; Security wants a JWKS HTTP server so the production decoder runs unchanged. Not a values split; both close the hole. Took Security's, which is stricter and also exercises the env wiring.
- PK checked before FK (FACT): confirmed by the first test run (A1).
- No safety split.
**Slope.** Flat-to-healthy. The amendments add about 150 lines (oracle test, JWKS server, mixed tokens), delete one read per row, and give no concern a second home.
**Recommendation (taken).** Amendments A1–A11 on the plan.
- Re-frame: none needed; the Architect tested three frames and the plan's held.
- Smallest change: A1 + A3 + A5 (the guards that would otherwise be unproven or leak).
**Dropped.**
- A concurrency test for duplicate posting (Risk: the PG guarantee plus the drop-key proof cover it).
- Per-caller roles for /contact (a contract and realm change; carded as a gap).
- Boot's `jwt.audiences` property (the hand-built validator stays, since it is needed for two audiences on two path groups).
- Adding module paths to lanes.md in this PR (docs/process/** is Platform's and a rule change): asked Platform instead.
**Mechanism.** "Prove the guard by deletion" kept being satisfied by a second guard (role masking audience, a blanket deny). Cheapest fix: one line in card-review.md §1, "each guard's test must fail with ONLY that guard removed: use tokens or inputs that pass every other guard". Offered to Platform; not done here.
changed: test strategy for class 2 (real decoder, mixed-claim tokens, a real /api gate); batch outcome mapping by constraint; log/detail redaction test; contract oracle.
became: plan amendments A1–A11; estimate 750–950 (L).
counsel paid: yes. Three class-2 deletion proofs would have passed with the guard removed, and an address-text log leak was found before code.

2026-12-05 13:45 ET, seam note from NIS-21 (Keycloak realm; Platform, nisource-interview-95): Keycloak's realm_access.roles also carries default-roles-demo-utility, offline_access and uma_authorization. Me.roles allows only customer and ops-admin, so role normalisation must filter the extras out. Client ids and secret env keys: architecture.md §5 once NIS-21 merges.

2026-12-05 ~15:55 (Services, nisource-interview-9d): built, suites green, guards proven. Local suite: `tools/dev/mvn -B -pl mock-cis -am install -f services/pom.xml` gives 45 tests, 0 failures (service-security 3, test-support 4, mock-cis 38: health 2, security 14, billing 8, batch 13, log safety 2), against a real Postgres 16 bootstrapped as Azure and the production JWT decoder reading a local JWKS.
FACT from the counsel, confirmed: the PK is checked before the FK. An existing paymentId with an unknown account is DUPLICATE (PaymentBatchTest.anExistingPaymentIdWinsOverAnUnknownAccount).
Guards proven by deletion, each removed alone with the named tests run (the tests listed are the ones that went red):
- payment_pkey dropped (test DB only) → PaymentBatchTest.theSameBatchTwicePostsEachPaymentOnce: the second send was POSTED, POSTED instead of DUPLICATE, DUPLICATE (a double post).
- AudienceAndRole audience check → SecurityTest.theInternalRoleUnderTheUserAudienceIs403, .anInternalTokenIs403OnApi.
- AudienceAndRole role check → SecurityTest.theInternalAudienceWithoutTheRoleIs403, .aCustomerTokenIs403OnApi.
- ServiceJwt issuer validator (createDefault instead of createDefaultWithIssuer) → SecurityTest.anotherIssuersTokenIs401.
- ServiceJwt decoder audience validator → SecurityTest.aTokenForAnotherServiceIs401.
- PaymentBatchService.checkWholeBatch call → aNonPositiveAmountIs422AndNothingPosted (500 from the DB CHECK), aRepeatedPaymentIdIs422AndNothingPosted (POSTED, POSTED, DUPLICATE).
- ProblemAdvice unreadable-body handler → LogSafetyTest.submittedValuesNeverReachLogsOrProblems (wrong-type body), PaymentBatchTest.aWrongTypeOrUnknownMethodIs422AtItsPointer (400 "Failed to read request").
- Oracle: ContractOracleTest shows it refuses a missing required field, a wrong enum, a bad Money pattern through a cross-file $ref, and a null line2.
Next: drive on the Services lane stack with a real Keycloak token, then the PR.

2026-12-05 ~16:25 (Services, nisource-interview-9d): size crossed the L band, as the plan promised to note. card-size gives 1,012 code / 145 comment / 548 test at 4547770.
- About 366 of the code lines are test helpers in services/test-support/src/main (ContractOracle 142, ServiceDatabase 114, TestIdp 110): test-only code, counted as source because it lives in a library's main folder.
- mock-cis plus service-security is about 646.
- Grew from the counsel's A2/A3/A5/A7: the JWKS server, mixed tokens, the redaction handler and the oracle.
- Below the 1,200 re-plan trigger and the gated ~2x band. Going on to the PR; John told in my next message.
Drive done on the Services lane stack (docs/evidence/NIS-16/drive.md).
- 128.47 summary; payments newest first with NY postedOn; address check ["GAS"].
- First send POSTED / DUPLICATE (original run ...1203, 2026-12-03) / ACCOUNT_NOT_FOUND; resend all DUPLICATE with its own runId.
- 401 without a token; 403 without the role; 403 for an internal token on /api; 404 for an unknown account; 422 for a 0.00 amount.
- 0 log lines with customer data.
Platform told: compose must pass mock-cis its DB and JWT env (it fails fast without it); lines sent.

## Review dispositions — round 1 (5e6ecad..2deabfa)
Reviewer: the `reviewer` agent type (confirmed in this session's agent list).
- F1 A row the ledger can't hold (amount over numeric(12,2), a NUL in fileName, paidOn outside PG's range) passes validation, then gives a 500 on every resend, and later rows never get an outcome (class 3): FIXED in 92e6378.
  - Reproduced first: the new test aRowTheLedgerCannotHoldIs422AndNothingPosted was red with 500.
  - The fix bounds amount to 10 integer digits, fileName to 1-255 printable characters, and paidOn to 1900-01-01..9999-12-31, all whole-batch 422.
  - Guard proven by deletion: with the amount bound removed, the test gets 500 again.
  - Suite at 92e6378: 47 tests, 0 failures. Re-drive below.
- F2 CodeQL #7 java/spring-disabled-csrf-protection (high) at SecurityConfig.java:47: DISMISSED on GitHub as a false positive. Reason, as written there: "Stateless bearer-token API (SessionCreationPolicy.STATELESS, oauth2ResourceServer JWT only): no cookie or session authentication, so a cross-site request carries no credential and CSRF does not apply."
- F3 original.runId comes back lowercase while the top-level runId echoes the request's case: GAP. If we do nothing: a caller that sends an uppercase runId mislabels its own resent rows as duplicates (no double post, no loss). Routed to Data for NIS-19: compare run ids as UUIDs.
- F4 With SEED unset on a once-seeded database, Flyway validation fails at startup: GAP. If we do nothing: SEED must stay true on any database that was ever seeded, or Mock CIS crash-loops. Routed to Platform (NIS-25/26 Container App env).
- F5 A partial failure in ServiceDatabase.ensurePrepared hides the first error behind "role already exists": GAP. If we do nothing: misdirected debugging when the bootstrap breaks. Routed to Data's NIS-40 (moves db-schema-tests onto this helper).
- F6 Size 1,012 code lines: DROPPED (already disclosed on the card, under the trigger).
- F7 The PR text said 45 tests / mock-cis 38, where the actual is 46 / 39: DROPPED; the PR text is corrected at merge (now 47 / 40).
- Inner /code-review items 4-7 and 9: DROPPED for the reviewer's reasons (in the plan's NOT DOING; a midnight-only race; no 204 caller).
- CodeQL: one alert (#7), dismissed as above; none other open.
- examined: range origin/main...2deabfa, 43 files; reviewer.md, code-review.md, card-review.md, nis-implement §3, the card; cis-internal yaml, account-api Money, database.md, payment-file.md; every main source file in the three modules, the tests and docs; mvn verify; /code-review high; two probe tests and a docker build in a scratch clone.
Round 2 next: the delta 2deabfa..92e6378 plus every file it touched.

## Review dispositions — round 2 (2deabfa..bd3f758)
Re-drive after the F1 fix (bd3f758, docs/evidence/NIS-16/drive.md): an over-precision row is a 422 with nothing posted; the corrected batch posts both rows.
- R2-1 The new bounds (10 integer digits, paidOn 1900..9999, fileName 255 printable) are stricter than the contract and payment-file.md: DEFER. ROUTED to Data for NIS-7 (copy the bounds into BAD_AMOUNT/BAD_DATE so the processor quarantines such rows before batching), and added to the later gated contract-wording card with "opaque runId" and "/contact Notification Worker only". If we do nothing: a row past 10 digits or before 1900 stops its run with a 422 naming the row, until a person removes it (no double post, no silent loss).
- R2-2 A blank (spaces-only) fileName now posts: DROPPED (the contract doesn't require a non-blank name; no outcome changes).
- R2-3 The 1900 lower bound and the 255 cap have no test: DROPPED (neither guards a 5xx; the guards that do are proven: the reviewer deleted the paidOn check → 200 and the fileName pattern → 500, and the author deleted the amount bound → 500).
- Inner review items: C1/bidi in fileName, comment wording, leading-zero amounts: DROPPED for the reviewer's reasons. The missing journal line is FIXED in fce-journal commit (see round 3).
- CodeQL: 0 open alerts on refs/pull/13/merge (#7 dismissed in round 1). CI on bd3f758 green.
- examined: range 2deabfa..bd3f758 (4 files); PaymentBatch, PaymentBatchService, PaymentBatchTest, V1 payment DDL, cis-internal batch schema, Money, payment-file.md, drive.md, journal; mvn verify (47/0); /code-review high; three probe runs in a scratch clone.
Round 3 next: the one-line journal delta only.

## Review dispositions — round 3 (bd3f758..fd20c49)
- Correction to round 2's note: the journal line was FIXED in fd20c49 (that note named a placeholder instead of the commit).
- Inner nit 1 (the journal says "Round 2 was clean" although it deferred R2-1): DROPPED (a summary; the card records R2-1 in full).
- Inner nit 2 (R2-1 raised again): DROPPED (already dispositioned, no new evidence).
- R2-1 update: Data confirms NIS-7 (PR #12, commit 08c6813) already caps amounts at 10 integer digits and makes paid_on before 1900 or after today's NY date BAD_DATE in stage 1. The fileName bound is on NIS-19's card. The processor side is covered. The later contract-wording card still carries "opaque runId vs uuid" and "/contact Notification Worker only".
- CodeQL: 0 open on refs/pull/13/merge. CI green at fd20c49.
- examined: range bd3f758..fd20c49 (1 file, 1 line); reviewer docs, the card, journal; mvn verify (47/0); /code-review high; CodeQL alerts; gh pr checks.
## Done — PR #13 squash-merged as 4833afc (2026-12-05)
Shipped:
- services/service-security: shared JWT rules (issuer, audience AND role from one claim path, problem+json 401/403, fail fast on blank settings).
- services/test-support: Postgres bootstrapped as Azure; a local IdP with JWKS, so tests run the production decoder; the OpenAPI response oracle.
- services/mock-cis: the six cis-internal reads and the address check, and POST /internal/payments:batch.
  - The ledger's constraints decide POSTED / DUPLICATE / ACCOUNT_NOT_FOUND.
  - A bad batch, or any row the ledger can't hold, is a whole-batch 422 with nothing posted.
  - Each row commits on its own.
  - Flyway as cis_svc with the SEED switch.
- Dockerfile lines, README, .env.example, journal, knowledge base, counsel and drive evidence.
AC #1–#8 checked. AC #8's path half moved to NIS-17.
Checks: CI green, CodeQL 0 open (#7 dismissed as a false positive).
Local: 47 tests, 0 failures at fd20c49. Driven on the Services lane stack with real Keycloak tokens, plus a re-drive after F1.
Size: planned L (est. 600, revised 750–950) -> actual 1,016 code / 152 comment / 561 test / 23 prose (about 366 of the code is test helpers in test-support/src/main). Over the band's 1,000, under the 1,200 re-plan trigger.
Review: 3 rounds. R1 F1 FIXED (class 3), F2 dismissed, F3–F5 GAPs routed. R2 clean (one DEFER, covered by NIS-7). R3 clean.
Gaps on record (each with its "if we do nothing" above):
- /contact is readable by any cis-internal client;
- SEED must stay true once a database is seeded;
- runId case;
- the ServiceDatabase first-error masking (NIS-40);
- the contract-wording card (opaque runId, /contact), not yet created: Services owes it, and it is gated for John.
Left for John: the throwaway Keycloak realm drive-nis16 in the Services lane stack, and its two secret files in the session scratchpad (removal was blocked by the auto-mode check).
<!-- SECTION:NOTES:END -->
