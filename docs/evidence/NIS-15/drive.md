# NIS-15 drive: the real chain (2026-12-05, Services lane stack)

What ran: the Services lane stack (`upd-services`: postgres, kafka, keycloak) plus `mock-cis` and `account-service`
built from this branch (`docker compose -p upd-services … up -d --build --no-deps mock-cis account-service`).
Keycloak in this stack predates NIS-21, so NIS-21's realm file (`local/keycloak/demo-utility-realm.json`) was
loaded through the admin API with the compose defaults' local-only values substituted (never committed), and
deleted afterwards. Users signed in through the portal client's real authorization-code + PKCE login
(`tools/dev/test_realm.py` `pkce_login`). The Account Service was called directly on :17210 (no gateway in
this stack). No token or secret is in this file (checked: no `eyJ`, no `local-only`).

Which component answered: the Account Service container (log line `Started AccountServiceApplication in 13.943
seconds`) calling the Mock CIS container over the compose network with a client-credentials token from Keycloak
(`CIS_TOKEN_URI=http://keycloak:8080/…`); the Mock CIS validated it (`aud cis-internal`, role `cis.internal`).

## First attempt: a finding in the drive setup, and one in the code

The first run answered 503 everywhere, logged as `CIS unavailable: org.springframework.security.oauth2.client.
ClientAuthorizationException`. Cause: this worktree's `.env` predates NIS-21's `ACCOUNT_SERVICE_CLIENT_SECRET`, so
the realm got an empty client secret (setup error, not code). But the log line gave the operator no clue why;
fixed: a failed token request now logs `token endpoint status 401` (a number, never the body), tested.

## Customer flow (jordan, account 0000-1234-56)

```
jordan token: iss http://services.localhost:17201/realms/demo-utility aud ['account-api', 'account'] account_id 0000-1234-56 roles ['customer', 'default-roles-demo-utility', 'offline_access', 'uma_authorization']
jordan GET /api/account/summary: 200 application/json
    {"accountId":"0000-1234-56","serviceAddress":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},"service":{"status":"ACTIVE","commodity":"GAS"},"amountDue":"128.47","dueDate":"2026-12-18","lastPayment":{"amount":"96.20","postedOn":"2026-12-02","method":"BANK_BILL_PAY","fil
jordan GET /api/account/statements: 200 application/json
    [{"id":"ST-0000-1234-56-2026-11","statementMonth":"2026-11","periodStart":"2026-10-29","periodEnd":"2026-11-26","amount":"128.47","dueDate":"2026-12-18"},{"id":"ST-0000-1234-56-2026-10","statementMonth":"2026-10","periodStart":"2026-09-29","periodEnd":"2026-10-28","amount":"96.20","dueDate":"2026-11
jordan GET /api/account/payments: 200 application/json
    [{"id":"BANK-20261202-000117","postedOn":"2026-12-02","amount":"96.20","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv","status":"POSTED"},{"id":"BANK-20261103-000117","postedOn":"2026-11-03","amount":"64.85","method":"BANK_BILL_PAY","fileName":"PAY-20261103.csv","status":"POSTED"},{"id":"BANK
jordan GET /api/account/service-addresses: 200 application/json
    [{"id":"SA-0001","address":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},"commodity":"GAS","status":"ACTIVE"}]
jordan POST check 43215 (seeded area?): 200 application/json
    {"serviceable":true,"services":["GAS"]}
jordan POST check 99999: 200 application/json
    {"serviceable":false,"services":[]}
jordan POST check invalid zip: 422 application/problem+json
    {"type":"about:blank","title":"Unprocessable Entity","status":422,"detail":"The request is not valid.","errors":[{"pointer":"/address/postalCode","message":"must be a ZIP or ZIP+4"}]}
ops GET summary: 403 application/problem+json;charset=UTF-8
    {"type":"about:blank","title":"Forbidden","status":403,"detail":"This token may not call this endpoint."}
no token GET summary: 401 application/problem+json;charset=UTF-8
    {"type":"about:blank","title":"Unauthorized","status":401,"detail":"A valid bearer token is required."}
account-service client token GET summary: 401 application/problem+json;charset=UTF-8
    {"type":"about:blank","title":"Unauthorized","status":401,"detail":"A valid bearer token is required."}

full summary (request half at the end):
    {"accountId":"0000-1234-56","serviceAddress":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},"service":{"status":"ACTIVE","commodity":"GAS"},"amountDue":"128.47","dueDate":"2026-12-18","lastPayment":{"amount":"96.20","postedOn":"2026-12-02","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv"},"openRequestCount":0,"newestOpenRequest":null}
```

The first run's 422 also carried the CIS's `"instance":"/internal/addresses/check"`, an internal route shown to a
customer. Fixed (the relayed problem drops `instance`), proven by deletion; the output above is after the fix.

## The way out: CIS down, then back (no Account Service restart)

```
--- mock-cis stopped
jordan GET summary: 503 application/problem+json
    {"type":"about:blank","title":"Service Unavailable","status":503,"detail":"Account information is unavailable right now. Try again shortly.","instance":"/api/account/summary"}
--- mock-cis started again (no account-service restart)
jordan GET summary: 200 application/json
    {"accountId":"0000-1234-56","serviceAddress":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},"service":{"status":"ACTIVE","com
```
Account Service log for the outage: `CIS unavailable: org.springframework.web.client.ResourceAccessException`
(the class only).

Customer data in the Account Service's log after the whole drive: `docker logs upd-services-account-service-1 |
grep -c -i -E "elm street|jordan|rivera|columbus"` → 0.
