# NIS-21 counsel: Architect (2026-12-05)

Input: NIS-21 plan at 6e63a2e; repo at 1adb3dd (worktree); Investigator's report, whose corrections I take as fact.

## My read

The shape is right. nginx for routing and CORS and Keycloak for identity are architecture.md §4's local column, and APIM and Entra (NIS-27, NIS-26) are their Azure counterparts. Routing by prefix matches the ratified spec (`/api/ops/**` to Mock CIS). The plan takes issuer and JWKS from env under NIS-16's names. Choosing one `${PORTAL_ORIGIN}` per stack over five static lane origins is the tighter choice, and it adds no ports.sh copy. Three seam gaps remain:

1. **The ratified `Me` contract is not met for ops.** The spec says `GET /me` takes `name`, `given_name` and `email` from the token, and requires all three for every user. The plan gives ops no name or email. The spec example and the portal fixture (renderApp.tsx:23) both use Avery Patel, a.patel@example.com. Keycloak's default user profile would also send a user with no name or email to an update-profile form, which breaks the curl PKCE login (Investigator). Account Service reads the **access** token, so the claims must be in the access token, not only the ID token. Keycloak also adds `default-roles-demo-utility`, `offline_access` and `uma_authorization` to `realm_access.roles`, but `Me.roles` allows only `customer` and `ops-admin`. Services' normalisation has to filter those out. Put that as one line on NIS-16's card; don't hack the realm.
2. **Two owners for one name.** The plan writes `<SVC>_CLIENT_SECRET` into `.env.example` now. NOT DOING then says "Services names the keys when they first call another service". Whichever way that goes, the same name has two owners. Platform should name them now, in architecture.md §5 (add a client id and secret key to each row), and put a seam line on NIS-15 so Services restates the names (lanes.md: the other side restates). Services then adds only the compose wiring.
3. **Service-to-service tokens may not survive Azure (ADR-006, same image).** Locally the realm uses client credentials with a secret. architecture.md §5 and NIS-26 say Azure uses a managed identity with an app-role assignment. Acquiring a token from a managed identity is a different code path from Spring's client-credentials grant. This is not NIS-21's code, but this card's realm sets the frame. One of two options has to be chosen: a token source chosen by configuration, or Entra app registrations whose secrets come through Key Vault references (NIS-25 AC #2 allows that). **If we do nothing:** on Monday the services' token code works only against Keycloak. Put it on NIS-26 and NIS-15 as an open seam decision; it does not block this card.

## Challenge the frame (what I tried)

- **Is this a seam card in the wrong lane?** The identity contract is already ratified, spread across architecture.md §5 (audiences and holders), account-api.md (`ACCOUNT_CLAIM`, fail closed) and the spec's `/me` (claim names, role paths). The realm name, client ids and secret keys are additive names, not a change to a contract. No separate contract card is needed if §5 records them (gap 2).
- **Is the realm file the wrong home?** A kcadm init script would be a second holder of every client. Placeholders keep one file. The frame holds, and the plan's fallback (stop and re-plan) is right.
- **Second holders.** The issuer/authority string is built in compose (KC_HOSTNAME plus the realm, for JWT_ISSUER_URI and JWKS), in lane-stack `env_file`, in `.env.example`, and checked in test-ports. That is the copy-and-check pattern VITE_API_BASE_URL already uses, repeated a second time. **Grade: MINOR.** The concern has at least 3 holders, but the signal is judged by inspection only: the forest tool is not in this project (Investigator), so the plan's "I'll run the forest tool" has nothing to run and should be dropped. The fix belongs in this card: test-realm asserts that a client-credentials token's `iss` equals compose's rendered `JWT_ISSUER_URI` (`docker compose config`). That also settles the Investigator's unchecked claim 4, and it guards the issuer seam with NIS-16, which is in progress now. Re-architecting VITE_* generation is not this card's job. After trying all three, the frame holds.

## Smallest right version

The plan as written (L, about 650 lines), plus about 40 lines:
- ops gets the full profile (Avery Patel).
- test-realm asserts that both users' access tokens carry `name`, `given_name` and `email`, and that `iss` matches.
- architecture.md §5 gets the client id and secret key columns.

Text fixes, no new work:
- Cite architecture.md §4, not ADR-006, for nginx and Keycloak.
- Step 7 expects a 404 from Spring, not a 502, and after a good login the portal shows its error page because `/me` does not exist yet.
- Build PORTAL_ORIGIN once in compose (a YAML anchor), not separately for keycloak and the gateway.
- The CI `stack` job copies `.env.example` to `.env`, because compose uses `:?`.
- test-realm runs compose through lane-stack's wrapper or an explicit `-p`, never a bare `docker compose`, which in a worktree drives `upd-main`.
- NOT DOING names how NIS-24 adds its tunnel origin (a second placeholder), since one `${PORTAL_ORIGIN}` cannot hold two.

## Slope

Acceptable. The card adds one more env-copy instance, guarded by test-ports and the new `iss` assertion. Every new fact has one home, so nothing new is scattered.

## Recommendation (ranked)

1. Meet the `Me` contract: give ops a full profile, put the claims in the access token and assert them. Tell Services about the role filter.
2. Name the client ids and secret keys once, in architecture.md §5, and add a seam line on NIS-15. Assert `iss` across compose and the token.
3. Record the Azure token-acquisition decision on NIS-26 and NIS-15, with its "if we do nothing" line.

## What would change my mind

- If Services shows that Account Service reads name and email from the CIS rather than the token, gap 1 shrinks to the update-profile risk alone. The spec says the token, so I doubt it.
- If NIS-26 already chose Key Vault-referenced secrets for Entra, gap 3 closes.
