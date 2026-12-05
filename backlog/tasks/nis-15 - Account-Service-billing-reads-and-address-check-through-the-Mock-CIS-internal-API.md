---
id: NIS-15
title: >-
  Account Service: billing reads and address check through the Mock CIS internal
  API
status: Done
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-05 21:27'
labels:
  - sat
dependencies:
  - NIS-4
  - NIS-6
priority: medium
ordinal: 4000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Lane: Services. Risk flag: flagged. Counsel: yes (planned L; synthesis in the notes). Plan on this card before code.

`GET /api/account/summary`, `/statements`, `/payments`, `/service-addresses` and `POST /api/addresses/check`, served by calling the Mock CIS internal endpoints with a client-credentials token. WireMock stands in for the CIS in tests until the CIS card lands.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Every billing read is scoped to the token's account (test)
- [x] #2 CIS unavailable returns a problem response the portal can show, not a 500 stack trace
- [x] #3 Contract tests against the OpenAPI spec
- [x] #4 The service-address ownership lookup gives the identical empty result for an unknown serviceAddressId and another account's, and asks the CIS only for the token's account (no existence oracle; NIS-4 review F9). The HTTP-level identical 422 is NIS-14's, on its POST (counsel 2026-12-05)
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
Plan (2026-12-05 15:50 ET, Services, nisource-interview-45). Counselled: the plan sizes at L, above the card's S (counsel.md: every card M or larger).

**Still wanted?** Yes. Without it the Overview, Billing and Wizard screens have no backend, and NIS-14 (service requests) has no service-address lookup.

**Scope.** The Account Service serves five customer operations (contracts/account-api.openapi.yaml): GET /api/account/summary, /api/account/statements, /api/account/payments, /api/account/service-addresses and POST /api/addresses/check. The account always comes from the token. Each operation calls the Mock CIS internal API (cis-internal.openapi.yaml) with a client-credentials token. Done means:
- all four AC hold;
- the WireMock tests run the production JWT decoder (TestIdp) and the real Postgres (ServiceDatabase);
- the service is driven on the Services lane stack with real Keycloak tokens against the real Mock CIS.

