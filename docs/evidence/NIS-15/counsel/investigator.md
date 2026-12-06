# NIS-15 counsel: Investigator's facts

NIS-15 is the Account Service's billing reads and address check, served through the Mock CIS internal API.
The plan was read at 7f3126e. Facts were checked against worktree `wt/NIS-15` (main 4cbf5ca, clean), against the cards
in `backlog/tasks/`, and against branch `origin/NIS-21-gateway-keycloak-realm`. The `backlog` CLI is not on PATH here, so I read the
card files directly. No Azure documentation was needed: the plan makes no claim about an Azure limit or tier.

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Five operations: summary, statements, payments, service-addresses, POST addresses/check | CONFIRMED | `contracts/account-api.openapi.yaml` paths at lines 80, 143, 170, 196, 223 |
| 2 | Account claim `account_id`, set by `ACCOUNT_CLAIM`; pattern `^\d{4}-\d{4}-\d{2}$` | CONFIRMED | account-api.yaml line 18; `AccountId` pattern at line 806; the realm on the NIS-21 branch uses the same pattern |
| 3 | "missing claim → 403" | CONFIRMED | account-api.yaml lines 21-22 |
| 4 | Decoder audience `[USER_AUDIENCE]` only, AND "cis.internal service token → 403" | INCONSISTENT AS WRITTEN | `ServiceJwt.audienceIn` fails any token that has no accepted audience. That makes it a 401 at the decoder, as the plan's own "wrong audience → 401" test expects. The realm's `account-service` client adds audience `cis-internal`, not `account-api` (NIS-21 branch, architecture.md line 129). The contract says a service token gets **403** (line 22). Mock CIS gets its 403 by accepting both audiences in its decoder (`SecurityConfig.jwtDecoder`). |
| 5 | `AuthorizationManagers.allOf` available | CONFIRMED | `javap` on spring-security-core 6.5.11 (in ~/.m2) shows `allOf(AuthorizationManager<T>...)`. The parent pom pins Spring Boot 3.5.16 |
| 6 | `OAuth2ClientHttpRequestInterceptor` / `AuthorizedClientServiceOAuth2AuthorizedClientManager` | UNCHECKABLE here | spring-security-oauth2-client is not in ~/.m2 and no module depends on it. My recollection is that it arrived in Spring Security 6.4 (6.5 is in use), but I did not fetch the docs. The first `mvn` resolve settles it |
| 7 | WireMock stands in for the CIS | NOTE | No pom in `services/` declares WireMock, and it is not in ~/.m2. It would be a new test dependency |
| 8 | `TestIdp.token(audience, roles...)` exists; an extra-claims overload would be additive | CONFIRMED | TestIdp.java line 72. `claims()` sets only iss, sub, aud, iat, exp and realm_access |
| 9 | ContractOracle checks stubs against cis-internal and resolves cross-file `$ref`s | CONFIRMED | `target()` and `inline()` in ContractOracle.java |
| 10 | AC #2's 503 can be oracle-checked | NO | No 503 response exists in account-api.yaml (grep finds none). For a status the contract does not list, `assertConforms` gets a missing node, and `fieldNames().next()` throws. The plan checks only 200 and 422 bodies, which is consistent with this |
| 11 | CIS 422 for the address check is a Problem with pointers and canned messages | CONFIRMED | mock-cis `ProblemAdvice.unprocessable` and `pointer`; fixed messages in `Billing.java` lines 29-30 |
| 12 | CIS 404 for an unknown or malformed account id | CONFIRMED | `BillingController` line 25 and the `valid(...) ? ... : notFound()` calls |
| 13 | Debt: the fixed-500 handler is about 8 lines | CONFIRMED | `ProblemAdvice.unexpected` in mock-cis |
| 14 | Open statuses SUBMITTED, CHECKED, SENT_TO_BILLING; newest by `created_at` | PARTLY CHECKABLE | The columns and the five statuses are in V1 (`service_request`), and index `(account_id, created_at DESC)` exists. No contract or doc defines which statuses are "open" (grep of docs/contracts, the PRD and architecture finds none). The set is the plan's own definition |
| 15 | `ACCOUNT_SERVICE_CLIENT_SECRET` "already the realm's name"; client `account-service` | STALE for main | Not on main: `.env.example` has no such key and `local/keycloak/` is empty. It exists only on the unmerged NIS-21 branch (`.env.example` line 32; compose keycloak env with default `local-only-account-service`; architecture.md client table). NIS-21 is In Progress |
| 16 | `ACCOUNT_DB_PASSWORD` already in `.env.example` | CONFIRMED | `.env.example` line 17. No `ACCOUNT_DB_USER` key exists (`CIS_DB_USER` does, at line 22) |
| 17 | "driven on the Services lane stack … against the real Mock CIS" | NOTE | Compose gives the `account-service` and `mock-cis` containers profiles `[all, platform]` only. The Services lane stack runs postgres, kafka and keycloak (docker-compose.yml header and lane-stack.sh line 10). The realm with `account_id` users is NIS-21's |
| 18 | Account scoping is also held by "the APIM policy in Azure (NIS-27)" | WRONG | NIS-27's description and AC #1-#4 cover validate-jwt, rate limits, CORS, no `/internal/**` route, and ops-admin by policy. No account-scoping policy is listed |
| 19 | "A 403 … leaves the customer on the portal's not-authorised page" | WRONG today | `NotAuthorisedPage` is chosen by `RequireAccess` from the session (`/api/me`: roles and accountId), not from an API 403. A 403 from `/account/summary` reaches the page as an `ApiError` (client.ts line 55) |
| 20 | Portal turns any non-2xx into an ApiError with the problem; retry after a 503 works | CONFIRMED | client.ts lines 55 and 63-66; the NewRequestPage test (line 222) covers 503 then 200 on `/addresses/check` |
| 21 | NIS-14 already has the identical-422 note | CONFIRMED | NIS-14 Implementation Notes item 1, from NIS-10's counsel |
| 22 | "NIS-14 adds" the seed location switch | NOT ON NIS-14 | NIS-14's card has no mention of seed. Mock CIS's switch is `SEED` plus `FlywaySeedConfig`; account-service has `db/seed/R__seed.sql` but no switch |
| 23 | account-service has "one prior card (scaffold)" | WRONG | `git log -- services/account-service` shows NIS-2 (scaffold) and NIS-6 (schema and seed) |
| 24 | Keycloak tokens carry extra audiences, so the rule is "contains" (KB, NIS-16) | CONFIRMED | knowledge-base.md line 153 |
| 25 | No operation in this card takes a `serviceAddressId` | CONFIRMED | In account-api.yaml, `serviceAddressId` appears only under `/service-requests` and ops. AC #4 ("get the identical 422") has no HTTP endpoint in NIS-15 |
| 26 | Card header "Counsel: no (S card…)" vs the plan sized L | STALE | The card description line was not updated. The plan's time "15:50 ET" is later than its commit, 7f3126e at 15:17 -0500 |

