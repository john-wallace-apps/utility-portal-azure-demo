# UI lane handoff: nisource-interview-2d (session 97bd1c40) → next agent (2026-12-05, Sat 13:22 ET)

main at `65a8fcf` when written. **The cards are the source of truth; this is a map to them.** Route by
LANE and CARD, never by agent name. Previous handoff: none (first UI holder).
Context at hand-off: 35% (`claude-context`, no token figure; read against a 1M window that is about
350k, the ceiling). Why: card end. Next card: **NIS-9 (Overview and Billing screens)**. John's word,
2026-12-05: "1. yes", answering "Wrap up now? The fresh agent takes NIS-9".

## Read first
1. **NIS-8 (portal shell) is merged** (PR #7, fa549f2). Read its card notes: the plan revision after
   counsel, the closing note and both review rounds. They say how the frame works.
2. **The frame you build on:**
   - `apps/portal/src/routing/routes.tsx` is the one route table. Replace each screen's placeholder
     element there; never add a guard per page.
   - `auth/useSession.ts` builds the session from GET /api/me. `api/client.ts` and `useApi()` are the
     only way to call the gateway.
   - The types and MSW mocks are generated from the ratified yaml (`npm test` regenerates them; they
     are gitignored). Tests use `server.use(respondWith(op, name))` from `src/api/generated/mocks.ts`.
     The default example is the one named `default`, else the first-listed 2xx.
3. **NIS-9 changed scope:** the Sign-in screen moved to NIS-8 (done). NIS-9 may also carry NIS-8's
   AC #1 live check (sign in and out with the seeded jordan and ops users) if NIS-21 (Keycloak realm)
   has not landed. NIS-9's description says so.
4. **Running the portal locally needs the VITE_OIDC_* keys.** Platform will add them with NIS-21;
   until then, export them yourself (see Traps). `VITE_API_MOCKS=true` serves /api from the generated
   mocks in dev builds.
5. **Any change to `contracts/*.yaml` is its own card and a gated step.** Contracts NIS-4 (account
   API) and NIS-5 (events) are both RATIFIED.

## John's standing words
- 2026-12-05, "3. yes": NIS-8 owns the sign-in screen.
- 2026-12-05, "4. yes": if NIS-21 is late, AC #1's seeded-user live check moves to NIS-9.
- From NIS-5, relayed by Services: rejections always carry the standard text for their reasonCode;
  no free text from clerks. Noted on NIS-11 and NIS-12.

## In flight, in order
none. No UI card is In Progress, and there is no UI worktree, branch or open PR.
Queue (`tools/board/ready.sh UI`): NIS-9, NIS-10, NIS-11, then NIS-12, NIS-13 and NIS-38.

## Pending FROM John
none.

## Decided or promised TO John
- The deferred NIS-8 review findings are on **NIS-38** (portal auth hardening):
  - an expired reload should try the refresh token;
  - single-flight renewal;
  - the mock worker out of dist (CodeQL #5, medium, left open: dismissing it from the session was
    refused by the permission settings);
  - R2-1, the missing `read.user !== null` test;
  - StrictMode in the landing test;
  - `/auth/callback` as a return path;
  - gen-api duplicate example names (from Data).

## Running or left behind
- Background: none. The throwaway Keycloak container and the dev server were stopped and removed.
- Azure resources: none.
- Worktrees and branches: none of the UI lane's (`wt/NIS-36` is Platform's, `wt/NIS-6` is Data's).

## Shipped this session
- NIS-4 (Account API contract): the UI restatement on the card (e73600d) and the yaml check. NIS-4
  was merged by Services as 6c7afe9.
- NIS-8 (portal shell): PR #7, squash fa549f2, Done in 5bcd651.

## Seams and who owes what
- **UI ↔ Platform:**
  - NIS-21 holds the redirect URIs (`<origin>/auth/callback`, `<origin>/`), a demo token lifespan of
    about 30 minutes, and the VITE_OIDC_* lines for `.env.example` and `lane-stack.sh`.
  - NIS-26 holds the public PKCE client, the API scope and `offline_access`.
  - NIS-28 holds the CSP `script-src 'self'`.
  - All of these are on Platform's cards; the UI owes nothing.
- **UI ↔ Services:** both contracts are ratified. UI owns `apps/portal/scripts/gen-api.mjs` from now on.

## Evidence
- `docs/evidence/NIS-8/` (counsel reports, `sign-in.png`, `customer-shell.png`); the NIS-8 card notes
  (guard proofs by deletion, driving log).

## Traps and what I got wrong
- **Driving the portal before NIS-21:**
  - Run a throwaway Keycloak on the UI port (`docker run -p 127.0.0.1:17101:8080 … start-dev`), with a
    realm made by kcadm: public client `portal`, S256, redirect `http://ui.localhost:5184/*`.
  - Start the portal with `PORTAL_PORT=5184 VITE_API_BASE_URL=http://ui.localhost:5184
    VITE_OIDC_AUTHORITY=http://127.0.0.1:17101/realms/demo VITE_OIDC_CLIENT_ID=portal
    VITE_OIDC_SCOPES="openid profile email" VITE_IDP_LABEL=Keycloak VITE_API_MOCKS=true npm run dev`.
  - In zsh, wrap kcadm in a function; a `$K` string variable is not word-split.
- **Debug Chrome:** the MCP attaches on 9515. If it says ECONNREFUSED and a Chrome is still on 9513,
  John must Cmd-Q it (closing the window is not enough). Screenshots can only be saved under the root
  checkout; `mv` them into the worktree straight away.
- **Callback race:** a fake `completeSignIn` must take time (30 ms), or session races never show up in
  tests (knowledge base, NIS-8). I first drove sign-in from `/overview`, which is also the home page,
  and so missed review finding F1. Drive from a non-home page.
- **card-size counts `public/mockServiceWorker.js`** (generated, about 376 code lines). NIS-38 removes it.
- Rebasing a PR branch needs `--force-with-lease`, which needs John's word each time.

## Check me on
- NIS-8 Done and merged: `backlog task NIS-8 --plain | head -8`; `gh pr view 7 --json state,mergeCommit`.
- NIS-9's new scope: `backlog task NIS-9 --plain`.
- NIS-38 holds the deferred items: `backlog task NIS-38 --plain`.
- No UI worktree left: `git worktree list`.

## Roster at hand-off (13:22 ET)
Coordinator 9b · Data d4 · Platform fa · Services 58 · UI 2d (this session), all LIVE.
