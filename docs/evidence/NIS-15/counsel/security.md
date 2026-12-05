# NIS-15 counsel: Compliance and security (plan mode)

NIS-15 is the Account Service's billing reads and address check, served through the Mock CIS internal API.
I read the plan at 7f3126e and the Investigator's report, and checked the code in `wt/NIS-15` (main 4cbf5ca) and the realm on `origin/NIS-21-gateway-keycloak-realm`.

## My read

The plan is sound on class 2. The account is read in one place (`CurrentAccount`). The pattern check runs before any CIS call, the path is built from a URI template, and no controller takes an account parameter.

The fence is thinner than the plan says, though. The Account Service holds a `cis.internal` token, and that token can read **any** account at the CIS: cis-internal.yaml says the path id "is trusted only because the caller is a service". The CIS's path check is only a format check, not an ownership check. Investigator #18 also found that APIM (NIS-27) has no account-scoping policy. So `CurrentAccount` is the **only** guard between a customer and every other account. The plan should say so and drop the other two holders, so that no reviewer counts them.

The realm fact holds: on NIS-21, `account_id` is view and edit `admin` only in the declarative user profile, and only the `portal` client maps it into tokens. A customer cannot set their own account claim.

## Findings, ranked

1. **The 4xx body travels in exception messages (class 4).** By default, RestClient throws `HttpClientErrorException` or `HttpServerErrorException` for 4xx and 5xx. The `getMessage()` of either includes the response body, and a stack trace includes the message.
   - Concrete path: the CIS 422 for an address check goes through the default handler, then `log.warn("...", e)` or the fixed-500 handler logs `e`, and the problem body lands in the log. A future CIS that echoes input would then leak it.
   - Fix in this card, about 5 lines: read the 422 and 200 through `exchange(...)` or `onStatus(...)`, so a relayed status never becomes an exception. Log only the status code or the exception class, never the throwable or its message. Set no DEBUG level for `org.springframework.web.client` or `org.springframework.security.oauth2`.
   - Extend the planned log-safety test: put the marker in a stubbed CIS **5xx** body and in the 422 body, not only in the request address.
2. **Prove the one fence by deletion, and name what was deleted.** AC #1's two-account test must fail when `CurrentAccount` returns a constant or reads `sub`. It must also fail when one controller bypasses `CurrentAccount` for a request parameter. Assert on WireMock's recorded request path, as planned. Make the malformed-claim test assert **zero** CIS requests, including to the token endpoint. Cost: nothing new beyond the plan, only the explicit mutation list.
3. **Service token: do not widen the decoder to get a 403.** Investigator #4 is right that a `cis-internal` token gets a 401 from the narrow decoder, while the contract says 403. Mock CIS's way out would be to accept `cis-internal` in the Account Service's decoder. That would make the service accept tokens minted for another resource just to change a status code, and I would not do it. Refused at the decoder is stronger than refused later.
   - Test 1: a client-credentials-shaped token with aud `account-api` and no `customer` role gets 403. That is the case the contract's 403 actually guards: a service acting as a customer.
   - Test 2: a `cis-internal` token gets 401.
   - Record the 401-vs-403 wording for the Architect and NIS-41. Do not change the code for it.

## Smaller checks for the implementer and reviewer (no plan change)

- The interceptor's default principal resolver is the current request's authentication, which here is the customer's JWT. Set a fixed principal (`setPrincipalResolver`), as the plan intends, so tokens are cached per service.
- Relay a 422 with an explicit `application/problem+json` content type. Never pass CIS response headers through.
- Add no `${ACCOUNT_SERVICE_CLIENT_SECRET:...}` fallback in `application.yml`; a blank value fails startup. The `local-only-account-service` value in NIS-21's `.env.example` is acceptable as a local Keycloak placeholder, and it must never be the Azure value (NIS-26: managed identity, no secret in app settings).
- Drive evidence: redact bearer tokens and client secrets out of any curl `-v` output saved under `docs/evidence/`. Local tokens are short-lived, but the repo's history is forever.
- New dependencies (`spring-boot-starter-oauth2-client`, WireMock as a test dependency): the reviewer reads the Dependabot alerts.
- `OpenRequests`: a bound `?` parameter from `CurrentAccount` only.
- Forwarding the address body unparsed is fine: `AddressCheckRequest` has no account field, and the CIS ignores unknown fields.

## Smallest right version and size

The plan as written, plus findings 1 to 3: about 10 to 20 more lines and two or three more test cases. **Slope: CLEAN.** It reuses `ServiceJwt` and `AudienceAndRole`, puts the claim read in one place, and adds no new mechanism.

## Recommendation

Proceed. Fold findings 1 and 2 into the build and the guard-proof list, and correct the holders list (CurrentAccount is the only fence). Settle finding 3 as tests plus a wording note, not a decoder change. Nothing here is a never-exempt finding open at plan time, so nothing needs to go to John.

## What would change my mind

- If the CIS ever echoes input in a 422, finding 1 becomes a live class-4 leak instead of a latent one.
- If NIS-26 cannot get an admin-only account claim from Entra and moves to an oid lookup, `CurrentAccount` has to change. It is still the one place, so I would re-check it then.
- If the Architect shows the contract's 403 is load-bearing for the portal or APIM, I would accept a separate refusing filter. I would still not widen the decoder.
