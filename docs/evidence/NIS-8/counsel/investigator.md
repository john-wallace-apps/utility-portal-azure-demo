# NIS-8 (portal shell) counsel: Investigator facts

Input: the NIS-8 plan at be19c75. Checked 2026-12-05 against `main` at 29e13ea, the board, the NIS-4
worktree (uncommitted yaml), and oidc-client-ts 3.5.0 (`npm pack`). The NIS-8 worktree is at 967ee0b.
Main is ahead of it by board files only (`git diff --stat 967ee0b main`: 4 card files).

## Claims

| # | Claim in the plan | Verdict | Evidence |
|---|---|---|---|
| 1 | John: "1. yes" to plan and build the non-API parts | CONFIRMED (as quoted on the card) | card text; NIS-8 `dependencies: NIS-2, NIS-4`. NIS-4 is In Progress (`backlog task NIS-4 --plain`) |
| 2 | "A user with both roles gets a link (D17 pending on NIS-4)" | STALE | NIS-4 notes, "UI restatement resolved" (05b3b80): "D17 `/me.roles` is normalised to values from `customer`, `ops-admin`. A user with both gets both, `["customer","ops-admin"]`." |
| 3 | Guard reads `/me.roles`. Keycloak uses `realm_access.roles`, Entra uses `roles` | CONFIRMED as NIS-4's decision. The IdP claim names are UNCHECKABLE here (no web access; Platform on NIS-21/26 can check) | NIS-4 worktree `contracts/account-api.openapi.yaml:52`: "normalised from the provider's claim (`realm_access.roles` or `roles`)". `local/keycloak/` is empty (no realm yet) |
| 4 | `/me` gives name, givenName, email, accountId (nullable), roles | CONFIRMED (draft yaml, not ratified) | yaml:66-76 has examples Jordan/0000-1234-56/[customer] and Avery/accountId null/[ops-admin]. `account-api.md` header still says "Status: DRAFT" |
| 5 | Seeded users jordan and ops | CONFIRMED (planned, not built) | NIS-21: "users `jordan` (customer, `account_id` claim 0000-1234-56) and `ops` (ops-admin), a public PKCE client". NIS-21 is in the Platform column and depends on NIS-4 |
| 6 | PKCE and sessionStorage are oidc-client-ts defaults; `response_type=code` | CONFIRMED (3.5.0, latest on npm) | d.ts:635 `disablePKCE` "(default: false)"; d.ts:1914 userStore "(default: window.sessionStorage…)"; esm `response_type = "code"`. The package is not yet in `apps/portal/package.json` |
| 7 | `automaticSilentRenew` | CONFIRMED: it is already the default (true). The plan sets no `silent_redirect_uri` | d.ts:1882-1883. Without a refresh token, renewal needs `silent_redirect_uri` (d.ts:1879) |
| 8 | Theme: primary #1565C0, Roboto | STALE in the repo; the design is UNCHECKABLE | `src/theme.ts` primary `#1f5f8b`, secondary `#f2a900`. No Roboto font in `index.html` or `src` (grep). The design artifact is private to John (handoff §1) |
| 9 | `VITE_API_BASE_URL` moves to config.json; `vite-env.d.ts` and `.env.example` lose the line | INCOMPLETE: there are three more holders | `tools/dev/test-ports.sh:15-17` reads `.env.example`'s `VITE_API_BASE_URL` and FAILS if it is not the main gateway. CI runs it (`ci.yml:76`). `tools/dev/lane-stack.sh:48` writes it per lane and `:56` unsets it. `vite.config.ts:11` has a comment naming it. All of `tools/` is Platform's (`lanes.md`) |
| 10 | "Static Web Apps (NIS-25/28) only writes the file" | UNCHECKABLE: no card holds this today | No card or doc mentions a portal `config.json` (`grep -rIn config.json`). NIS-28 deploys "the Static Web App" and does not mention runtime config. Handoff:75 asks for an SWA fallback to `index.html` (`staticwebapp.config.json`). Whether that fallback answers a missing `/config.json` with HTML is UNCHECKABLE here (Microsoft Learn, SWA configuration; Platform) |
| 11 | NIS-26 AC #3: configuration only between Keycloak and Entra | CONFIRMED | NIS-26 AC #3: "No code change between Keycloak and Entra, only configuration" |
| 12 | `.env.example` is Platform's file | CONFIRMED by implication | `lanes.md`: UI owns `apps/portal/`. `.env.example` is under no lane's paths, and `tools/` is Platform's. Edits to another lane's path need "a seam card or with that lane's agreement" |
| 13 | Ops routes `/ops/payment-files` and `/ops/work-queue`; the Dead-letter queue nav is a snackbar | Partly CONFIRMED | NIS-4 restatement: "DOWNLOAD, REPROCESS and the DEAD-LETTER QUEUE nav item are snackbars". The route paths are in no contract. NIS-12 AC #4 relies on "the shell's gating test" |
| 14 | Sign-in page built here (item 7) | CONFLICT with another holder | NIS-9's title is "Sign-in, Overview and Billing screens", and its description says "Build the Sign-in … screens from the design" |
| 15 | Flagged risk | CONFIRMED on the card. Not in the §1 table | `card-review.md` §1 flagged paths list "role checks … in every service", not portal routes. The card's description says "Risk flag: flagged" |
| 16 | Band L 301-1,000; re-plan at about 1,500 | CONFIRMED | `card-plan.md:75` band; `:78` "about 2x the band". 2 x 750 = 1,500 |
| 17 | Situational seat Compliance and security | CONFIRMED | `counsel.md:31` trigger "auth, roles, tokens" |
| 18 | Forest tool not ported | CONFIRMED | no `tools/forest/` |

