# NIS-21 counsel: Investigator (2026-12-05)

Input: NIS-21's plan at 6e63a2e on main (origin/main has no newer commits; `git log 6e63a2e..origin/main` was empty). Read-only. Images inspected locally with `docker run --rm --entrypoint ...` (no stack started).

## Claims checked

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | Keycloak is 26.8 | CONFIRMED | compose `quay.io/keycloak/keycloak:26.8`; the image's jars are `keycloak-quarkus-server-26.8.2` |
| 2 | Realm imports from `local/keycloak` on `up` | CONFIRMED (wiring) | compose: `command: start-dev --import-realm`, volume `./local/keycloak:/opt/keycloak/data/import:ro`; directory is empty today |
| 3 | Import resolves `${ENV}` placeholders, incl. in client secrets and user passwords | UNCHECKABLE here | No live run, no web access. Implementer checks at build (plan's re-plan trigger) |
| 4 | Issuer the browser sees comes from KC_HOSTNAME; services fetch JWKS at `keycloak:8080` | CONFIRMED (config) / UNCHECKABLE (behaviour) | compose `KC_HOSTNAME: http://${STACK_HOST}:${KEYCLOAK_PORT}`. Whether client-credentials tokens fetched from inside the network carry the same `iss` was not run |
| 5 | JWT env names `JWT_ISSUER_URI`, `JWT_JWK_SET_URI` are NIS-16's | CONFIRMED | NIS-16 plan line 51. NIS-16 also names `JWT_ROLE_CLAIMS`, `CIS_INTERNAL_AUDIENCE`, `USER_AUDIENCE`, `CIS_DB_URL/USER/PASSWORD` and says compose env for mock-cis is Platform's (line 122) |
| 6 | Audiences/roles/holders per architecture.md §5 | CONFIRMED | §5 table: `account-api` (portal), `cis-internal`/`cis.internal` (Account Service, Notification Worker, Payment Processor), `account-internal`/`account.internal` (Mock CIS only); "secret from `.env` (never the realm export)" |
| 7 | Seed: jordan = Jordan Rivera, j.rivera@example.com, 0000-1234-56 | CONFIRMED | database.md:120, :148; mock-cis `R__seed.sql:20` (`given_name` 'Jordan') |
| 8 | Routing `/api/ops/**` to Mock CIS, rest to Account Service | CONFIRMED | account-api.openapi.yaml:14; servers `/api` |
| 9 | Methods GET, POST, PUT; headers Authorization, Content-Type, Idempotency-Key, traceparent | CONFIRMED | spec: 12 get, 4 post, 1 put, no patch/delete; request header param only `Idempotency-Key`; response header `traceparent` on 17 responses |
| 10 | "services serve /api/** themselves" | STALE (true by contract, no code) | No `@RequestMapping` in services on main. Account Service and Mock CIS are web+actuator skeletons with no DB dependency |
| 11 | Step 7: `/api/me` through the gateway "answers 502 until Account Service exists" | WRONG on main today | account-service skeleton (`spring-boot-starter-web`, actuator, no DB) starts; an unmapped path gets Spring's 404, not 502 |
| 12 | Ports: main Keycloak 17001, platform portal `platform.localhost:5187` | CONFIRMED | ports.sh `stack_env`: KEYCLOAK offset 1, portal 5183+N, platform N=4, `stack_host` → `platform.localhost` |
| 13 | Portal redirect URIs `<origin>/auth/callback`, `<origin>/`; four VITE_* keys | CONFIRMED | apps/portal/src/auth/oidcClient.ts:16-17 (origin = `window.location.origin`); config.ts:20-23; vite.config `envDir: '../..'` (repo-root .env, exported env wins) |
| 14 | Portal renews with refresh tokens, no silent-renew iframe | CONFIRMED | oidcClient.ts:8 |
| 15 | `:-local-only-…` default precedent (NIS-6) | CONFIRMED | compose postgres `ACCOUNT_DB_PASSWORD: ${ACCOUNT_DB_PASSWORD:-local-only-account-db}` |
| 16 | lane-stack `env_file` / `compose()` unset pattern; test-ports checks .env.example copy | CONFIRMED | lane-stack.sh:43-58 (writes and unsets `VITE_API_BASE_URL` today); test-ports.sh checks `VITE_API_BASE_URL` = main gateway |
| 17 | NIS-2 note (down refuses a non-Vite listener) already built | CONFIRMED | lane-stack.sh:133-144 |
| 18 | nginx templates dir does envsubst at start without touching nginx variables | CONFIRMED | image's `20-envsubst-on-templates.sh`: `envsubst "$defined_envs"`, only variables present in the container env; template dir `/etc/nginx/templates`, output `/etc/nginx/conf.d` (must be writable; today default.conf is bind-mounted `:ro` there); `default.conf.template` overwrites the image's stock `default.conf` |
| 19 | Health routes exist and stay; default location 404 | CONFIRMED | local/nginx/default.conf |
| 20 | "The default access log carries the request line only" | WRONG | nginx 1.29.8 image `log_format main`: `$remote_addr`, `$remote_user`, time, `"$request"`, status, bytes, `"$http_referer"`, `"$http_user_agent"`, `"$http_x_forwarded_for"` |
| 21 | Keycloak and nginx are "the local stand-ins ADR-006 names" | WRONG (location) | ADR-006 names neither (`grep -i keycloak\|nginx docs/adrs/*` empty); architecture.md §4 lines 89 and 91 name them |
| 22 | APIM does CORS and rate limits in Azure (NIS-27) | CONFIRMED | NIS-27 description: CORS for the SWA origin, `rate-limit-by-key`, no `/internal/**` route |
| 23 | New `stack` CI job not a required check; adding it to the ruleset is gated | CONFIRMED | ruleset.md: required = `services`, `portal`, `tools`, two `analyze`; CLAUDE.md gated steps. Only workflow *permissions* are a flagged path (card-review §1) |
| 24 | `.claude/CLAUDE.md`'s "never bare `docker compose` in a worktree" | Relevant to step 6 | .env.example comment: in a worktree a bare `docker compose` drives `upd-main`. `test-realm.sh` runs `docker compose up --wait keycloak` |
| 25 | Docker 8 GB, one full stack | CONFIRMED arithmetic | platform profile mem_limits total 3,840 MB (emulator excluded). 2026-12-05 is a Saturday |

## What the material leaves out (facts)

- **ops user's profile.** `Me` requires non-null `name`, `givenName`, `email` (spec:856) for every user, ops included. The spec's opsAdmin example is Avery Patel, a.patel@example.com, and the portal's test fixture (renderApp.tsx:23) matches it. The plan gives ops no name or email. Keycloak 24+ ships a default user profile with email, firstName and lastName required for users, and the VERIFY_PROFILE required action on. A user missing them is sent to an "update profile" form at login. That would also stop the curl PKCE login in test-realm.sh. (From Keycloak documentation as remembered; not run here.)
- **Portal sign-in depends on `/api/me`.** useSession.ts:11-12: a token alone never grants a screen, and a failed `/me` is an error page. Until Account Service serves `/me`, the step 7 drive shows the portal's error page after a good Keycloak login.
- **Refresh lifetime.** Keycloak's realm defaults (SSO Session Idle 30 min, Max 10 h) bound refresh tokens. The plan sets only the access-token lifespan. (Defaults from memory; UNCHECKABLE here.)
- **Keycloak's own logs.** The plan's class-4 note covers nginx only. Keycloak's default `jboss-logging` event listener writes login-error events with the username (and `loginWithEmailAllowed` lets that be an email). UNCHECKABLE here.
- **Who reads the facts this card creates:** portal config (UI: NIS-9's carried AC #1 live sign-in, NIS-38), NIS-16 (In Progress) and NIS-14/15/17/18/19 (client ids, `*_CLIENT_SECRET` names, issuer), NIS-23 (signs in as jordan in CI and needs `DEMO_USER_PASSWORD`; its card says nothing about how), NIS-24 (tunnel redirect URIs, which one `${PORTAL_ORIGIN}` per stack will not cover), NIS-26 (Entra mirror; ACCOUNT_CLAIM fallback).
- **Places that already hold or decide this:** architecture.md §5 (audiences; "secret never in the realm export"); account-api.openapi.yaml (routing line, `/me` claims, "service token 403 on every /api operation"); account-api.md:26 (`ACCOUNT_CLAIM`); database.md:148 (Keycloak users are NIS-21's); ports.sh header (names NIS-21 redirect URIs as a dependant); NIS-16 plan (env names, `realm_access.roles` default claim path).
- **Inherited rules:** never-exempt classes 1, 2, 4 (CLAUDE.md, card-review §1). card-review §1's flagged-path table does not list `local/keycloak` or `local/nginx`; the card flags itself. Same image locally and in Azure, config from env (CLAUDE.md). Ratified contract change is its own card. Ruleset changes are gated.
- **Forest tool:** not adopted in this project (no tool under `tools/`). The plan's "I'll run the forest tool at build" has nothing to run.
- **Shared files on several open cards** (grep of open cards' text): `.env.example` NIS-16 (In Progress), NIS-21, NIS-33; `docker-compose.yml` NIS-16, NIS-21; `architecture.md` NIS-21, NIS-25, NIS-26, NIS-27, NIS-32. No remote branches for NIS-16 or NIS-33 exist yet (`git branch -r` empty for them).
