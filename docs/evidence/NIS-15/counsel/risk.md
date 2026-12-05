# NIS-15 counsel: Risk steward (plan mode, 2026-12-05)

**Read.** NIS-15 is the Account Service's billing reads and address check, served through the Mock CIS. Nothing in it is irreversible. It reads only, and the address check is a stateless call to the CIS's `/internal/addresses/check`. It posts no payment, publishes no event and changes no contract. The only seam is the env names. So the rigour belongs on three never-exempt paths: class 2 (account scoping), class 4 (logs) and class 1 (the client secret). The plan already covers all three: the account comes only from `CurrentAccount`, the claim is checked against a pattern, the CIS path is built from a URI template, logs carry no bodies, and the secret has no default. Every guard is proven by deleting it. Two corrections matter for my seat:
- The APIM policy (NIS-27) does not scope accounts (Investigator claim 18). The CIS's own path check does not either, because the CIS trusts our `cis.internal` token for every account. So inside this service, `CurrentAccount` plus the URI template is the **whole** class-2 defence. The deletion tests on it are the proof. Drop NIS-27 from the holder list.
- The 401-versus-403 status for a service token (claim 4) makes no difference to risk: both refuse. Widening the decoder to accept `cis-internal`, as Mock CIS does, would make `AudienceAndRole` the only guard against a service token. That is acceptable only with its deletion test, which the plan already has. The Architect should settle the status against the contract.

**Walking the failures:**
1. **The CIS token may be cached per user, not per service** (my guess: the Investigator could not resolve spring-security-oauth2-client). My recollection is that `OAuth2ClientHttpRequestInterceptor` takes its principal by default from the `SecurityContextHolder`, which here holds the customer's JWT. Then the client-credentials token is fetched and cached once per customer `sub`, in an in-memory map with no bound. This is not a cross-account leak, because the token carries no user. It costs a token round trip per customer and contradicts the plan's "fixed to the service".
   - Fix: set a fixed principal resolver.
   - Test: "token fetched once" must make its calls under **two different customer tokens**, or it cannot catch this.
2. **The summary's database read is a second account-scoped read, and no test covers it.** AC #1's test checks the CIS path only. `OpenRequests` reads `account.service_request` by account. If its `WHERE account_id = ?` were dropped or bound to the wrong value, every customer would see everyone's open-request count and their newest request. That is class 2 and class 4.
   - Fix: seed rows for two accounts, assert that each token sees only its own, and prove it by deleting the predicate. About 15 lines.
3. **Exception messages carry CIS bodies.** Spring's `RestClientResponseException.getMessage()` includes the response body. A Jackson parse failure on a bad 200 body can also quote content, depending on the version. The 503 handler is planned to log class or status only, but the plan does not constrain the "anything else, fixed 500" handler.
   - Fix: copy Mock CIS's `unexpected`, which logs the class and the first frame only.
   - Test: the log-safety test sends a marker through **every** handler: a CIS 5xx body, an unparseable 200 body (which takes the 500 path) and the address-check body. It asserts the marker appears in no log line at any level.
4. **The secret, while driving the real stack.** The likely leak is not `application.yml`. It is a `curl -u account-service:<secret>` or a token-endpoint transcript pasted into `docs/evidence/NIS-15/`. Read the secret from the env in commands and redact it in evidence. Actuator exposure is `health` only, so `/actuator/env` is closed. Keep it that way.
5. **AC #4 (identical 422 for an unknown or another account's address id)** has no HTTP endpoint in this card (claim 25). It is a class-2 existence oracle, and it is already carded as a note on NIS-14 (claim 21). The unit-level `owned()` test here, which also asserts that only the caller's list was requested, is the right size. No new card is needed.

**Ceremony check.** The test list is right-sized for a flagged path. The expired-token and wrong-issuer tests mostly re-test Spring through `ServiceJwt`, but each costs one line with TestIdp, so keep them. Do not add retries, circuit breakers or a cache of CIS responses. A 503 with the portal's retry is the way out, and it is already tested.

**Smallest right version:** the plan as written plus items 1-3, about 40 more lines (code and tests). The band is still L.

**Slope:** CLEAN. Scoping stays in one place. The second `ProblemAdvice` is accepted debt, and the "log class only" rule should be copied into it exactly.

**Recommendation (ranked):**
1. Add the two-account database scoping test, proven by deleting the predicate (item 2).
2. Constrain the 500 handler, and send the log marker through all handlers (item 3).
3. Fix the CIS token's principal, and test it under two different users (item 1).

No never-exempt gap goes to John: item 2 is fixed in this card, and AC #4 is already on NIS-14.

**What would change my mind:**
- If the Spring docs show the interceptor already defaults to a fixed principal for the service manager, item 1 is only a test-shape note.
- If the summary drops the open-request fields (Pragmatist's option c), item 2 goes away with them.
