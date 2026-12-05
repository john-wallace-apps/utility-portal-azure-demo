---
id: NIS-21
title: 'Local gateway routes and Keycloak realm: users, roles, account claim, clients'
status: Done
assignee:
  - platform
created_date: '2026-12-05T05:34:57Z'
updated_date: '2026-12-05 20:25'
labels:
  - sat
dependencies:
  - NIS-2
  - NIS-4
priority: medium
ordinal: 3400
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-23, NIS-24, NIS-26.
Lane: Platform. Risk flag: flagged. Counsel: yes. Plan on this card before code.

nginx routes `/api/**` per the ratified contract (customer paths to the Account Service, `/api/ops/**` to the Mock CIS), CORS for the portal, and never routes `/internal/**`. Keycloak realm export: users `jordan` (customer, `account_id` claim 0000-1234-56) and `ops` (ops-admin), a public PKCE client for the portal, confidential clients for service-to-service calls.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 /internal/** is not reachable through the gateway (test)
- [x] #2 Tokens for jordan carry account_id and role customer; ops carries ops-admin
- [x] #3 Realm imports automatically on docker compose up
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan (2026-12-05 13:52 ET, nisource-interview-95)

**Still wanted?** Yes. If we do nothing: the portal cannot sign in (UI is waiting on the VITE_* keys), Services has no realm to get tokens from, and NIS-23, NIS-24 and NIS-26 stay blocked.

**Scope.** This is the smallest version that lets the portal sign in locally and call /api through the gateway, with the identities from architecture.md §5.
- One realm, `demo-utility`, imported on `docker compose up`.
- Two users: jordan (customer, account_id 0000-1234-56, admin-only attribute, Jordan Rivera, j.rivera@example.com) and ops (ops-admin, no account_id).
- One public PKCE portal client and four confidential service clients.
- nginx routes /api/ops/** to Mock CIS and /api/** to Account Service. /internal/** and everything else gets 404. CORS is set for the stack's portal origin.
- The four VITE_* keys go in .env.example and lane-stack.sh.
- Done: AC #1-#3 checked, the tests below green locally and in CI, and the realm driven on the platform lane stack with a real browser-style PKCE login.

**Goal.** M1 local demo: sign-in and the gateway for the move flow. Also the local half of the identity model that NIS-26 mirrors in Entra.

**Approach.**
1. `local/keycloak/demo-utility-realm.json`. I build it on a running Keycloak with kcadm, export it, trim it, then replace every secret with a placeholder. Keycloak's import resolves `${ENV}` placeholders.
   - Realm roles: customer, ops-admin, cis.internal, account.internal.
   - User profile: declarative. `account_id` can be viewed and edited by admin only. jordan cannot change it through the account console or the account REST API.
   - Client `portal`: public, standard flow only, PKCE S256 required, direct grants off. Redirect URIs `${PORTAL_ORIGIN}/auth/callback` and `${PORTAL_ORIGIN}/`. Web origin `${PORTAL_ORIGIN}`. An audience mapper for `account-api`. A user-attribute mapper puts `account_id` in the access and ID tokens. Realm roles come in `realm_access.roles`.
   - Access token lifespan: 30 min. Refresh tokens stay on (Keycloak's default for public clients).
   - Confidential clients `account-service`, `notification-worker`, `payment-processor`: client credentials only. Their service accounts hold realm role cis.internal, and an audience mapper adds `cis-internal`.
   - Confidential client `mock-cis`: holds account.internal, with audience `account-internal`. It is the only holder.
   - Every client secret is `${<SVC>_CLIENT_SECRET}` and the user passwords are `${DEMO_USER_PASSWORD}`. Values come from .env.
2. `docker-compose.yml`:
   - keycloak gets the five secrets plus `PORTAL_ORIGIN=http://${STACK_HOST}:${PORTAL_PORT}`, with `:-local-only-…` defaults so a pre-NIS-21 .env still starts. This follows the NIS-6 DB password precedent.
   - The gateway gets the same `PORTAL_ORIGIN` and moves to nginx's templates dir (envsubst at start).
   - x-service gets `JWT_ISSUER_URI=http://${STACK_HOST}:${KEYCLOAK_PORT}/realms/demo-utility` (the issuer the browser sees, from KC_HOSTNAME) and `JWT_JWK_SET_URI=http://keycloak:8080/realms/demo-utility/protocol/openid-connect/certs`. The names are NIS-16's.
3. `local/nginx/default.conf.template`:
   - /api/ops/ → mock-cis:8080. /api/ → account-service:8080. The path is passed unchanged, because services serve /api/** themselves.
   - A request whose raw URI holds `;`, `\`, `..`, `%2e`, `%2f` or `%5c` (any case) gets 400. `/api/ops/..;/..;/internal/x` would otherwise pass nginx and Tomcat would normalise it to /internal/x.
   - /internal/** gets an explicit 404, and the default location stays 404.
   - CORS: only `${PORTAL_ORIGIN}` is echoed. Preflight returns 204 with methods GET, POST, PUT, OPTIONS and headers Authorization, Content-Type, Idempotency-Key, traceparent. traceparent is exposed. `Vary: Origin`. No credentials (bearer only). Upstream CORS headers are hidden.
   - The health routes stay as they are.
4. `.env.example`: the five local-only secrets, plus VITE_OIDC_AUTHORITY=http://localhost:17001/realms/demo-utility, VITE_OIDC_CLIENT_ID=portal, VITE_OIDC_SCOPES="openid profile email", VITE_IDP_LABEL=Keycloak. `lane-stack.sh env_file` writes the per-stack VITE_OIDC_AUTHORITY from the stack's host and KEYCLOAK_PORT, and `compose()` unsets it. test-ports.sh checks that the .env.example authority is the main Keycloak.
5. NIS-2's note (lane-stack down refuses a non-vite listener) is already in lane-stack.sh at cmd_down. I verify it and build nothing.
6. Tests (flagged, written with the code):
   - `tools/dev/test-gateway.sh`: a private docker network, two stub upstreams (nginx echoing their name and the raw URI) under the aliases account-service and mock-cis, and the real gateway template.
     It asserts: /api/account/summary reaches account-service; /api/ops/work-queue reaches mock-cis; /internal/payments:batch is 404; `/api/ops/..;/..;/internal/x`, `/api/%2e%2e/internal/x` and `/api/..%2finternal/x` never reach a stub; /actuator/env is 404; CORS is echoed for the portal origin; an evil origin gets no ACAO; preflight returns 204.
   - `tools/dev/test-realm.sh`: runs `docker compose up --wait keycloak` (proves AC #3), then:
     - a full browser-style PKCE login by curl (auth GET, login form POST, code exchange) for jordan and ops;
     - decodes the tokens: jordan has account_id 0000-1234-56, customer and aud account-api, with no cis-internal and no internal roles; ops has ops-admin and no account_id;
     - a password grant on portal is refused, and an auth request without code_challenge is refused;
     - client-credentials tokens: each cis caller gets aud cis-internal and cis.internal with no account.internal; mock-cis gets account-internal and account.internal;
     - jordan's attempt to change account_id via the account REST API leaves it unchanged;
     - no client secret or credential value in the realm file is anything but a `${…}` placeholder.
   - A new CI job `stack` (ubuntu, docker) runs both. It is not added to the ruleset's required checks: that's a gated step and not needed for this card.
   - Prove by deletion: the traversal 400 rule, the /internal 404, the CORS origin map, the admin-only permission on account_id, the PKCE-required attribute, and the audience-mapper scoping. Commands and failures go on the card.
7. Drive it: `lane-stack.sh up platform`. Sign in at platform.localhost:5187 as jordan and as ops in the debug Chrome, and call /api/me through the gateway with the real token. It answers 502 until Account Service exists, which still proves the CORS and the route.

**Options considered.**
- (a) Redirect URIs for all five lane origins in one static realm, as NIS-8's note suggests. vs (b) one `${PORTAL_ORIGIN}` per stack. **Chose (b).** Each stack's Keycloak serves only its own portal, so the exact origin is tighter and makes no ports.sh copy that can drift. UI is told.
- Secrets in the realm export vs placeholders vs a kcadm init container. **Placeholders**: one file, and Keycloak does the substitution natively. The fallback, if substitution fails on 26.8, is a kcadm init container: stop and re-plan.
- nginx `map` for CORS vs the services doing CORS. **The gateway**: APIM does it in Azure (NIS-27), so the services stay CORS-free in both places.

**Reversibility.** The realm and client ids (`demo-utility`, `portal`, the service client ids) and the env key names are contracts between lanes; the portal, services and NIS-26 read them. I name them once here and in architecture.md §5. A local realm is re-imported on a fresh Keycloak (no volume), so it costs nothing to change.

**What already knows this.**
- architecture.md §5: audiences and roles. I build from it and add the client ids and realm name there.
- database.md: the seed user values. Read only.
- ports.sh: ports and host. Read via env only.
- NIS-16's card: the JWT env names, which I use as written.
- account-api yaml: the /api paths. The gateway routes by prefix only and holds no path list.
- New facts this card holds: the realm name, client ids, secret key names and PORTAL_ORIGIN.

**Forest signals and grade.** One new holder per fact. The realm file is the only home for the clients. Grade: no scattering. I'll run the forest tool at build.

**Debt.** Adds `.env` keys with local-only defaults in compose (the NIS-6 pattern), which is a second place a placeholder lives. Removes nothing.

**NOT DOING.**
- TLS on the local stack. If we do nothing: http only on loopback, as today.
- Gateway rate limiting. If we do nothing: APIM does it in Azure (NIS-27); locally there's none.
- Wiring service client-credential env (token URI, client id, secret) into each service container. Services names the keys when they first call another service (NIS-15/18/19), then adds the compose lines through Platform. If we do nothing: secrets sit in .env and Keycloak, unused until then.
- Entra (NIS-26) and tunnel redirect URIs (NIS-24).
- Making the stack job a required check. If we do nothing: it is advisory until John adds it to the ruleset.

**The way out.** Refusals: a bad path or a foreign origin gets 400 or 404 or no CORS. The user's exit is the real path. A signed-out user gets the Keycloak login. No dead ends.

**Other handlers.** None: not an input-handling change.

**Conflicts with principles.** None. Azure-first holds: Keycloak and nginx are the local stand-ins ADR-006 names for Entra and APIM.

**For the implementer.**
- Never-exempt class 1: no secret in the realm file, the repo or a log. Only placeholders and local-only .env.example values.
- Class 2: only mock-cis holds account.internal; no user token gets an internal audience; ops-admin only for ops; /internal never routed.
- Class 4: no names or emails in nginx logs. The default access log carries the request line only, and query strings have no PII here.
- Same config locally and in Azure: issuer and JWKS from env.

**Size band.** L (301-1,000): about 250 realm JSON, 70 nginx, 300 tests, 40 compose, lane-stack and CI.
**Re-plan trigger.** Over about 1,500 code lines, placeholder substitution not working, or review round 3.
**Counsel.** Yes (flagged, L, seams with Services, UI and NIS-26). Situational seat: Compliance and security (auth, secrets).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
From NIS-2 (John, 2026-12-05): `tools/dev/lane-stack.sh down` stops the process group of the listener on the stack's portal port. Before killing that group, check that the listener's command line contains `vite`, and refuse otherwise (name the holder). NIS-2 review round 2, R2-F1: a hand-run Vite sharing a group with a task runner or shell would take that group with it.

2026-12-05 from NIS-4 (Account API contract) counsel and John's decision, relayed by Services; details on the NIS-4 card (backlog/tasks/nis-4 - Account-API-contract-ratify-the-OpenAPI-spec-for-customer-ops-and-internal-endpoints.md). Keycloak: account_id attribute admin-only (not editable in the account console); a second audience cis-internal for service clients, with role cis.internal; user tokens use audience account-api; realm users' name, given_name and email match the CIS seed (Jordan Rivera, j.rivera@example.com).

2026-12-05 from NIS-8 (portal shell) counsel, relayed by UI; details in NIS-8's counsel note on main at b4dd7e5. (1) Register two redirect URIs for every portal origin: <origin>/auth/callback (sign-in) and <origin>/ (post-logout). Origins: each lane's port-block portal per tools/dev/ports.sh (5183, ui.localhost:5184, ...). (2) Set the access-token lifespan to about 30 minutes for the demo, or enable refresh tokens on the public portal client. The portal renews with the refresh token and has no silent-renew iframe, so a 5-minute default without refresh signs the presenter out mid-demo. (3) Phase B portal config is build-time VITE_OIDC_AUTHORITY, VITE_OIDC_CLIENT_ID, VITE_OIDC_SCOPES and VITE_IDP_LABEL; UI will ask Platform to add them to .env.example and lane-stack.sh.

2026-12-05 13:05 ET, seam note from NIS-5 (event contracts; Services, nisource-interview-58; John agreed its counsel). The one home for these identities is architecture.md §5 (internal-audience table), landing in NIS-5's PR: build from it.
- A `mock-cis` client is the ONLY holder of role `account.internal`, audience `account-internal`. Its secret comes from .env and is never in the realm export. It joins the existing `cis-internal` audience from NIS-4.

2026-12-05 12:52 ET, seam note from NIS-8 (portal shell, merged fa549f2; UI, nisource-interview-2d). The portal reads four build-time keys and shows a "portal isn't configured" page if any is missing:
- VITE_OIDC_AUTHORITY: the Keycloak realm URL, per lane from that stack's KEYCLOAK_PORT.
- VITE_OIDC_CLIENT_ID: the public PKCE client from this card.
- VITE_OIDC_SCOPES: "openid profile email" locally; Azure adds the API scope and offline_access (NIS-26).
- VITE_IDP_LABEL: "Keycloak" locally, "Microsoft" in Azure.
Add them to .env.example and, per lane, to tools/dev/lane-stack.sh. The client's redirect URIs are <portal origin>/auth/callback and <portal origin>/. Optional: VITE_API_MOCKS=true serves /api from the generated mocks, in dev builds only.

2026-12-05 13:40 ET, Platform (nisource-interview-95):
- Correction: the plan's heading stamp "13:52 ET" was a guess. The plan was written at about 13:36 ET.
- Spike done (throwaway container, removed): Keycloak 26.8 resolves ${ENV} placeholders in an imported realm. The client secret came from env, and the literal placeholder was refused. Plan approach 1 holds.
- Seam from NIS-16 (Services, nisource-interview-9d): services read roles from ONE claim path per environment. JWT_ROLE_CLAIM=realm_access.roles locally; required, no default. So customer, ops-admin, cis.internal and account.internal are all realm roles (as planned). Compose x-service gets JWT_ROLE_CLAIM=realm_access.roles beside JWT_ISSUER_URI and JWT_JWK_SET_URI (plan step 2 adds this key). Services adds CIS_DB_* and SEED to .env.example in their own PR.
- Promised Services: add services/service-security/ and services/test-support/ to the Services row of docs/process/lanes.md. It's a rule-file change, so it gets its own small card, not this PR. Until then Services treats them as Services under the services/pom.xml shared-file rule.

## Senior Counsel — plan (2026-12-05 13:45 ET)
**Seats:** Investigator, then User advocate, Risk steward, Architect, Pragmatist. Situational: Compliance and security (trigger: auth, roles, audiences, secrets). No Operator: no Azure resource. Reports: docs/evidence/NIS-21/counsel/ (in the PR). The worktree was unchanged by the seats.
**Facts (Investigator, changed the plan):**
- /api/me answers Spring's 404 on main, not 502. The portal then shows its error page (it fails closed on /me).
- nginx's default log also carries addr, referer, UA and XFF. Still no PII on these routes.
- Keycloak and nginx are architecture.md §4, not ADR-006.
- No forest tool in this project.
- A bare `docker compose` in a worktree drives upd-main.
- The ops user lacks name and email: Keycloak's profile check stops login, and Me requires them.
**Agreement (all seats):** shape and scope right; per-stack PORTAL_ORIGIN over five static origins; all four service clients now; one PR.
**Splits:**
- CORS deletion proof: Risk says cut (bearer-only, no credentials); Security wants a lookalike-origin assertion added. VALUE, small: keep both assertions, drop CORS from the deletion list.
- Fold the gateway test into the tools job (Pragmatist trim #2) vs a separate stack job. FACT (checked): the tools job runs on macos-latest, which has no Docker. A separate ubuntu job is needed.
- stack job permissions: Security says its own block; Risk says inherit. FACT: ci.yml sets top-level contents: read, so it inherits. No block.
- No SAFETY SPLIT: every never-exempt finding is adopted in this card.
**Slope:** flat. About +60 lines (tests and realm flags), every fact in one home.
**Plan amendments (adopted, ranked):**
1. Class 1:
   - Export the realm to the scratchpad only, never local/keycloak/.
   - Remove all KeyProvider components and user credentials; Keycloak generates keys on import. Keep UserProfileProvider.
   - test-realm fails on any secret, password, privateKey, certificate, secretData, credentialData, hashedSaltedValue or salt value that is not empty or ${…}, on any KeyProvider, and on long base64 runs.
   - Proved by planting a fake privateKey.
2. Class 2, token asserts:
   - jordan has no ops-admin; ops has no customer.
   - default-roles-demo-utility holds none of the four app roles.
   - Service tokens have no account-api aud and no user role.
   - A client-credentials token from keycloak:8080 has iss == compose's JWT_ISSUER_URI.
   - The lookalike origin http://localhost:5183.evil.test gets no ACAO.
3. Me contract: ops = Avery Patel, a.patel@example.com. Both users emailVerified, no required actions, non-temporary passwords. name, given_name and email asserted in the ACCESS token for both.
4. Realm flags:
   - displayName "Demo Utility Co.".
   - Registration, reset-password and remember-me off.
   - loginWithEmailAllowed false (class 4: a typed email never reaches Keycloak's failed-login WARN).
   - unmanagedAttributePolicy absent.
   - Implicit flow and token exchange off.
   - Service clients: no standard flow, no direct grants, no redirect URIs.
   - "/" as post-logout only.
   - SSO idle 2 h.
5. nginx: the 400 rule reads $request_uri; proxy_pass carries no URI part (raw URI to upstream); conf.d writable via the templates dir; PORTAL_ORIGIN built once (a YAML anchor).
6. test-realm and the stack job run compose with an explicit -p (upd-nis21-test), never bare. The CI job copies .env.example to .env. No set -x and no whole tokens in logs.
7. Names: client ids and <SVC>_CLIENT_SECRET keys get ONE home, architecture.md §5 (this card). Services restates them on NIS-15.
8. Step 7 drive proves: the login, the redirect back to /auth/callback, and a real token through the gateway with CORS, by curl. The Overview screen waits on /me (NIS-9's AC).
9. Text: §4, not ADR-006. Drop the forest-tool line. Correct the nginx log line.
10. Re-plan trigger: about 1,300 code lines, or not merged by Sun 12:00 ET.
**Seam notes to write:**
- NIS-16: filter default-roles-*, offline_access and uma_authorization out of Me.roles.
- NIS-15: client ids and secret keys from §5.
- NIS-26 and NIS-15: Azure token source (managed identity vs Key Vault-referenced secret) is open. If we do nothing, the services' token code works only against Keycloak on Monday.
- NIS-24: one PORTAL_ORIGIN cannot hold the tunnel origin; it adds a second variable.
**Dropped:** CORS deletion proof (no credentials, so it's ceremony). A separate permissions block for the stack job (it inherits contents: read).
**Mechanism:** "a realm or IdP export is scrubbed of keys and hashes before commit" belongs in card-review.md §1 flagged paths, with local/keycloak and local/nginx added. Proposed to John, not done here.
changed: plan grows by the ten amendments above; band stays L.
became: class-1 key and hash scrub, class-2 role and issuer asserts, class-4 email-login off, Me-complete ops user.
counsel paid: yes. The KeyProvider leak, ops profile dead end and missing ops-admin assert would each have cost a review round or worse.

2026-12-05 14:10 ET, Platform: build progress and one scope addition.
- Scope addition (Services' ask, from NIS-16's fail-fast startup): docker-compose.yml's mock-cis gets CIS_DB_URL, CIS_DB_USER=cis_svc, CIS_DB_PASSWORD (:-local-only-cis-db), SEED (:-true) and depends_on postgres healthy. About 10 lines in a file this card already edits. If left for later, the main stack's mock-cis stops starting once NIS-16 merges.
- Approach change: the realm is HAND-WRITTEN through a generator, not exported from a running Keycloak. No export ever exists, so no key or hash can reach the repo (counsel amendment 1 holds a fortiori). The static check still guards it.
- Green so far: tools/dev/test-gateway.sh (30 checks) and tools/dev/test-realm.sh (static 3, live 46; about 4 min with Keycloak start). test-ports.sh passes.
- Found while building:
  - Keycloak marks its login cookies Secure; Python's cookie jar drops them over http, so the test keeps its own per-host jar.
  - nginx quoted regexes eat a literal \\; the reject rule uses PCRE \x5c and \x3b.
  - Keycloak's jboss-logging still logs LOGIN_ERROR events with eventsEnabled=false. They hold the clientId and the error; the typed username appears only when a login uses it, and email login is off.
- Next: the CI stack job, architecture.md §5, guard proofs, the drive on the platform stack, the PR.

2026-12-05 14:51 ET, Platform: PR #14 open at 57447e4 (rebased on NIS-16's merge; .env.example and the journal resolved by keeping both sides). Reviewer round 1 spawned (reviewer type loaded). CI is running.
- Guard proofs: all realm and gateway guards were removed alone, their tests failed, and they were restored. Index: docs/evidence/NIS-21/guard-proofs/README.md. The explicit /internal/ block is redundant with the default 404: no failure on deletion, recorded.
- Drive: platform stack, real Chrome login as jordan, then the callback, a 204 preflight, and GET /api/me through the gateway to account-service (Spring 404; /me is NIS-9's). No PII or token in the gateway or Keycloak logs. docs/evidence/NIS-21/drive.md. The platform stack is stopped afterwards.
- Size: L, 477 code / 19 comment / 368 test (card-size before rebase).
- Promised: tell UI (NIS-9) and Services the PR number.

## Review dispositions — round 1 (origin/main...57447e4)
- F1 class-4 Keycloak log grep could never fail (pipefail + grep -q reads a match as 141): FIXED. The log is captured, then grepped. Proven with only eventsListeners reverted to [jboss-logging]: "FAIL Keycloak's log holds a sample email or name" (guard-proofs-round1.txt). 8aa6411.
- F2 lookalike redirect check passed on an accepted redirect (200, no Location): FIXED. It now requires 400. Proven with only redirectUris -> ["*"]: "FAIL a lookalike redirect URI is refused with 400 (status 200)". `${PORTAL_ORIGIN}*` was NOT a removal: Keycloak 26.8 still refused the lookalike host (recorded). 8aa6411.
- F3 "only mock-cis holds account.internal" reads the test's own dict: CARDED NIS-42 (a DEFER). Listed clients and users are already caught by per-principal checks.
- F4 test-realm compose() does not unset exported stack vars: CARDED NIS-42.
- F5 static scrub matches exact key names: CARDED NIS-42.
- F6 PORTAL_ORIGIN hard-coded in test-realm.sh: DROPPED. The reviewer's reason: rare, and it fails loudly.
- F7 fixed compose project: CARDED NIS-42.
- F8 bad_uri regex also scans the query string: GAP. If we do nothing: a future encoded query value (a free-text or %2F cursor) gets 400 at the gateway. Today's contract query params are only status (enum) and limit (int).
- F9 KB says 204 for a refused account_id change; it is 400: CARDED NIS-42.
- F10 the ui lane stack's VITE_OIDC_AUTHORITY points at a Keycloak the ui profile does not run: GAP. If we do nothing: UI's own stack cannot sign in; it uses MSW or the platform stack (UI told).
- F11 the PR said "live 46"; the suite runs 40: FIXED in the PR text (not code).
- CodeQL: open alerts on refs/pull/14/merge = [] (reviewer). CodeQL java and js checks green. nginx, the realm JSON and Python are not scanned.
- examined: the whole diff (origin/main...57447e4, 29 files, +1,534/-30). Read in full: the realm JSON, both nginx templates, compose (changed sections and postgres), .env.example, lane-stack.sh (env_file, compose, up), test-ports.sh, test-gateway.sh, test-realm.sh, test_realm.py, ci.yml, the guard-proof evidence and drive.md, and the architecture, KB and journal diffs. Context: account-api.openapi.yaml (paths, query params), mock-cis application.yml (audiences), portal vite.config.ts and main.tsx. Process: code-review.md, card-review.md, reviewer.md, the card. Commands: gh pr view 14, the three suites, docker compose config, lane-stack env ui (scratch state dir), the pipefail repro against upd-services-keycloak-1, the CodeQL alerts API, gh pr checks 14, the CI stack log, /code-review high 14, final git status and head check.

## Review dispositions — round 2 (57447e4..8aa6411)
- Round-1 F1 and F2 re-checked by the reviewer in a scratch clone with both guards removed: rc=1, both FAIL lines. Fixes hold.
- R2-F1 the redirect check proves the HOST is exact, not the path (`${PORTAL_ORIGIN}/*` would pass): CARDED NIS-42 (a DEFER). PKCE is required and proven, so a same-origin path wildcard is not a bypass today.
- R2-F2 the log check has no positive control (empty log output reads "ok"): CARDED NIS-42.
- code-review item 7, the pipefail race in tools/dev/mvn (is21), pre-existing: ROUTED Platform — NIS-42.
- code-review items 2-6 (any 400; head SIGPIPE in the FAIL branch; set -e on the capture; hard-coded lookalike host; sample identities echoed on failure): DROPPED. The reviewer's reasons: each fails closed or loudly, item 5 repeats round-1 F6, and the echoed data is seeded sample identities, not customer data.
- CodeQL: 0 open alerts on refs/pull/14/merge. java-kotlin and javascript-typescript analyses ran on the 8aa6411 merge.
- examined: the card (root copy), reviewer.md, code-review.md, card-review.md, nis-implement §3, the full diff 57447e4..8aa6411 (4 files, +26/-5), test-realm.sh in full, test_realm.py's changed region and its call/check/opener helpers, the guard-proof README and round1 file, ci.yml's stack job, the PR body. Commands: gh pr view 14, git diff/log on the range, both suites at 8aa6411, the guard-removal run in a scratch clone, gh pr checks 14, the stack-job log, the CodeQL alerts and analyses APIs, the merge-commit parents, /code-review high, final git status, HEAD and container checks.
Converged: no open FIX NOW. Checks green at 8aa6411 (CodeQL, analyze java and js, portal, services, stack, tools).

2026-12-05 15:19 ET, Platform: the merge at 8aa6411 was refused (conflicts): NIS-7 (#12) and handoff docs landed on main. Rebased: the only conflict was docs/journal.md (both sides added entries; kept both). The diff outside the journal is identical to the reviewed one except two index lines (bases moved); the journal additions are identical. New head 1954b1f, pushed with a lease on 8aa6411. Review round 3 (the rebase) spawned. It is the last round without John's word.

## Review dispositions — round 3 (8aa6411..1954b1f, the rebase)
- Clean. range-diff: commit 1 changed only in the journal context; commits 2 and 3 are identical. The PR patch (03771e6..1954b1f) is identical to round 2's except three index lines and the journal context. The journal keeps both entries.
- The /code-review high findings were all in NIS-7's merged files (payment-file.md, SampleFilesTest.java, prove-guards.sh), not this diff: ROUTED Data — sent to the Data holder (items 1-4 claim class-3 risks in the payment file contract; Data to reproduce).
- Tests at 1954b1f: test-gateway 30 ok, test-ports pass, test-realm 44 ok (log check ok). CI green (portal, services, stack, tools, analyze java and js). CodeQL: 0 open alerts on refs/pull/14/merge.
- examined: reviewer.md, code-review.md, card-review.md, the card; range-diff; old and new patches compared; the journal, architecture and KB as main and the PR change them; grep of compose, CI and tools for sample-files; the three suites; gh pr checks; the stack log; the CodeQL APIs; the merge parents; /code-review high; final status, HEAD and container check. Not re-run: guard proofs (code byte-identical to round 2).

## Closing note (PR #14, squash 9d5f366)
Shipped:
- The hand-written demo-utility realm: jordan (customer, account_id admin-only) and ops (Avery Patel, ops-admin); a public PKCE portal client; four confidential service clients scoped per architecture.md §5; secrets only as ${ENV} placeholders; email login, registration, reset and the event log listener off.
- The nginx gateway template: /api/ops/** to mock-cis, /api/** to account-service, /internal/** never routed, a raw-URI traversal 400, and CORS for the stack's PORTAL_ORIGIN only.
- compose: the PORTAL_ORIGIN anchor, JWT_* for every service, the realm placeholders, mock-cis's DB env.
- The VITE_OIDC_* keys in .env.example and lane-stack, the per-stack authority.
- test-gateway.sh (30), test-realm.sh (static 3, live 40, log 1), the CI stack job (not required), and architecture.md §5's local realm table.
AC #1 (the gateway test), #2 (real PKCE logins, decoded tokens) and #3 (compose up --wait imports the realm) are met. Every guard is proven by deletion except the explicit /internal block, which is redundant with the default 404 (recorded).
Size: planned L (301-1,000) -> actual 477 code / 19 comment / 370 test / prose and evidence not banded.
Review: 3 rounds. Round 1: 2 FIX NOW (two blind tests: the log grep and the redirect check), fixed and proven. Round 2: clean. Round 3: the rebase, clean. Deferrals on NIS-42 (test hardening); GAPs F8 (query string in bad_uri) and F10 (ui stack has no Keycloak). Checks green at 1954b1f; CodeQL 0 open.
<!-- SECTION:NOTES:END -->
