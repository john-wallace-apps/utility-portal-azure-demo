---
id: NIS-15
title: >-
  Account Service: billing reads and address check through the Mock CIS internal
  API
status: In Progress
assignee:
  - services
created_date: '2026-12-05T05:34:53Z'
updated_date: '2026-12-05 20:17'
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
Lane: Services. Risk flag: flagged. Counsel: no (S card or no trigger). Plan on this card before code.

`GET /api/account/summary`, `/statements`, `/payments`, `/service-addresses` and `POST /api/addresses/check`, served by calling the Mock CIS internal endpoints with a client-credentials token. WireMock stands in for the CIS in tests until the CIS card lands.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Every billing read is scoped to the token's account (test)
- [ ] #2 CIS unavailable returns a problem response the portal can show, not a 500 stack trace
- [ ] #3 Contract tests against the OpenAPI spec
- [ ] #4 An unknown serviceAddressId and another account's serviceAddressId get the identical 422 (no existence oracle; NIS-4 review F9)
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
<!-- SECTION:NOTES:END -->
