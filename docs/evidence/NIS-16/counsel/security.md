# NIS-16 counsel: Compliance and security

Material: the NIS-16 plan at 91c342a, with the Investigator's report. Read-only.

## My read

The plan handles class 2 the right way: every service validates the token itself, and one shared
module checks audience AND role, failing closed when a claim is missing. Class 4 (no request bodies
logged, `detail` never echoes input) and class 1 (secrets from env, random test passwords) are both
named. Three gaps remain. The deletion proofs as written would not isolate the guards they claim to
prove. The tests do not exercise the production decoder bean. And the drive and the test keys could
leave a credential in the repo.

1. **The deletion proofs do not isolate each guard (class 2).** A user token has no `cis.internal`
   role. If you delete the audience check, the role check still refuses that token, so "remove the
   audience check, the user-token test fails" would stay green. The same goes for `/api/**`: as
   planned, it is "audience `account-api`, then denyAll", so an internal token gets 403 from denyAll,
   and AC #6's "internal token on `/api/**` is 403, proven by deletion" cannot be proven. Fix:
   - Use cross-claim tokens: aud `account-api` + role `cis.internal` on `/internal/**` proves the
     audience check alone. Aud `cis-internal` with no role proves the role check alone.
   - Give mock-cis `/api/**` its real gate now: aud `account-api` AND role `ops-admin`. Mock CIS
     serves only `/api/ops/**` (account-api.openapi.yaml:14), so every path there is an ops path.
     The test is an ops-admin token on `/api/ops/x`, which passes security and gets 404 (no
     endpoint), against a `cis-internal` token (or one with the ops-admin role but the wrong
     audience) on the same path, which gets 403. Delete either check and a 403 becomes a 404, so the
     test fails.
   - This also makes NIS-17 (the ops work queue) fail closed by default: a customer token can never
     reach a new ops endpoint because someone forgot a matcher.
   - Size: about 5 config lines and 4 tests.
2. **Test the production decoder bean, not a swapped one.** Today the test builds its own decoder
   "with the same validators". If the production `JwtDecoder` bean ever loses its issuer or audience
   validator, every test still passes. Fix:
   - Serve the test JWKS over HTTP from test-support (the JDK `HttpServer` is enough) and point
     `JWT_JWK_SET_URI` at it, so the real bean runs unchanged.
   - Add the 401 cases: no token, expired, wrong issuer, signed by a key not in the JWKS.
   - Prove the issuer validator by deletion too.
   - Size: about 40 test lines. The swapped-decoder line in the plan goes away.
3. **Keep credentials and echoed input out of the repo and the responses.**
   - **Evidence from the drive** (journal, evidence files, PR body, card) records the decoded
     claims (iss, aud, roles, exp) and the status codes. Never record the raw bearer token or the
     throwaway client's secret. Push protection does not know local Keycloak secrets.
   - **`TestTokens`** generates its RSA key at runtime. No PEM is committed, not even a test one.
   - **Problem `detail`** is never built from an exception message. Jackson's
     `HttpMessageNotReadableException` and Postgres constraint messages both quote the input.
   - **Test:** send a batch and an address check that carry a sentinel string in a bad field.
     Assert that neither the response nor the captured log output contains the sentinel. This
     extends the log test the plan already has. About 20 lines.

## Gaps I would record, not build (if we do nothing: one line each)

- **`/contact` is readable by all three `cis.internal` clients**, though the contract says
  "Notification Worker only" (architecture §5 gives them one role). If we do nothing: a leaked
  Payment Processor or Account Service credential can read names and emails. All three are our own
  services, so this is least privilege, not a cross-customer leak. A per-route client allowlist
  (`azp`/`appid`) differs between Keycloak and Entra, which is not worth building on day 1. Note it
  on the card.
- **The role-claim default reads two paths at once** (`realm_access.roles,roles`). If we do nothing:
  if NIS-21 (Keycloak realm) ever maps a user-editable attribute to a top-level `roles` claim, a user
  could grant themself `cis.internal`. Set one path per environment in `.env.example` and in Azure.
  The code stays as planned. If NIS-21 makes `cis.internal` a client role (under
  `resource_access`), the default fails closed (403), the safe direction. Tell NIS-21.
- **Mock CIS ingress in Azure** (Platform): `/internal/**` should not be reachable from the internet
  even though it is token-guarded. One line to Platform with the env names.

## Smallest right version, slope, recommendation

- **Smallest right version:** the plan as written, plus changes 1 to 3. That is about 70 test lines
  and 5 config lines, inside the L band.
- **Slope:** healthy. `service-security` gives the identity rule one home before NIS-14/15/17 copy
  it. That is encapsulation, not another patch.
- **Recommendation:** proceed, with changes 1 and 2 as plan amendments (both class 2) and change 3
  in the "For the implementer" notes.

## What would change my mind

- **On the `/api/**` gate:** if a mock-cis `/api/**` route that is not an ops route is planned (none
  is in account-api.openapi.yaml), the ops-admin default is too narrow and the gate belongs per
  route in NIS-17.
- **On the swapped decoder:** if Spring's test support can inject the key without replacing the
  decoder bean, change 2's HTTP server is unnecessary.