**Approach** (all in services/account-service, plus one small test-support addition):
1. **Security** (`config/SecurityConfig`), the same shape as mock-cis's and reusing service-security:
   - the decoder is `ServiceJwt.decoder(issuer, jwks, [USER_AUDIENCE])`;
   - /api/** needs `AudienceAndRole(account-api, customer)` AND an account claim, via `AuthorizationManagers.allOf`. The claim name is ACCOUNT_CLAIM (default account_id) and its value must match `^\d{4}-\d{4}-\d{2}$`. A missing or malformed claim is 403. The pattern check also means nothing from the token can reach the CIS URL path, and the path is built from a URI template, which encodes it;
   - actuator health is open and everything else is denied. NIS-14 adds /internal/** and the account-internal audience.
2. **Who is calling** (`web/CurrentAccount`): one resolver turns the authenticated token into the account id, the only place that reads the claim. Every controller takes the account from it; no controller has a path, query or body account parameter.
3. **CIS client** (`cis/CisClient`): a RestClient with Spring Security's `OAuth2ClientHttpRequestInterceptor` over an `AuthorizedClientServiceOAuth2AuthorizedClientManager`, client-credentials registration `cis`. The principal is fixed to the service, so the token is cached per service, never per user. Timeouts are connect 2 s and read 5 s, set by env. Responses are read as JsonNode and passed through, because the CIS shapes are `$ref`s to the same account-api schemas (one home per shape), so there are no duplicate record types.
   Env, named here and sent to Platform for compose (NIS-21), Azure later (NIS-26):
   - CIS_BASE_URL (e.g. http://mock-cis:8080);
   - CIS_TOKEN_URI (the realm token endpoint);
   - ACCOUNT_SERVICE_CLIENT_ID (default account-service);
   - ACCOUNT_SERVICE_CLIENT_SECRET (already the realm's name);
   - ACCOUNT_DB_URL, ACCOUNT_DB_USER (default account_svc), ACCOUNT_DB_PASSWORD (already in .env.example);
   - ACCOUNT_CLAIM (default account_id).
4. **Endpoints** (`web/AccountController`):
   - statements, payments and service-addresses are passed through;
   - summary is the CIS BillingSummary plus `openRequestCount` and `newestOpenRequest`, read from `account.service_request` (status in SUBMITTED, CHECKED, SENT_TO_BILLING; newest by created_at). This is one query in `requests/OpenRequests` (JdbcTemplate);
   - the address check forwards the body unparsed and relays the CIS's 200 or 422. The CIS is the one home of the address validation rules and its 422 is already the contract's Problem with pointers and canned messages, so the Account Service never parses, validates or logs the address.
5. **Errors** (`web/ProblemAdvice`), fixed text only:
   - CIS unreachable, timed out, 5xx, or 401/403 to our service token → **503** problem "Billing is unavailable right now. Try again shortly." The log line carries the CIS status or the exception class only, never a body (AC #2);
   - CIS 404 for the token's own account (the IdP names an account the CIS does not hold) → **403**, the contract's "no access" for a missing account;
   - anything else → a fixed 500.
6. **Service-address ownership** (`cis/ServiceAddresses.owned(accountId, serviceAddressId) → Optional`), AC #4: it fetches ONLY the token account's list from the CIS and looks the id up in it. cis-internal has no lookup by address id, so an unknown id and another account's id both give empty, and identical, by construction. The test proves both give the same result and that only the caller's list was requested. NIS-14's POST maps empty to the one 422 and owns the HTTP-level identical-422 test (already in its notes from UI's NIS-10 counsel); I will add a note to NIS-14 when this lands.
7. **Database**: datasource and Flyway as account_svc, schema account, migrations only. The schema exists (V1, Data). The seed's location switch waits for NIS-14, which needs it for the activity feed.
8. **test-support**: `TestIdp.token(audience, Map<String,Object> extraClaims, String... roles)`, so tests can mint account_id claims. Additive: the existing callers are unchanged.

**Options considered.**
- (a) Typed records for each CIS shape vs JsonNode passthrough. I chose passthrough: the shapes already have one home (account-api.yaml), records would be a second, and ContractOracle checks what we serve.
- (b) Validate the address locally vs forward it to the CIS. I chose forwarding: one home for the rules, and no address ever parsed or logged here. The cost is a CIS round trip for an invalid body.
- (c) openRequestCount: read account.service_request now vs return 0 until NIS-14. I chose to read now: 0 would be wrong data on the demo screen once NIS-14 lands, and it is one query.
- (d) Spring's OAuth2 client vs a hand-rolled token fetch. I chose Spring's: caching, expiry and refresh are done and tested upstream.

**Reversibility.** Easy to undo, except the env names, which become a seam with Platform's compose and Azure config. They are named once here and in the service README; renaming later costs a compose and Bicep edit.

**What already knows this.**
- Sources: the CIS internal API (sync REST, the only source of billing and addresses; used); account.service_request (open requests; used); the token (account claim, roles; used).
- Holders and deciders:
  - account scoping: `CurrentAccount` (new, the one place), the CIS's own path-id check, and the APIM policy in Azure (NIS-27);
  - audience and role: service-security `AudienceAndRole` and `ServiceJwt` (reused, not copied);
  - address validation: the CIS's `Billing.AddressCheckRequest` constraints (reused by forwarding);
  - the summary's billing rules: the CIS's `BillingController.summary` (passed through, not re-derived);
  - problem shape: service-security `ProblemResponses` for 401/403, plus the new `ProblemAdvice` for 503/500.
- Inherited rules:
  - account from the token, never input (class 2);
  - another account's or a malformed id is 404, never 403 (the contract; here no id is ever input, so it does not arise);
  - problems never echo input (class 4);
  - roles from one claim path (JWT_ROLE_CLAIM);
  - Keycloak tokens carry extra audiences and roles, so the rule is contains (KB, NIS-16).

**Forest signals and grade.** forest is not adopted (dev-practices.json notes: no history). By hand: account-service has one prior card (scaffold), so there are no hotspots. Account scoping is held in one place in this service. CLEAN.

**Debt.** Adds a second `ProblemAdvice` (mock-cis has one). The overlap is the fixed-500 handler, about 8 lines. Their other handlers differ (CIS: 404 and 422 mapping; here: 503 and 403). The overlap is accepted: a shared class for one handler costs more than it saves. Removes nothing.

**NOT DOING.**
- Azure token source (managed identity) for the CIS call. If we do nothing: the client works only against Keycloak until NIS-26 adds the configured switch; the code takes the token through Spring's registration so the switch is configuration plus one bean.
- Seed location switch for account. If we do nothing: no change now (the seed only matters for the activity feed); NIS-14 adds it.
- HTTP-level identical-422 test for serviceAddressId (in NIS-14, whose POST produces the 422). If we do nothing in NIS-14: the oracle risk returns, so it is a note on NIS-14 and a reviewer check there.
- 503 is not listed in account-api.yaml for these operations. If we do nothing: the portal's client already turns any non-2xx into an ApiError with the problem, so it shows the problem; a contract wording line can ride NIS-41 (CIS contract wording, gated) when it is taken.
- Real-CIS contract tests (the outgoing holder's optional idea). If we do nothing: the stubs could drift from the CIS. Mitigation in this card: every WireMock stub body is checked against cis-internal.openapi.yaml by ContractOracle, so a stub cannot say what the contract forbids.
- /api/me, activity, service requests: NIS-14.

**The way out.**
- A 503 tells the customer to try again shortly and the portal's retry works once the CIS is back (tested: CIS down → 503, CIS back → 200 without a restart, which also proves no stale failed token is cached).
- A 403 for a misconfigured account leaves the customer on the portal's not-authorised page with sign-out.

**Other handlers on the same event.** None: the card changes no input handling.

**Conflicts with principles.**
- "Azure hands-on is goal one": the CIS token comes from Keycloak locally. That is the ADR-006 local proof, not a replacement; the Azure source is NIS-26's and is recorded above.
- "Smallest version that demos": passthrough and forwarding keep it small.
- None to raise with John.

**For the implementer.**
- Class 2: the account only from `CurrentAccount`; a token without the claim, without customer, with the wrong audience, or a service token → refused. Each guard has a test whose token passes every other guard, proven by deleting the guard.
- Class 4: never log a CIS response or the address-check body; problems carry fixed text. A log-safety test with a marker in the address and in a stubbed CIS response checks both.
- Secrets: the client secret only from env, no default in application.yml, and never in evidence.
- Same image locally and in Azure: every URL and switch from env; no localhost default for CIS_BASE_URL or CIS_TOKEN_URI (blank fails startup).

**Tests** (flagged: written alongside the code).
- Security: no token → 401; expired → 401; wrong issuer → 401; wrong audience → 401; ops-admin only → 403; missing claim → 403; malformed claim (e.g. `../x`) → 403 with no CIS call; cis.internal service token → 403.
- Scoping (AC #1): two tokens for two accounts each see only their own account's stubbed data, and the CIS path equals the token's account.
- AC #2: CIS 500, CIS timeout, connection refused, CIS 401 → 503 problem with no stack trace; CIS 404 → 403.
- AC #3: every 200 and 422 body is checked against account-api.yaml by ContractOracle, and every stub against cis-internal.yaml.
- AC #4: unknown and foreign ids give an identical empty result.
- The summary's open-request fields from rows inserted as account_svc.
- The client-credentials token is fetched once and reused, and carries the configured client id.
- Log safety.

**Size band**: L (301-1,000). Expected about 350 code lines (Java plus pom and yml). **Re-plan trigger**: about 700 code lines, or review round 3.
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 13:45 ET, seam note from NIS-21 (Keycloak realm; Platform, nisource-interview-95): the Account Service's Keycloak client is account-service (aud cis-internal, realm role cis.internal). Its secret is in .env as ACCOUNT_SERVICE_CLIENT_SECRET. The one home for client ids and secret keys is architecture.md §5 (lands with NIS-21): restate from there. Open for Azure (with NIS-26): the token source is managed identity or a Key Vault-referenced secret. Choose it by configuration so one image works. If we do nothing: the token code works only against Keycloak on Monday.

## Senior Counsel — plan (2026-12-05)
Seats: Investigator; core four (User advocate, Risk steward, Architect, Pragmatist); Compliance and security (trigger: auth, roles, tokens, secrets, customer data). Operator not triggered (no Azure resources, deploy or schedule). Plan read at 7f3126e. Reports: docs/evidence/NIS-15/counsel/*.md (in the PR).

**Facts that changed the plan (Investigator)**
- The decoder planned with only account-api turns every service token into a 401, but the contract says 403.
- NIS-27 (APIM) does no account scoping, and the CIS trusts our service token for any account. So `CurrentAccount` is the only class-2 guard here.
- A 403 does not land on the portal's not-authorised page. It shows as NIS-9's panel error with Try again.
- The account-service Keycloak client and its secret exist only on the unmerged NIS-21 branch. The lane stack runs neither account-service nor mock-cis.
- NIS-14 carries no seed-switch item. No endpoint in NIS-15 takes a serviceAddressId.
- account-service has had two earlier cards (NIS-2, NIS-6), not one. The card header still says "Counsel: no".

**Agreement**
- The shape is right: passthrough of CIS shapes, forwarding the address check, Spring's client-credentials support, the account from one place.
- Nothing is irreversible, and no never-exempt gap is open.
- AC #4 has no endpoint here, and its HTTP 422 belongs to NIS-14.

**Splits**
- **Decoder audiences.** Architect: accept [account-api, account-internal], as mock-cis does, so a service token gets the contract's 403. Security: do not widen the decoder to cis-internal for a status code. Resolved as a FACT (author checked): account-internal is this service's OWN audience (§5; NIS-14 serves it), so accepting it is not taking another service's tokens. A cis-internal token stays 401; the 401-vs-403 wording for foreign-audience tokens is noted for NIS-41.
- **Open-request fields.** Pragmatist (optional): return 0/null until NIS-14. User advocate: read live, because the demo's beat is 0 → 1 after the move. VALUE, author's call: read live (the Pragmatist left it to the author).
- **AC #4.** Pragmatist: move `owned()` to NIS-14. Others: keep the lookup here, reworded. Kept: the author also holds NIS-14, which was the Pragmatist's own change-of-mind condition.
- **Done waiting on NIS-21.** Pragmatist: do not block on it. User advocate: drive using the NIS-21 branch's realm and the `all` profile. Both kept: try the drive; if it is blocked, record a gap rather than hold the merge.

**Slope.** Flat. The one risk is three hand-rolled token clients by Monday (NIS-15, NIS-18, NIS-19), removed by change 2.

**Recommendation: the smallest changes, ranked (all taken)**
1. Decoder [account-api, account-internal]. Tests: an account-internal token on /api → 403; cis-internal → 401; account-api with no customer → 403.
2. `ServiceTokens` in service-security (the outbound twin of ServiceJwt), with CIS_TOKEN_SCOPE. CisClient takes it as a bean. Tell NIS-18 and NIS-19 to reuse it (MINOR, fixed here).
3. Class 4:
   - read CIS responses without the default error handler, so a body never becomes an exception message;
   - the fixed-500 handler logs only the exception class and frame (as mock-cis's does);
   - the log-safety marker goes through a CIS 5xx body, an unparseable 200, the 422 and the address body;
   - the 422 is relayed as problem+json with no CIS headers;
   - no DEBUG logging on the client packages.
4. Class 2:
   - `CurrentAccount.from(jwt)` owns the claim name, pattern and extraction, and the authorization manager calls it (one home, NIS-26's oid fallback plugs in there);
   - deletion and mutation proofs: a constant account, `sub` instead of the claim, a request-param account;
   - a malformed claim → zero CIS calls, including the token endpoint;
   - OpenRequests is scoped: rows for two accounts, each sees only its own, proven by deleting the predicate; the account is a bound parameter.
5. Fixed service principal on the token manager. The "fetched once" test runs under two customers' tokens.
6. Wording:
   - drop NIS-27 as a holder;
   - reword "the way out";
   - AC #4 reworded to the lookup;
   - header "Counsel: yes";
   - ACCOUNT_SERVICE_CLIENT_SECRET's source is NIS-21;
   - traceparent is NIS-22's;
   - the oid fallback goes to NOT DOING (NIS-26);
   - "open" means "not CONFIRMED or REJECTED", in one named constant;
   - the 503 body is checked against the Problem schema directly, with a note on NIS-41;
   - the seed-switch note goes on NIS-14;
   - the size is re-estimated at 450-500 code lines (still L; re-plan at 700).

**Dropped**
- Return 0 open requests until NIS-14 (it breaks the demo's 0 → 1 beat).
- Move `owned()` to NIS-14 (the same author holds both).
- Drop the "token fetched once" test (kept, reshaped by change 5: it now tests our principal resolver, not only Spring's cache).
- The NIS-31 resilience moment (not this card; offered to the demo-script card as a line).

**Mechanism.** The plan claimed a holder (NIS-27) from memory. The cheapest fix: nothing new, because the Investigator caught it. That is its job.

changed:
- kind: defect · else: code review · seat: investigator · decoder audiences: service token 403 per contract (account-internal accepted)
- kind: wording · else: nobody · seat: investigator · NIS-27 removed as account-scoping holder; CurrentAccount named the only class-2 guard
- kind: risk · else: nobody · seat: counsel-risk · OpenRequests account filter tested and proven by deletion
- kind: risk · else: code review · seat: counsel-security · CIS error bodies kept out of exception messages and logs; marker through every handler
- kind: defect · else: code review · seat: counsel-risk · token manager principal fixed to the service, tested with two customers
- kind: scope-add · else: nobody · seat: counsel-architect · ServiceTokens in service-security with CIS_TOKEN_SCOPE, shared by NIS-18/19
- kind: wording · else: code review · seat: counsel-user-advocate · AC #4 reworded to the ownership lookup; HTTP 422 stays on NIS-14
- kind: wording · else: nobody · seat: investigator · seed switch note added to NIS-14
became: nothing
counsel paid: yes, in the build: the decoder audiences (contract 403), the principal fix and the OpenRequests scoping each became a deletion-proven test; ServiceTokens was adopted by Data (NIS-19) before merge

2026-12-05 17:35 ET (Services, nisource-interview-45): built; PR #16 at 035a45d, in review.

Deletion proofs. Each mutation was applied alone, the named test was run, and the change was reverted with `git checkout`. Script: `prove.sh <name> <file> <perl> <test>` runs `tools/dev/mvn -B -pl account-service [-am] verify -Dtest=<test>`. Every one went RED:
- chain account guard (hasAccount removed from allOf) → SecurityTest.theChainRefusesACustomerWithoutAnAccountBeforeAnyEndpoint:93 (got 404, not 403)
- customer role (AudienceAndRole removed) → SecurityTest.anOpsAdminWithAnAccountIs403:77, theInternalAudienceIs403OnApi…:70
- decoder audiences [account-api] only → SecurityTest.theInternalAudienceIs403OnApi…:70 (got 401)
- claim pattern removed → SecurityTest.aMalformedAccountClaimIs403WithNoCisCall:103 ("expected 0 requests, received 6")
- claim read from `sub` → BillingReadsTest.eachCustomerReadsOnlyTheirOwnAccount:42
- constant account in CurrentAccount.of → BillingReadsTest.eachCustomerReadsOnlyTheirOwnAccount:44
- OpenRequests `account_id = ?` predicate removed → BillingReadsTest.theSummaryCountsOnlyTheAccountsOwnOpenRequests:100
- open statuses (CONFIRMED counted as open) → the same test:100
- ServiceTokens fixed principal removed → ServiceTokenTest.oneTokenServesEveryCustomer:29 ("expected 1 token request, received 3")
- ServiceTokens failure handler removed → CisFailureTest.aCis401Is503AndTheNextCallRecoversWithAFreshToken:78
- relayed-problem `instance` strip removed → AddressCheckTest.theCisValidationProblemIsRelayedAsA422Problem:56

Driven against the real chain: docs/evidence/NIS-15/drive.md (in the PR). The drive found two defects, both FIXED with tests:
- the relayed 422 leaked the CIS's internal `instance` route;
- a wrong client secret logged only an exception class (it now logs the token endpoint's status).
The throwaway realm was deleted after the drive (204).

Cross-lane:
- Platform agreed the CIS_* env names. NIS-21 is merged, and this PR wires account-service into compose.
- Data (NIS-19) will reuse ServiceTokens once this merges; I promised to message them when it is on main. Their question (does the token refresh before expiry?) is answered: yes, within 60 s of expiry, and a 401 drops it.
- Data's NIS-19 outbox relay: lift it into a shared module when NIS-14 needs a second copy (agreed; to note on NIS-14).

Next: independent review round 1.

Correction (16:13 ET): the note above headed 17:35 ET was written at 16:05 ET; the time was guessed, not read from the clock.

## Review dispositions — round 1 (3f7eed1..035a45d)
Reviewer: the reviewer agent type, loaded; tools Read, Bash, Skill, SendMessage.
- F1 PR conflicting with main (docs/journal.md), so CI and CodeQL never ran: FIXED. Rebased onto origin/main 34e8bb1, kept both journal entries; head is now 05e971b (MERGEABLE). Full services verify at 05e971b: BUILD SUCCESS (account-service 38, mock-cis 40, db-schema-tests 73, contracts 39, service-security 3, test-support 4, workers 2+2). CI and CodeQL to be read at merge.
- F2 a CIS 403 does not evict the cached service token (only 401 does in 6.5.11); the javadoc, KB and PR claim 401/403: CARDED NIS-47 (a DEFER). Data told directly, since NIS-19 adopts ServiceTokens.
- F3 every CIS 404 → 403 logged as "Refused: AccountUnknown"; RestClientException logs only its outer class: CARDED NIS-47 (a DEFER).
- F4 plan drift (one CIS_TIMEOUT; CIS_* env names agreed with Platform; connection refused covered by the drive, not a test): DROPPED (the reviewer's reason: agreed and recorded, each covered elsewhere).
- Inner review 1 (HttpURLConnection 401 on a streamed POST): REJECTED by the reviewer. Reproduced on JDK 21: getResponseCode() returns 401, no exception.
- Inner review 4 (non-JSON Content-Type decodes as ISO-8859-1): DROPPED (the portal always sends JSON; only the postal code is validated).
- Inner review 5 (owned() does not check the CIS returned an array): DROPPED (needs the Mock CIS to break its contract; stubs are contract-checked).
- Inner review 6 (no check that the summary's accountId equals the token's): DROPPED as never-exempt (no reachable mechanism; the CIS scopes by the path id).
- Inner review 7 (Postgres down → 500, not 503): GAP. If we do nothing: a Postgres blip shows the Overview's generic error instead of "try again shortly", logged at ERROR.
- PR body wording (db-schema-tests 39 → 73; 39 is contracts): FIXED in the PR body.
- CodeQL: no analysis yet on refs/pull/16/merge (the conflict blocked it). To be read after the rebase, before merge.
- examined: range origin/main...035a45d, 34 files, +1,827/−9. Read in full: every account-service main and test source, ServiceTokens, the TestIdp addition, both pom diffs, the compose diff, application.yml, README and KB additions. Partly read: drive.md (grepped for secrets and customer data), the V1 status check, the AccountSummary contract, the realm user profile. Not read in full: counsel evidence. Commands: gh pr view/checks, gh run list, the gh api code-scanning alerts and analyses, git merge-tree in a scratch clone, full mvn verify (207 tests), javap on oauth2-client 6.5.11, a JDK 21 HttpURLConnection check, /code-review high.

## Review dispositions — round 2 (035a45d..05e971b; rebase plus a one-line journal fix)
Reviewer: the reviewer agent type, loaded; tools Read, Bash, Skill, SendMessage.
- F1 CodeQL alert #8 (java/spring-disabled-csrf-protection, high, SecurityConfig.java:56), new because CodeQL first ran after the rebase: FIXED by dismissal, no code change. Dismissed on GitHub as a false positive with the reason used for alert #7 (mock-cis): "Stateless bearer-token API (SessionCreationPolicy.STATELESS, oauth2ResourceServer JWT only): no cookie or session authentication, so a cross-site request carries no credential and CSRF does not apply. Same as alert #7 (mock-cis). NIS-15 review round 2 F1." Open alerts on refs/pull/16/merge: 0. The CodeQL check went from fail to pass.
- Inner review 1-4 (journal end time, no review line, a double blank line, "Shipped" before merge): DROPPED (the reviewer's reason: wording in a summary-level journal; the times and review record are on the card).
- Round 1 re-checked by the reviewer: F1 FIXED (MERGEABLE, CI ran); F2 and F3 CARDED NIS-47; PR body counts FIXED.
- No round 3: round 2's only fix changed nothing in the tree (the PR head is 05e971b, the sha round 2 reviewed), so there is no delta to review.
- CodeQL: #8 dismissed as above; javascript-typescript 0 results.
- examined: the range-diff 3f7eed1..035a45d vs 34e8bb1..05e971b (commits 1-2 identical, 3 differs only in where the journal conflict landed, 4 is one new journal line); the branch's change before and after the rebase (differs only in journal/KB hunks and the end time); SecurityConfig.java 40-75; the journal NIS-15 entry and neighbours; portal queries.ts (NIS-9 calls summary, statements and payments, all mapped); the PR body; gh pr checks, gh api code-scanning, gh run view (CI services: account-service 38, mock-cis 40, db-schema-tests 73, contracts 39); local mvn verify -pl account-service -am (BUILD SUCCESS); /code-review high.
Checks at 05e971b: CI (tools, portal, services, stack) pass, analyze java-kotlin and javascript-typescript pass, CodeQL pass.

## Closing note (2026-12-05 16:35 ET)
Shipped in PR #16 (squash 9d87275):
- the Account Service serves GET /api/account/summary, /statements, /payments, /service-addresses and POST /api/addresses/check through the Mock CIS;
- the account comes only from the token (CurrentAccount);
- CIS shapes are passed through, the address check is forwarded and relayed (internal `instance` stripped);
- 503 and 403 problems with fixed text; logs carry a status, a reason or a class, never a body;
- the summary's open-request half is read from account.service_request by a bound account id;
- ServiceTokens in service-security, the one client-credentials client for every CIS caller (NIS-18 and NIS-19 reuse it);
- compose wires account-service with the CIS_* names agreed with Platform and Data.
Size: planned L (counsel re-estimate 450-500) -> actual 471 code / 117 comment / 595 test / 31 prose.
Review: two rounds. Round 1: the PR conflict was FIXED by a rebase; F2 (403 does not evict the token) and F3 (404 logged as an access problem) were CARDED as NIS-47; the Postgres-down 500 is a GAP. Round 2: CodeQL #8 dismissed as a false positive (the same as #7). No open FIX NOW.
Checks green at 05e971b; CodeQL 0 open.
Left running: the Services lane stack, plus the account-service and mock-cis containers built from this branch (upd-services). The throwaway realm was deleted.
<!-- SECTION:NOTES:END -->
