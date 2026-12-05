# NIS-8 (portal shell) counsel: Compliance and security

Plan at be19c75, Investigator facts applied (D17 resolved: `/me.roles` is `customer`, `ops-admin` or both).

## Read

The plan is sound on the main questions. The client is public with PKCE, so there is no client secret.
The portal never sends an account id. Ops gating sits on the parent route, and the test asserts that no
`/api/ops` request is made. `returnTo` must be same-origin. The plan bans `dangerouslySetInnerHTML` and
third-party scripts. The portal guard is presentation only. Class 2 is actually enforced by the services
and by APIM `validate-jwt` (NIS-27). So the portal can never stop a customer from calling an ops
endpoint, and it should not try.

The UI must still never *render* an ops screen to a non-`ops-admin` (class 2's "screen" clause). The
gaps are in the states the plan does not name, not in the happy path.

**Token storage: sessionStorage is acceptable here. I agree with the plan.** What it costs: an XSS
bug could read the access token and the refresh token from the same tab. The token lifetime and the
server-side checks limit that, and the stakes are fake data. Keeping tokens in memory instead would
mean a silent sign-in round trip on every reload in a live demo. The plan's two mitigations are the
right ones. A cheap third one is a Content-Security-Policy `script-src 'self'` in
`staticwebapp.config.json` (Azure only; Vite dev needs inline scripts). Put it on NIS-28 (Static Web
App deploy) or add it in this PR if the file lives under `apps/portal/`. If we do nothing: one XSS
bug becomes token theft rather than defacement.

## Ranked changes (all in this card, about 40 to 60 lines with tests)

1. **The guard fails closed. Tests cover the states it is in before it knows who the user is.**
   - While the session is loading, `RequireRole` renders a spinner, never the outlet.
   - If `/me` fails or `roles` is missing, the user gets not-authorised or sign-in, never the outlet.
   - The check is strictly `roles.includes('ops-admin')`, read from the session view model only. Never
     fall back to raw token claims when `/me` fails. That would be a second holder of "who is ops",
     and it reads the wrong claim on one of the two identity providers.
   - Add tests for "loading" and "/me rejected". Prove the guard by mutation as well as deletion:
     make it render the outlet while loading, and watch a test fail. Deleting the guard does not
     catch a guard that fails open.
   - The `/` redirect needs its third branch: a user with no account and no `ops-admin` gets a
     "no account linked" page. It never lands on `/overview`, where customer calls would be made (D2).
2. **Sign-out and a change of user clear everything.** The demo switches from jordan to ops in one
   browser, which is the class 4 cross-account case in the UI.
   - Sign-out does `removeUser()` and then `signoutRedirect` with `id_token_hint`. That ends the
     Keycloak or Entra SSO session, so the next sign-in can pick a different user and is not silently
     jordan again.
   - In Phase B, `queryClient.clear()` runs on sign-out and whenever the token's `sub` changes.
   - Test: sign out, then render as another user, and none of the first user's cached data appears.
3. **Harden `returnTo` and the callback URL.**
   - Validate with `new URL(returnTo, location.origin)`. Its `.origin` must equal `location.origin`,
     and the raw value must start with `/` but not with `//` or `/\`. Browsers read `/\evil.example`
     as protocol-relative.
   - Test `//x`, `/\x`, `https://x` and `javascript:alert(1)`.
   - Carry `returnTo` in the OIDC `state` option of `signinRedirect`, not in a query parameter. Still
     validate it when it is read back.
   - After `signinCallback`, navigate with `replace`, so the `code` and `state` do not stay in history.

## Smaller notes (no change needed, for the implementer)

- **Access token.** Phase B sends the access token, never the id token. For Entra, `oidc.scopes` must
  include the API scope, or the token's audience is Graph and APIM rejects it. Tell Platform this with
  the config keys (NIS-26).
- **Logging.** Never call `Log.setLogger(console)` or raise the oidc-client-ts log level in a build.
  At debug level it can print claims, including name and email. I am guessing at the library's exact
  output; that it is off by default is my belief, not something I checked.
- **MSW.** Start the dev worker only under `import.meta.env.DEV`. A production build that intercepts
  fetch would hide real 401 and 403 answers. A missing auth failure is worse than a loud one.
- **Config.** `config.json` holds no secrets, which is correct for a public client. It needs no
  integrity check beyond being served from the same origin.

## Slope

Flat. One guard, one session holder, one config file, and no new mechanism. The three changes
tighten states the plan already owns. They add no rules.

## Recommendation

Proceed with Phase A, with changes 1 to 3 written into the plan's Tests and "For the implementer"
lists. Record the CSP header as a gap on NIS-28, unless the file is UI's.

## What would change my mind

- If the portal ever held a confidential client or a secret in `config.json`, I would block it.
- If a third-party script or analytics tag were added, I would move token storage to memory.
- If NIS-27 (APIM) dropped role checks on ops routes, the portal guard would become the only gate,
  and that would be a class 2 escalation to John, not something this card can fix.
