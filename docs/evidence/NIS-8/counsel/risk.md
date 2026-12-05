# NIS-8 (portal shell) counsel: Risk steward

Input: the plan at be19c75 and the Investigator's report. Checked against the NIS-4 worktree yaml
(draft): the portal-facing account API has no account id in any path (`/me`, `/account/*`,
`/service-requests/{id}`, `/ops/*`), so the portal cannot pick another account even by mistake.

## My read

Almost nothing here is irreversible. The real class-2 guard is server-side (every service checks
roles; APIM checks `ops-admin`, carried to NIS-27). The portal guard is presentation only, but class 2
names "an ops screen", so the guard and its deletion proof are right and cheap. The irreversible thing
on this card is a secret in git history, and a public PKCE client has none. Rigour belongs on the
guard and on `returnTo`. Theme, layouts and snackbar get happy-path tests and no more.

## How it could malfunction (walked)

1. **The guard fails open while the session loads or errors.** Phase B: `/api/me` is slow, returns
   500 or times out, so `roles` is `undefined`. If `RequireRole` renders the outlet on anything
   except an explicit `roles.includes('ops-admin')`, a customer sees the ops frame. The plan does not
   say what loading or error renders. **Fix in plan:** loading shows a spinner, error shows an error
   page, and the outlet renders only on a loaded session holding the role. Add a test: `/me` fails, so
   no ops page mounts. (One test, about 10 lines.)
2. **A dev fallback session ships.** Phase A has no `/me`. The shortcut "if no loader, use a mock
   ops-admin session", or MSW's `/me` handler, would ship to Azure if it is gated badly. Then every
   user sees the ops screens in the UI. The server still blocks the data, but class 2 names the
   screen. **Fix in plan:** mock sessions live only in `src/test/` and in the MSW handlers. MSW starts
   only under `import.meta.env.DEV` (Phase B), and production code has no default session.
3. **An ops route added later outside `/ops`.** The parent-route guard covers only children of `/ops`.
   If NIS-12 or NIS-13 add `/payment-files` at the top level, it is unguarded and the existing test
   still passes. **Fix in plan:** put `role` on the route table (it already drives the nav). The test
   iterates every route marked `ops-admin` by direct URL. Then the parent-route placement is checked,
   not just hoped for.
4. **`returnTo` as an open redirect.** The tests list absolute and protocol-relative URLs. Browsers
   also read `/\evil.com` as `//evil.com`. **Fix in plan:** carry `returnTo` in the oidc-client-ts
   `state` (stored in sessionStorage, bound to the state check), not as a query parameter read back
   on `/auth/callback`. Validate it with `new URL(v, origin).origin === origin`, and add the backslash
   case to the test.
5. **A customer with no account and no `ops-admin`** (Investigator: the third case of `/`). It is not
   a bypass, because the server returns 403, but it must not become a redirect loop between `/` and
   the not-authorised page. One line in the plan: such a user lands on the not-authorised page,
   with Sign out.

## Never-exempt items, and where they go

- Class 1: `apps/portal/public/config.json` is not in `.gitignore` today (only `.env*`). Add the line
  in the first commit, before the file exists. `config.example.json` holds placeholders only. Tell
  Platform once: config.json is served publicly, and the Entra registration (NIS-26) is an SPA/public
  client with no secret. That message costs nothing and settles it.
- Class 4, carry to whoever adds the App Insights JS SDK (`architecture.md`: "JS SDK in the portal"):
  never set the telemetry user id to a name or email, and drop the query from `/auth/callback` page
  views. Not this card's scope. I am not raising it to John, because no code on this card does it.
- Nothing in NOT DOING is never-exempt.

## Guards against ceremony

The "no `/api/ops` request" assertion is vacuous in Phase A, because placeholder pages call nothing.
Keep it cheap: set MSW `onUnhandledRequest: 'error'` and assert a sentinel ops component did not
mount. No extra approvals, no state, no flagged-grade tests on theme, layout or snackbar.

## Smallest right version, slope, recommendation

The plan as written, plus items 1 to 4 above: about 30 to 50 more lines, mostly tests. Slope: flat.
One guard, one route table, one session holder. Recommendation: proceed with Phase A, with fixes 1, 3
and 4 written into the plan (ranked in that order: fail-closed guard, route-table-driven test,
`returnTo` in state). Fix 2 is a rule for the implementer.

**What would change my mind:** if APIM or the services were not going to enforce `ops-admin` (NIS-27
dropped), the portal guard would become the only guard. Then this is a FIX NOW to John, not polish.
