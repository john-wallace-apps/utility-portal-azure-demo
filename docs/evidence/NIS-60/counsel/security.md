# NIS-60 counsel: Compliance and security (plan mode)

Plan read at dfb30c4, with the Investigator's corrections. Read 2026-12-06. Seat trigger: tokens and
managed identity (Entra OAUTHBEARER sign-in to Event Hubs).

## Read

The security shape is right. Plan (B), azure-identity plus one explicit callback, keeps the
authorization decision where ADR-009 put it: per-hub Entra roles in Bicep, `disableLocalAuth: true`,
no key anywhere (Investigator 9). The card adds no secret. The JAAS value is only the module name, and
Kafka logs `sasl.jaas.config` as `[hidden]` anyway. It adds no namespace-wide right. The token never
crosses into code we write beyond one hand-off, and Kafka's own login refreshes it (Investigator 14).
I checked for a client-secret path: no `AZURE_CLIENT_SECRET`, `AZURE_TENANT_ID` or federated-token
env sits in any yml, Bicep or Java on main or on `origin/NIS-25-azure-iac`. So in Azure,
DefaultAzureCredential gets past its EnvironmentCredential step and lands on the managed identity
named by `AZURE_CLIENT_ID`, which is set on every app and on the job (apps.bicep:171, 242). Option (A)
would switch itself on from the hostname, and that is harder to audit. I agree with rejecting it.

Never-exempt check: class 1 (secret) is held by design. Class 2 (wrong account) depends on Bicep roles,
not on this code, so a bug here fails closed (no token, or a token with no rights). Class 4: the
handler sees no customer data. Its one data-like value is the principal name (below).

## Smallest version that is right (my three changes, ranked; about +15 code lines, +3 tests)

1. **Refuse anything but `security.protocol=SASL_SSL` in `configure()`.** The configs map Kafka passes
   to `configure()` holds the client settings. Without this check, a typo such as `SASL_PLAINTEXT` in
   one env value would make the client offer a bearer token over a cleartext socket. Event Hubs
   probably drops that connection before SASL, but that is a guess, and the check is one line. It
   joins the host check and the mechanism check, with its own refusal test and a guard proof.
2. **Make the host check a strict suffix match after parsing.** Lower-case the host, strip any
   `SASL_SSL://`-style prefix and the `:port`, then require `endsWith(".servicebus.windows.net")`, with
   the leading dot. Tests to add next to "non-servicebus host refused":
   `x.servicebus.windows.net.evil.example:9093` is refused, `evilservicebus.windows.net:9093` is
   refused, and an upper-case host is accepted. A `contains` check or a regex without an anchor is the
   usual way this guard fails.
3. **Settle `principalName()` (Investigator 15) without parsing the token.** Return a fixed
   non-identifying string, or the `AZURE_CLIENT_ID` value, which is a client id and not a secret or a
   customer value. Do not decode the JWT for `upn` or `oid` claims, as Microsoft's sample does: that
   adds a JWT library and more code that handles the token, and it gains nothing on the client side.
   Whatever is chosen, the test asserts that the principal name never contains the token value.

Already right, keep it: error messages name settings and never values; the credential-failure test
asserts that no token text appears; the test fixture's token is an obvious fake string. Also log
nothing from `handle()` at INFO. azure-identity's own INFO line ("getToken() result ... SUCCESS")
carries no token. Leave MSAL's PII logging at its default (off).

## Notes, not changes

- **Laptop probe (NOT DOING mitigation).** This is acceptable as written, under John's own az CLI
  identity with no role added. Subscription Owner gives no data-plane rights, so the expected result
  is an authorization refusal after authentication succeeds. If the produce succeeds instead, someone
  holds a broader data role than ADR-009 allows. Treat that as a finding for NIS-25, not as a pass.
  The probe touches a live service, so it is the builder's call under the card. A counselor does not
  run it.
- **Env placement (Investigator 11, 12).** The four SASL names carry no secret, so putting them in
  `common` would not leak anything, and notification-worker would just ignore them. The only security
  rule is that they stay plain `{ name, value }` entries. test-arm.sh's secret-name check already
  passes for them. Where they go is Deploy's call. mock-cis's missing `KAFKA_BOOTSTRAP_SERVERS` is a
  bug that makes the app fail, not an exposure.
- **CI.** No workflow change, so permissions and OIDC are not affected.

## Slope verdict

Flat. One class, one dependency already in the image set (with the Netty exclusion), and no new
mechanism. It also closes the only remaining case for a SAS key on Event Hubs.

## Recommendation

Proceed with (B) and changes 1 to 3 folded into the existing tests and guard proofs.

## What would change my mind

- If any app ever gets `AZURE_CLIENT_SECRET` (for example, to reuse service-security's
  client-secret grant), DefaultAzureCredential would silently prefer it over the managed identity.
  Then the handler should build `ManagedIdentityCredential` with the client id in Azure, rather than
  the default chain.
- If Event Hubs turns out to accept a SASL handshake on a non-TLS path, change 1 moves from cheap
  insurance to required.
