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
- `/api/me` needs audience `account-api` and role `customer` or `ops-admin` (no account: an ops clerk calls it).
  Its roles come from the ONE configured claim path (`JWT_ROLE_CLAIM`, read by service-security's
  `AudienceAndRole.roles`), because the portal shows the ops console from them.
- `/internal/**` (`account-internal.openapi.yaml`) needs audience `account-internal` and role `account.internal`
  (the Mock CIS alone). Its response holds addresses and a phone number and is never logged.
- **Service requests** (`requests/`): the body is checked (`NewRequestValidator`, fixed customer messages) and
  rebuilt in canonical form: only the contract's fields, defaults not applied. An `Idempotency-Key` is looked
  up for the token's account only; a retry is compared with the stored canonical body as a JSON tree, so key
  order and whitespace never 409, and any changed field does. A same-key replay returns the request as it is
  now. The stop address is resolved through `ServiceAddresses.owned` (unknown and another account's are one
  identical 422) and stored with the details; the start address is checked with the CIS (not serviceable is
  422, never a REJECTED request). "After today" is in `BusinessZone` (contracts-java), America/New_York.
- **Outbox**: the request, its SUBMITTED and CHECKED steps, its feed row and its thin
  `service-request.requested.v1` commit in one transaction. The relay (`services/messaging`) drains every
  `OUTBOX_POLL_MS` and, in the publish transaction, moves the request to SENT_TO_BILLING (only from CHECKED).
- **Consumers** (`messaging/EventConsumers`, group `account-service`): `service-request-results` and
  `payments`, each applied once (processed_event in the effect's transaction), tolerant of unknown fields. A
  decision applies only to an open request of the event's account, so a decided request stays decided. A
  mismatched account, an unknown request or an unreadable record goes to `<topic>.dlt` after 3 attempts.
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
| `KAFKA_BOOTSTRAP_SERVERS` | none (required) | Event Hubs' Kafka endpoint in Azure; its auth through `SPRING_KAFKA_PROPERTIES_*` |
| `SEED` | `false` | `true` adds `db/seed` (sample data: the Overview feed and SR-10311) |
| `OUTBOX_POLL_MS`, `OUTBOX_SEND_TIMEOUT` | `500`, `10s` | relay drain delay; broker ack wait per event |

Topics are not created by this service (compose creates none yet; Platform's). A consumer whose topic is
missing waits for it (`missing-topics-fatal: false`).

## Tests

`tools/dev/mvn -B -pl account-service -am verify -f services/pom.xml`: the real service on a random port, a real
Postgres prepared as Azure (`test-support` `ServiceDatabase`), the production JWT decoder against `TestIdp`, and
WireMock in the CIS's place (every stub body checked against `cis-internal.openapi.yaml`), and a real Kafka
(Testcontainers) with the six topics created from contracts-java's `Topics`. Always build with `-am`: the
worktrees share `~/.m2`, so an installed snapshot of a sibling module may be another branch's.
