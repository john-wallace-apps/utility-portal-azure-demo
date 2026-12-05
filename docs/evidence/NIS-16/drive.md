## Drive 2026-12-05 14:04 EST — Mock CIS on host :17211, Services lane stack Postgres + Keycloak (throwaway realm drive-nis16)
caller token claims: {'iss': 'http://services.localhost:17201/realms/drive-nis16', 'aud': ['cis-internal', 'account'], 'azp': 'drive-cis-caller'} roles: ['cis.internal']
no-role token claims: {'iss': 'http://services.localhost:17201/realms/drive-nis16', 'aud': ['cis-internal', 'account'], 'azp': 'drive-no-role'} roles: []

### summary (demo account)
{"accountId":"0000-1234-56","serviceAddress":{"line1":"42 Elm Street","city":"Columbus","state":"OH","postalCode":"43215"},"service":{"status":"ACTIVE","commodity":"GAS"},"amountDue":"128.47","dueDate":"2026-12-18","lastPayment":{"amount":"96.20","postedOn":"2026-12-02","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv"}}

### payments
[{"id":"BANK-20261202-000117","postedOn":"2026-12-02","amount":"96.20","method":"BANK_BILL_PAY","fileName":"PAY-20261202.csv","status":"POSTED"},{"id":"BANK-20261103-000117","postedOn":"2026-11-03","amount":"64.85","method":"BANK_BILL_PAY","fileName":"PAY-20261103.csv","status":"POSTED"},{"id":"BANK-20261002-000117","postedOn":"2026-10-02","amount":"58.12","method":"BANK_BILL_PAY","fileName":"PAY-20261002.csv","status":"POSTED"}]

### address check 43215
{"serviceable":true,"services":["GAS"]}

### batch, first send
{"runId":"e3618ad8-dd7c-4a38-b741-26d4af60eba4","results":[{"paymentId":"DRIVE-20261205-000001","outcome":"POSTED","postedAt":"2026-12-05T19:05:03.464683Z","original":null},{"paymentId":"BANK-20261203-000877","outcome":"DUPLICATE","postedAt":null,"original":{"runId":"00000000-0000-4000-8000-000000001203","postedOn":"2026-12-03"}},{"paymentId":"DRIVE-20261205-000003","outcome":"ACCOUNT_NOT_FOUND","postedAt":null,"original":null}]}

### batch, same body resent
{"runId":"e3618ad8-dd7c-4a38-b741-26d4af60eba4","results":[{"paymentId":"DRIVE-20261205-000001","outcome":"DUPLICATE","postedAt":null,"original":{"runId":"e3618ad8-dd7c-4a38-b741-26d4af60eba4","postedOn":"2026-12-05"}},{"paymentId":"BANK-20261203-000877","outcome":"DUPLICATE","postedAt":null,"original":{"runId":"00000000-0000-4000-8000-000000001203","postedOn":"2026-12-03"}},{"paymentId":"DRIVE-20261205-000003","outcome":"ACCOUNT_NOT_FOUND","postedAt":null,"original":null}]}

### status codes
no token on summary: 401
token without cis.internal on summary: 403
cis-internal token on /api/ops/payment-runs: 403
unknown account summary: 404
batch with a 0.00 amount (whole batch refused): 422

Log lines naming the demo customer (name, email, street) after the drive: 0 (`grep -cE "rivera|Jordan|Elm Street"` on the service log).
Tokens were real Keycloak client-credentials tokens from a throwaway realm (`drive-nis16`, in the Services lane stack's local Keycloak only); only decoded iss/aud/azp/role are recorded here, never a token or a client secret. All data is the Demo Utility Co. sample seed.
Startup on the host took 208 s against the lane stack's Postgres (Flyway 55 s, first connection 17 s); in the Testcontainers suite it starts in about 14 s.

## Re-drive after review F1 (2026-12-05 14:23 EST, fix 92e6378)
### batch with an over-precision amount in row 2
{"type":"about:blank","title":"Unprocessable Entity","status":422,"detail":"The request is not valid.","instance":"/internal/payments:batch","errors":[{"pointer":"/payments/1/amount","message":"must be a decimal with two places and at most 10 digits before the point"}]}
HTTP 422
### same batch with the amount corrected (row 1 was not posted by the refused batch)
{"runId":"7c65fc24-72bd-49a9-969d-3a543ea0926f","results":[{"paymentId":"DRIVE-20261205-000101","outcome":"POSTED","postedAt":"2026-12-05T19:23:50.523813Z","original":null},{"paymentId":"DRIVE-20261205-000102","outcome":"POSTED","postedAt":"2026-12-05T19:23:52.501525Z","original":null}]}
HTTP 200
