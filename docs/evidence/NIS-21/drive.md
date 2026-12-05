# NIS-21 drive: the platform lane stack, 2026-12-05 14:49 ET

`tools/dev/lane-stack.sh up platform` from the NIS-21 worktree (commit on the branch): every container
healthy; portal http://platform.localhost:5187, gateway :17400, Keycloak :17401.

Debug Chrome, isolated context `platform`:
1. The portal's sign-in page → "Sign in with Keycloak" → Keycloak's page titled "Sign in to Demo Utility
   Co.", URL `…/realms/demo-utility/protocol/openid-connect/auth?client_id=portal&redirect_uri=
   http://platform.localhost:5187/auth/callback&…&code_challenge=…&code_challenge_method=S256`.
2. jordan / the .env password → redirected to `http://platform.localhost:5187/auth/callback?…&iss=
   http://platform.localhost:17401/realms/demo-utility&code=…`.
3. Network (fetch/xhr/preflight):
   - `GET …/.well-known/openid-configuration` 200; `POST …/token` 200 (code + verifier)
   - `OPTIONS http://platform.localhost:17400/api/me` **204**: ACAO `http://platform.localhost:5187`,
     methods `GET, POST, PUT, OPTIONS`, headers `Authorization, Content-Type, Idempotency-Key, traceparent`
   - `GET http://platform.localhost:17400/api/me` with `Authorization: Bearer …` → **404 from Spring**
     (`{"status":404,"error":"Not Found","path":"/api/me"}`): the gateway routed to account-service,
     which does not serve /me yet. ACAO echoed; `traceparent, Location` exposed.
4. The access token's claims (decoded; the token itself is not kept): iss
   `http://platform.localhost:17401/realms/demo-utility`, aud `["account-api","account"]`, azp `portal`,
   realm roles `default-roles-demo-utility, offline_access, uma_authorization, customer`,
   `account_id` `0000-1234-56`, name `Jordan Rivera`, given_name `Jordan`, email `j.rivera@example.com`.
5. The portal shows "We couldn't load your account" (it fails closed on /me): expected until the Account
   Service serves /me (NIS-9 carries the live sign-in to Overview).

Logs afterwards: the gateway's access log holds the request line, status, referer (the portal origin)
and user agent, with 0 lines matching `example.com|Rivera|eyJ` (no email, name or token); Keycloak's
log has 0 lines matching `example.com|Rivera`.
