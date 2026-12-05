# Account Service

The customer API behind the portal (`contracts/account-api.openapi.yaml`, everything under `/api` except
`/api/ops/**`). NIS-15 serves the billing reads and the address check through the Mock CIS; NIS-14 adds service
requests, the outbox, the results consumer, the activity feed, `/me` and `/internal/**`.

## Rules it keeps

- **The account comes from the token only** (`web/CurrentAccount`, the one place): the claim named by
  `ACCOUNT_CLAIM`, which must look like an account id. The CIS trusts this service's token for every account, and
  APIM does no account scoping, so this class is the only guard between a customer and another account's data.
- `/api/**` needs audience `account-api`, role `customer` and an account claim; the decoder accepts this service's
  two audiences (`account-api`, `account-internal`), so a token for another service is 401 and a service token
  here is 403.
- CIS responses are passed through as JSON (their shapes are `$ref`s to the account-api schemas). The address
  check forwards the body as sent and relays the CIS's 200 or 422 (the CIS is the one home of the address rules),
  without the CIS's `instance` or headers.
- The CIS down, slow, broken or refusing our token → 503 problem with fixed text; the CIS not holding the token's
  account → 403. Logs carry a status number, a fixed reason or a class, never a body or an address.

## Environment

| Variable | Default | Notes |
|---|---|---|
| `ACCOUNT_DB_URL`, `ACCOUNT_DB_USER`, `ACCOUNT_DB_PASSWORD` | user `account_svc` | Flyway runs as the owning login, schema `account` |
| `JWT_ISSUER_URI`, `JWT_JWK_SET_URI`, `JWT_ROLE_CLAIM` | none (required) | service-security `ServiceJwt` |
| `USER_AUDIENCE`, `ACCOUNT_INTERNAL_AUDIENCE` | `account-api`, `account-internal` | |
| `ACCOUNT_CLAIM` | `account_id` | the token claim holding the account id |
| `CIS_BASE_URL`, `CIS_TOKEN_URI` | none (required) | every CIS caller uses these names (agreed with Platform and Data) |
| `CIS_CLIENT_ID`, `CIS_CLIENT_SECRET` | `account-service`, none | compose maps the secret from `ACCOUNT_SERVICE_CLIENT_SECRET` |
| `CIS_TOKEN_SCOPE` | blank | Entra needs `api://<app>/.default` (NIS-26) |
| `CIS_TIMEOUT` | `5s` | connect and read, for the CIS call and its token request |

## Tests

`tools/dev/mvn -B -pl account-service -am verify -f services/pom.xml`: the real service on a random port, a real
Postgres prepared as Azure (`test-support` `ServiceDatabase`), the production JWT decoder against `TestIdp`, and
WireMock in the CIS's place (every stub body checked against `cis-internal.openapi.yaml`).