## What the plan leaves out (facts)

- **Sources of "who may see ops":**
  - Server-side: every service validates roles (`architecture.md` §5), and APIM checks `ops-admin` by
    policy (NIS-4 counsel carry to NIS-27).
  - The portal guard is "presentation only" (NIS-4 restatement).
  - `architecture.md` §5 still says the account comes from "the token's subject". NIS-4 counsel says
    claim `account_id` and fixes this in NIS-4's PR, which is not merged.
- **A user with no account and no `ops-admin`, and a null-account user on customer routes:**
  - D2 (resolved): "The portal then never calls customer endpoints for a user whose `/me.accountId`
    is null". A customer endpoint returns 403 to such a token.
  - The plan guards only `/ops`. Its `/` redirect covers "account" or "ops-admin" and names no third
    case.
- **Redirect URIs per stack:**
  - `ports.sh:5` names "Keycloak redirect URIs (NIS-21)" as depending on the port map.
  - Each portal origin differs: `localhost:5183`, `ui.localhost:5184`, and so on (`ports.sh:34,40`).
  - Keycloak's issuer is `http://${STACK_HOST}:${KEYCLOAK_PORT}` (compose:105).
  - The `ui` lane stack runs no containers (`lane-stack.sh:41 has_containers`): there is no Keycloak
    or gateway of its own.
- **Files that several open cards touch.** NIS-4's uncommitted worktree edits:
  - `apps/portal/package.json`: adds the `gen:api`, `predev`, `prebuild`, `pretest` and `typecheck` scripts plus three devDependencies;
  - `package-lock.json`;
  - `.gitignore` (`apps/portal/src/api/generated/`);
  - new `apps/portal/scripts/`.

  NIS-8 also edits `package.json` and the lock file (oidc-client-ts), plus `src/test/server.ts`.
  `.env.example` and `tools/dev/*` are touched by NIS-8's plan and are Platform's.
- **Inherited rules and their reasons:**
  - class 2: no non-`ops-admin` on an ops screen;
  - class 4: no names or emails in logs;
  - "same image locally and in Azure" (CLAUDE.md, Configuration);
  - fake brand.

  The plan names all four.
