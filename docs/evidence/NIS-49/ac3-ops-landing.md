# NIS-49 AC #3: live ops landing check (2026-12-06 10:58 ET)

Avery (Keycloak user `ops`, realm role `ops-admin`) signs in through Keycloak against the real `/me` and lands on `/ops/payment-files`.

**Stack:** `tools/dev/lane-stack.sh up main` from the NIS-49 worktree at 2844aa8, on fresh volumes (John: "yes" to `down main --wipe`; the old volume predated the `account_svc` login). All twelve containers were healthy. The gateway's `/account-service/actuator/health` returned 200.

**Steps (debug Chrome, isolated context):**
1. Opened `http://localhost:5183/`, which went to `/sign-in`.
2. Clicked "Sign in with Keycloak", which went to the Keycloak login page (code flow with PKCE, `code_challenge_method=S256`).
3. Signed in as `ops` with the published local demo password from `.env.example`.
4. The callback redirected to `http://localhost:5183/ops/payment-files`: the Operations bar, the heading "Payment file runs", and the account initials AP.

**Which component answered:** the gateway access log shows `GET /api/me HTTP/1.1" 200`. nginx routes `/api/` (other than `/api/ops/`) to `account-service` (`local/nginx/templates/default.conf.template`), so the role came from the real account service, not a mock.

**Expected gap:** the payment runs panel shows "We couldn't load your payment file runs." The gateway log shows `GET /api/ops/payment-runs` 404 from `mock-cis`. Its ops read APIs are NIS-17 (Mock CIS ops endpoints, Services, In Progress). That is not this card's check, which is the landing.

**Evidence:** `ops-landing-keycloak.png` (app viewport only). No HAR, trace or devtools capture, as the AC asks.
