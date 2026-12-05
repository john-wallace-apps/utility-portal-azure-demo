# NIS-8 (portal shell) counsel: Pragmatist

Plan at be19c75; facts from the Investigator's report (same folder). Saturday 2026-12-05, about 17:00.

## Read

The frame is right and needed: NIS-9 to NIS-13 all wait on it, and the guard is class 2, so it must
not be trimmed. The plan's tests are what that class needs. Three parts of the plan reach past the
UI lane or past what the demo needs, and one dependency holds the whole UI lane hostage to Platform.

1. **Runtime `config.json` (Approach 1) is the biggest scope creep.** It looks like about 40 portal
   lines. The Investigator found it also touches Platform's files and a check CI runs:
   - `tools/dev/test-ports.sh:15-17` fails CI if `VITE_API_BASE_URL` leaves `.env.example`;
   - `lane-stack.sh:48,56` sets the variable per lane, so each lane would need its own `config.json`;
   - no card writes `config.json` to Static Web Apps (NIS-28 does not mention it);
   - the SWA `index.html` fallback may answer a missing `/config.json` with HTML, which would break
     sign-in on Monday's Azure day. That is the day we can least afford a new failure.

   Build-time `VITE_*` variables, read in one module (`src/config.ts`), meet NIS-26 AC #3 ("no code
   change, only configuration"). They touch zero Platform files and reuse the per-lane mechanism that
   already exists.
   *If we do nothing (defer runtime config):* the Azure portal bundle is built with Entra's values in
   the deploy job, and changing the identity provider means a rebuild. Moving to runtime config later
   changes one file.
2. **The sign-in page is NIS-9's job** (Investigator #14: NIS-9's title is "Sign-in, Overview and
   Billing screens"). Pick one owner. Cheapest: NIS-8 builds a plain sign-in route (one button that
   calls `signIn`, about 20 lines), and NIS-9 builds the designed page with the brand panel and the
   "Create an account" snackbar. NIS-9's card already says so, so no card edit is needed.
3. **Two layouts → one.** `CustomerLayout` and `OpsLayout` differ only in title and nav items, and the
   plan already drives the nav from the route table. Build one `AppLayout` that takes the nav for its
   section. That saves about 60 lines and one set of menu tests.
4. **Phase B waits on NIS-21 (Keycloak realm, Platform lane).** It needs NIS-21 for AC #1 (live
   sign-in) and the screenshot, but the API client needs only NIS-4. If NIS-21 is late, NIS-9 to
   NIS-13 stay blocked until Sunday for no code reason. Merge when the NIS-4 client is done. If NIS-21
   is not merged by then, the live Keycloak check moves to NIS-9's acceptance (it is also UI, and it
   needs a signed-in screen anyway). That is an acceptance-criterion move, so it needs John's word.
5. **Small, keep, it's cheap:** the third `/` case (no account and no `ops-admin`, Investigator "leaves
   out") can reuse the not-authorised page; also gate customer routes on `accountId != null` (D2).
   About 15 lines. Do not add a `silent_redirect_uri` page. `automaticSilentRenew` is already the
   default (#7), so drop that line from the config.

Stale items to fix in the plan text, not in scope: D17 has been resolved (both roles give
`["customer","ops-admin"]`); the repo's theme is still `#1f5f8b`, so the theme work is real.

## Smallest right version and size

Theme, one layout, the route table with placeholder pages, the auth provider with callback and safe
`returnTo`, the session view model, `RequireAuth`, `RequireRole` on `/ops`, an account check on
customer routes, the not-authorised, not-found and callback-error pages, the snackbar, and a
`src/config.ts` that reads the env. Phase B: the client and `/me`.
**About 380-550 code lines** against the plan's 550-750. It stays in band L, with more headroom.
Where it grows: mocking `UserManager` in tests, the callback error paths, and MSW wiring once the
generated handlers land. Keep the re-plan trigger at 1,500. Expect a `package.json` and lock-file
conflict with NIS-4's uncommitted edits: rebase onto NIS-4 before adding oidc-client-ts, and do not
hand-merge the lock file.

## Slope

Flat once item 1 is dropped. With runtime config kept, the card starts building deploy plumbing that
belongs to Platform and adding a CI check change. That is a cross-lane patch with no card.

## Recommendation (ranked)

1. Build-time env in one `src/config.ts`; record runtime config as a gap (*if we do nothing:* one
   rebuild per identity provider). No edits to `.env.example` or `tools/`.
2. Merge after NIS-4 plus the client. Do not wait for NIS-21; carry AC #1's live check to NIS-9 if
   NIS-21 is late (John's call).
3. Plain sign-in route here, the designed page in NIS-9; one `AppLayout`.

## What would change my mind

John or the Architect holds that "same image" binds the static bundle, and Platform agrees to own
writing `config.json` (lanes plus NIS-28) and the CI check change on a card. Then runtime config is
right and costs Platform an hour, not this card. Or: NIS-21 is merged before Phase B's code is done,
and then item 4 is moot.
