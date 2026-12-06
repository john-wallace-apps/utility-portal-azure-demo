# NIS-17 counsel: Compliance and security (plan v1, board commit 4a8ddd2)

Read 2026-12-06 in wt/NIS-17 (f5804c4). Sources: the plan, the Investigator's report, mock-cis
`SecurityConfig`, `LogSafetyTest`, `messaging/DeadLetters`, `service-security/ServiceTokens`,
payment-processor `CisPaymentsClient`, account-service `SecurityConfig`/`EventConsumers`,
`allowed-event-properties.txt`, `local/nginx/.../default.conf.template`, compose, `.env.example`, the realm.

## My read

The authorization shape is right and mostly inherited. `/api/**` on the Mock CIS is ops-admin AND
audience account-api, then `anyRequest().denyAll()`. nginx sends only `/api/ops/` to the Mock CIS and 404s
`/internal/`. The lookup uses the `mock-cis` client, the only holder of `account.internal`. The result
events carry the `notifyEmail` boolean, never an address, and the canned `reasonText`. Every field is
already in the privacy allowlist, and `ServiceRequestRejected` refuses text that is not canned. John's
"no clerk free text in events" holds by construction. No new secret: the lookup reuses
`MOCK_CIS_CLIENT_SECRET` (already in `.env.example`, compose's Keycloak block and the realm).

I found two real gaps and one smaller one. All three are about how the guards are proven and how
errors are logged, not the design.

## Findings, ranked

1. **AC #1's deletion proof does nothing as planned (class 2).** The plan says "guard proven by
   deleting the matcher". Delete `.requestMatchers("/api/**").access(ops)` and the request falls
   through to `anyRequest().denyAll()`. That is still 403, so every non-ops-admin test stays green and
   proves nothing. The proof must **weaken** the guard instead: swap `access(ops)` for
   `authenticated()`, or drop the role half of `AudienceAndRole`, and watch the customer-token test
   fail. Each route also needs a **positive control**, an ops-admin token getting 2xx or 404/409. A
   gate that refuses everyone passes every 403 test. Tokens to test per route (all 7, PUT settings
   included): a customer token (account-api, no role), a service token (cis-internal + `cis.internal`),
   an ops-admin token with the wrong audience, and no token (401). About +30 test lines.
   Checked: NIS-16's `SecurityTest` already has these cases, with a positive control
   (`anOpsTokenPassesTheApiGate`), but on the single path `/api/ops/no-such-endpoint`. The smallest
   fix is to parametrize those tests over the 7 real routes and prove the guard by weakening it as
   above. It is not new test machinery.

2. **Exception messages and causes can carry the lookup body into logs and dead-letter headers
   (class 4).** "Never logged: the response" is not enough on its own. RestClient's
   `HttpClientErrorException`/`HttpServerErrorException` put the response body in `getMessage()`.
   Jackson's errors quote their input. `DefaultErrorHandler` logs the exception and its cause chain,
   and `DeadLetterPublishingRecoverer` writes the message and stack trace (causes included) into
   `kafka_dlt-exception-*` headers. The details hold addresses. The house pattern already exists in
   `CisPaymentsClient` ("No cause attached: retrieve()'s exceptions carry the response body") and in
   `DeadLetters`' javadoc. The plan should name it:
   - `Refused`, `LookupUnavailable` and the accountId-mismatch exception take the request id, the
     event id and the status code only, with **no cause attached**;
   - read the 200 body as a raw tree or string, and wrap any parse failure the same way;
   - a token-endpoint failure (`OAuth2AuthorizationException`, the Investigator's gap) maps to
     `LookupUnavailable` and carries the OAuth error code only.

   Extend `LogSafetyTest`: a stub that serves a MARKER in a 200 body with a mismatched accountId, in a
   404 body and in a 500 body. Assert that the MARKER is in neither the captured output nor the
   `.dlt` record's headers. Add a reject body whose `reasonText` is the MARKER (and one over 500
   characters) and assert that it is in no log, no problem response and no outbox row. About +40 lines.

3. **The result event's fields come from the row, never the request (class 2/4).** Confirm and reject
   take `requestId` from the path and a body. The outbox event's `accountId`, `type` and `notifyEmail`
   must come from the `work_item` row (the lookup, checked against the event), never the body. One
   sentence in step 4 and one test assertion.

Smaller, no change needed: treating 401/403 as transient is the right fail-closed call even though the
plan's reason is wrong (only 401 evicts the token, Investigator #6). A role that was never assigned
then retries forever instead of sending requests to the DLT. Log it at WARN with the status only.
`decided_by` records CLERK, not which clerk: an audit gap the contract chose. If we do nothing: no
per-clerk trail in the demo, which is acceptable.

## Exposure and Azure

Nothing new reaches the internet. For Deploy (one line, not this card's work): APIM must route
`/api/ops/*` to the Mock CIS behind a `validate-jwt` that checks issuer, audience account-api and the
ops-admin role, and must never route any `/internal/*`. In Azure the lookup's credential follows
NIS-26's open choice (managed identity, or a Key Vault-referenced secret). The plan's
`ACCOUNT_INTERNAL_CLIENT_SECRET` must reach the container as a Key Vault `secretRef`, never a literal
app setting. If we do nothing on Monday: the same gap every service caller already has, tracked on NIS-26.

## Smallest right version, slope, recommendation

- **Smallest right version:** the plan as written, plus findings 1 to 3, about +70 test lines and
  about 10 lines of exception wrapping. This stays inside the L band.
- **Slope:** flat. The plan reuses the gate, ServiceTokens, the allowlist and the no-cause pattern,
  and adds no security mechanism.
- **Recommendation:** proceed once the plan changes the AC #1 proof to "weaken, plus a positive
  control" and names the no-cause rule with its LogSafetyTest cases. Both are FIX NOW at review if
  they are missing.
- **What would change my mind:** if the lane shows that the single-path gate test is enough
  (`/api/**` is one matcher, so a route cannot escape it unless someone adds an earlier matcher),
  finding 1 would shrink to the positive control per route. I would still keep the per-route 403
  tests, because a future `permitAll` above the gate is exactly the regression they catch. If the
  lookup client set a status handler that drops the body, finding 2 would shrink to the parse path.
