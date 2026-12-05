# NIS-8 (portal shell) counsel: Architect

Plan at be19c75; Investigator facts used as corrected (D17 resolved; four more `VITE_API_BASE_URL`
holders; no card holds `config.json`; NIS-9 also claims the Sign-in screen).

## Read

The shape is mostly right. There is one route table that also drives the nav. There is one session view
model, filled from `/me` at a single mapping point. The guard sits on the `/ops` parent route and reads
the normalised `/me.roles`, not raw IdP claims, which keeps the Keycloak/Entra difference server-side
(NIS-4 D17). Phase A crosses no unratified seam: the session is injected and nothing calls the API.
The weak point is Approach 1, runtime `config.json`. It creates a new UI/Platform seam that is written
nowhere. The plan's own words, "I'll tell Platform the keys ... when Phase A is pushed", rest a
cross-lane obligation on a message (`lanes.md`: never).

## Challenge the frame: runtime config.json

What I tried: I traced who has to hold the portal's endpoints under each option.
- **Runtime file (plan).** New holders: `config.example.json`, the loader and validator, the
  per-lane local file (no tool writes it; `lane-stack.sh:48` writes per-lane env today), the deploy
  step that writes it on Static Web Apps (no card holds it, NIS-28 is silent), and an SWA route rule so
  that `/config.json` is not caught by the `index.html` fallback (handoff:75; unverified). It also
  removes the variable from four Platform holders (`.env.example`, `test-ports.sh:15-17`, which CI
  runs, `lane-stack.sh:48,56`, and the `vite.config.ts` comment). That is about 40 lines in UI plus
  edits in Platform's files, and a seam to agree.
- **Build-time `VITE_*` (rejected in the plan).** The existing holder already does per-stack config:
  `lane-stack.sh` writes per-lane `VITE_API_BASE_URL`, and the portal reads one root `.env`. Adding
  `VITE_OIDC_AUTHORITY`, `VITE_OIDC_CLIENT_ID`, `VITE_OIDC_SCOPES` and `VITE_IDP_LABEL` follows the
  same path. The SWA deploy (NIS-28) builds with those values, which is how SWA's GitHub Action works
  anyway.
- **Does build-time survive Azure (ADR-006)?** Yes. "Same image" in CLAUDE.md is about the container
  images (architecture §4: "the same images run in both columns"). ADR-004 makes the portal static
  files. Azure only ever uses Entra and local only ever uses Keycloak, so "a rebuild to switch IdP" is
  just the deploy. The tunnel fallback serves the local portal, so pointing it at Entra is an env change
  and a Vite restart. NIS-26 AC #3 ("configuration only, no code change") holds either way.

**Verdict: the frame is wrong on cost, though not on intent.** Build-time env is the smaller,
already-homed shape, so I recommend it. What would change my mind: John wants "one artifact promoted
across environments" as an interview talking point, or the demo needs the Azure-built portal to point
at the local tunnel without a rebuild. In that case keep the runtime file, but Platform's half (who
writes it locally and at deploy, plus the SWA route exclusion) must be a line on NIS-28 and on the
lane-stack owner's card before Phase A merges, not a message.

## Other findings (my seat)

1. **Redirect URIs are a seam, and they need a home on the board.** `/auth/callback` and the `/`
   post-logout URI must match the redirect URIs that NIS-21 (Keycloak) and NIS-26 (Entra SPA) register,
   for every portal origin (`localhost:5183`, `ui.localhost:5184`, ...; `ports.sh:34,40`). The `ui` lane
   runs no Keycloak (`lane-stack.sh:41`), so Phase B's AC #1 signs in from the ui origin against
   another stack's Keycloak. Put "redirect URIs: `<each portal origin>/auth/callback` and
   `<origin>/`; web origins for CORS" as a line on NIS-21 and NIS-26 now.
2. **The no-account, no-ops user is missing from the route table.** NIS-4 D2 (resolved): the
   portal never calls customer endpoints when `/me.accountId` is null. Customer routes need the same
   parent-route guard as ops (`RequireAccount`), and `/` needs a third branch (a "no account linked"
   page). Otherwise a contract rule ends up implemented page by page in NIS-9 to NIS-13. That costs
   about 20 lines plus one test.
3. **One home per fact:**
   - The Sign-in screen: NIS-8 item 7 and NIS-9's description both claim it. Pick one. I suggest NIS-8,
     because sign-in is part of the auth flow. Remove it from NIS-9 in a board edit and note it on this
     card.
   - The role string: Phase A hand-writes `'ops-admin'` once, as a single exported constant. Phase B
     replaces it with the generated roles enum from the spec. Delete the constant; do not alias it.
   - D17 is stale in item 6. Both roles arrive as `["customer","ops-admin"]`, so the link between the
     layouts depends on the session, not on a pending decision.
4. **Azure details to state in the plan, not discover on Monday:**
   - Self-host Roboto (`@fontsource/roboto`), not the Google Fonts CDN. This is consistent with "no
     third-party script" and avoids a CSP or SWA surprise.
   - Set `silent_redirect_uri`, or say that renewal relies on refresh tokens. Keycloak public clients
     and Entra SPA both issue them. The plan sets `automaticSilentRenew`, which is already the default
     (Investigator #7).
   - The App Insights JS SDK (architecture §4) is NOT DOING here. Say so, with "if we do nothing: no
     browser telemetry".
5. **Collisions with NIS-4's uncommitted work.** NIS-4 adds the `gen:api` scripts and devDependencies to
   `package.json`, the lock file and `.gitignore`. Add `oidc-client-ts` in its own commit, and rebase
   onto NIS-4 once it merges, before Phase B.

## Smallest right version

Phase A as planned, with build-time `VITE_*` in place of `config.json`. That is about 40 lines fewer,
and Platform's only edit is new lines in `.env.example` and `lane-stack.sh`, agreed on the card. Add
`RequireAccount`, settle the Sign-in owner, and write the redirect-URI lines onto NIS-21 and NIS-26.
Size: about 450 lines for Phase A, still band L.

## Slope

Neutral to good. The card creates the homes that NIS-9 to NIS-13 will lean on (route table, session,
guards). The one regressive step is a new config mechanism whose other half has no owner.

## Recommendation (ranked)

1. Use build-time `VITE_*`. If John keeps runtime `config.json`, write Platform's half onto NIS-28 and
   the lane-stack card first.
2. Write the redirect URIs and origins onto NIS-21 and NIS-26; add `RequireAccount` and the third `/`
   branch.
3. Give the Sign-in screen one owner (NIS-8), and make the role constant give way to the generated enum.
