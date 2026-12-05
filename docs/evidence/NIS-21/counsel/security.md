# NIS-21 counsel: Compliance and security (2026-12-05)

Input: NIS-21 plan at 6e63a2e; repo at the worktree; Investigator's report (its corrections taken as fact:
nginx's default log format carries referer, user agent and X-Forwarded-For, not only the request line; no
forest tool exists). Read-only.

## Read

The plan is sound on the class-2 shape: the account comes only from an admin-only `account_id` claim,
audiences follow architecture.md §5, only `mock-cis` holds `account.internal`, `/internal/**` gets no route,
CORS echoes one exact origin with no credentials, PKCE S256 is required, direct grants are off, every port is
already bound to 127.0.0.1 (compose line 5), the CI workflows are already `contents: read`, and the test list
proves the right guards by deletion. Query strings carry no PII (the spec's only query params are `status`
and `limit`). Defence in depth holds even if the nginx path rules fail: NIS-16 makes `/internal/**` require
aud `cis-internal` AND role `cis.internal`, which no user token can carry. So the token-scoping tests matter
more than the nginx regex.

The one real class-1 gap is in step 1, **the export**. A Keycloak realm export holds more than client secrets
and passwords: the realm's signing keys (`components."org.keycloak.keys.KeyProvider"`: RSA `privateKey` and
`certificate`, HMAC and AES `secret`), users' `credentials` (`hashedSaltedValue`, `salt`), and any SMTP
`password`. The plan's check covers "client secret or credential value" only. A committed RSA private key is a
secret in the repo and its history (class 1), and anyone holding it can mint tokens the local stack accepts.
GitHub push protection will not catch it: the export holds bare base64, with no PEM header to match.

## Smallest right version (adds about 30 lines of test, no new mechanism)

1. **Export outside the repo, trim before the first `git add`.** Write the raw export to the scratchpad, never
   to `local/keycloak/` (that folder is tracked and mounted into Keycloak's import directory). Delete the
   whole `KeyProvider` component block, so each fresh Keycloak generates its own keys. Delete every user's
   exported `credentials` and write one `{type: password, value: "${DEMO_USER_PASSWORD}", temporary: false}`.
2. **Make the realm-file check an allowlist, not a list of known fields.** Fail on any JSON key matching
   `secret|password|privateKey|certificate|hashedSaltedValue|salt|credential` (any case) whose value is
   not exactly a `${…}` placeholder or empty, and fail if any `KeyProvider` component is present. Run it as
   part of `test-realm.sh` in CI.
3. **Add four token assertions to `test-realm.sh`.** These are class-2 edges the plan leaves out:
   - ops has no `customer` role and jordan has no `ops-admin`. This catches a role leaking through
     `default-roles-demo-utility`: keep that composite at Keycloak's stock contents.
   - service tokens carry neither `account-api` in aud nor `customer`/`ops-admin` (the spec says a service
     token is 403 on every /api operation).
   - `iss` on a client-credentials token fetched from `keycloak:8080` inside the network equals the browser
     issuer. If it does not, services reject every internal call, and the tempting fix is to loosen issuer
     validation.
   - a CORS test with an origin that has the portal origin as a prefix (`http://localhost:5183.evil.test`)
     gets no ACAO header. That proves the `map` is an exact match.

## Smaller points for the implementer (no plan change)

- **nginx `proxy_pass`:** pass the raw URI (no URI part, or `$request_uri`). Never pass `$uri`: it is
  decoded, which brings back the traversal and lets `%0d%0a` split headers. Run the 400 rule against
  `$request_uri`. The existing config uses resolver plus variables, where this difference is easy to miss.
- **Realm flags to set explicitly and assert:**
  - `registrationAllowed: false`;
  - user profile `unmanagedAttributePolicy` left unset (disabled);
  - on every client, standard token exchange off and implicit flow off;
  - on the service clients, standard flow and direct grants off, with no redirect URIs;
  - on the portal, `/` registered only as a post-logout redirect URI (`post.logout.redirect.uris`), not as
    a login redirect URI;
  - `webOrigins` set to the exact origin, never `+` or `*`.
- **CI logs (class 1 and 4):** in the `stack` job, no `set -x` around curl calls that carry `-u client:secret`
  or passwords. Do not echo whole tokens or `docker compose config` (it prints the resolved secrets). Print
  only the claims being asserted. The job needs no `secrets.*`: it runs on `.env.example`'s local-only
  values. Keep it that way, so neither this card nor NIS-23 (end-to-end Playwright test of the move flow)
  needs a GitHub secret, which would be a gated step. Give the job its own `permissions: contents: read`.
- **Class 4 in Keycloak's logs:** the default event listener logs failed logins with the typed username,
  which may be an email. It is local and the data is sample data. Set `loginWithEmailAllowed: false` and
  record a NOT DOING line: "If we do nothing: a mistyped local login may log a sample email in
  Keycloak's container log." Correct the plan's nginx log claim to the real format. It is harmless here:
  the portal and the gateway are different origins, so the browser sends only the origin as the referer,
  never `/auth/callback?code=…`.
- **ops user:** give ops a name and email (Avery Patel, a.patel@example.com, matching the spec example) so
  VERIFY_PROFILE does not block the login. This is not a security point, but without it the PKCE test fails
  before any security assertion runs.

## Slope

No scattering from a security view. The realm file is the one home of the clients. The compose
`:-local-only-…` defaults are a second copy of placeholder values (the NIS-6 precedent). Accept them: these
Keycloak secrets never exist in Azure, where Entra and managed identity replace them.

## Recommendation (ranked)

1. Steps 1 and 2 above: no key material or hashes in the realm file, enforced by an allowlist check in CI.
   This is class 1, so it is not deferrable.
2. The four token and CORS assertions in step 3 (class 2).
3. The CI-log hygiene and the explicit realm flags.

## What would change my mind

If a Keycloak 26.8 import shows that the `KeyProvider` block must be present for the realm to import (I am
fairly sure it is optional, from memory; not run here), the fallback is to keep that block with
`${…}`-placeholder keys, or to let a kcadm init container generate the keys at start. Either way, no key
gets committed.
