# NIS-8 (portal shell) counsel: User advocate

Plan at be19c75; facts from the Investigator's report (same folder). 2026-12-05.

## Read

It is the next thing: NIS-8 is top of the UI queue (ordinal 1000), it blocks NIS-9 to NIS-13, and
John said "1. yes" to Phase A now. The scope fits what the demo needs: the frame, sign-in, gating and
the snackbar. The NOT DOING list is right. My concerns are moments the audience would see: a sign-out
in the middle of the demo, a blank or looping page, and two cards each building the sign-in screen.

## Smallest version that is right (about +40 to 60 lines on the plan's 550-750)

1. **No sign-out in the middle of the walkthrough.** If Keycloak's default access-token lifetime still
   applies, it is 5 minutes (from memory; Platform can check on NIS-21). That is shorter than a 10-15
   minute demo. The plan sets no `silent_redirect_uri` (Investigator #7), so renewal depends on a
   refresh token. As written, the "if we do nothing" line on refresh tuning means the presenter gets
   sent to the sign-in page mid-demo. Add a Phase B check: "still signed in after the access token
   expires". To prove it, run once with a 1-minute lifespan. Separately, ask NIS-21 to set a demo
   lifespan of about 30 minutes. Entra's default lifetime is long enough.
2. **No blank screen, no flash, no dead end.** Name every session state and give each one a screen:
   - *Loading* (config, callback, `/me`): a centred spinner. Never redirect to sign-in while loading,
     or every reload flashes the sign-in page.
   - *Signed in, with no account and no `ops-admin`*: the plan has no screen for this
     (Investigator, "what the plan leaves out"). Show a "No account is linked to this sign-in" page
     with Sign out. Under the current `/` rule this user lands on the not-authorised page, and its
     "Back to your account" link sends them to `/` again, a loop.
   - *Not authorised*: the link goes to the user's own home, worked out by role. Sign out is
     reachable from every error page, including config, callback, not-found and no-account.
   - *Both roles*: decision D17 is now resolved (Investigator #2), so build the link between the two
     layouts now rather than leaving it pending.
3. **One owner per screen and nav target.**
   - The sign-in screen is in both NIS-8 item 7 and NIS-9's title (Investigator #14). NIS-8 should
     own it: AC #1 cannot be shown without it, and it is the audience's first screen. Take it out of
     NIS-9's scope on the board.
   - The customer nav's "Service requests" has no list route: the routes are `/requests/new` and
     `/requests/:id`, and no list endpoint is visible. Write down where it goes. I would guess the
     wizard, as the design shows; ask John if the design differs.

## Smaller points (no plan change; do them while building)

- **The core demo moment is customer and clerk side by side.** Keycloak's session cookie covers every
  tab in a browser, so a second tab silently signs in as jordan again. Put the clerk in a private
  window, and add that to NIS-31 (demo script) along with rehearsing sign-out (Entra shows an account
  picker). The ops app bar's "· Operations" label is what tells the audience which window is which,
  so keep it clearly visible.
- **Logo:** an invented mark or a plain wordmark for "Demo Utility Co.". Nothing that echoes the
  colours or logo of the interviewing utility's group.
- **Roboto:** self-host it (`@fontsource/roboto`), not the Google Fonts CDN. That is consistent with
  "no third-party scripts" and works offline if the tunnel fallback is used.
- **Phone width:** the PRD keeps "nothing breaks at phone width" in scope. Wrapping is fine, but the
  avatar menu must stay on screen.

## Slope

Flat. One frame, one route table that also drives the nav, one session model. The additions above are
states of things the plan already has; none of them is a new mechanism.

## Recommendation

Proceed with Phase A as planned, with change 2 (session states) and change 3 (sign-in ownership and
the nav target) folded in now. Add change 1 (token expiry) to Phase B's checks, and carry the request
to NIS-21.

## What would change my mind

- If NIS-21 already sets a long token lifespan, or the demo uses only Entra, drop change 1 to a note.
- If the design shows a requests list, the customer nav's target becomes a small route for NIS-11,
  not the wizard.
- If John wants NIS-9 to keep the sign-in screen, NIS-8 ships a bare button page that NIS-9 restyles.