## What the material leaves out (facts only)

- **Sources:** these three are used. The Entra fallback is not addressed: NIS-26's notes say "the fallback maps oid to the account server-side" when Entra does not issue `account_id`. `CurrentAccount` as planned reads only a claim.
- **Holders and deciders not named:**
  - architecture.md §5 is the home of the audience and role table (on main). The client-id and secret table lands only with NIS-21 (on that branch).
  - lanes.md gives **Flyway migrations under every service** and seed data to **Data**.
  - `services/service-security/` and `services/test-support/` are in no lane's row. NIS-21's notes promise a card to add them to Services.
  - NIS-26's 13:45 note says the Azure token-source choice is to be decided "with Services (NIS-15)".
- **Inherited rules not listed:**
  - "A service (client-credentials) token gets 403 on every operation here" (account-api.yaml line 22). The reason is that the role and audience must never let a service act as a customer. See claim 4 for the status code.
  - "Every response carries a W3C `traceparent` header" (line 29). The reason is that the trace id is the support reference. The plan does not mention it.
  - Error problems use `application/problem+json` (Forbidden and ValidationFailed responses). Relaying the CIS's 422 carries its media type.
- **Files several open cards touch** (forest is not adopted; checked by grep of open cards):
  - `test-support` is touched by NIS-15, NIS-17, NIS-21 and NIS-40 (NIS-40 changes `ServiceDatabase` callers).
  - `.env.example` is touched by NIS-15, NIS-21, NIS-33 and NIS-9.
  - `architecture.md` is touched by NIS-15, NIS-21, NIS-25, NIS-26, NIS-27 and NIS-32.
  - `services/account-service` (SecurityConfig, ProblemAdvice, `CurrentAccount`) is next touched by NIS-14 (`/internal/**`, `/api/me`, service requests).
