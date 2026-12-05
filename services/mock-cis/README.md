# Mock CIS

The billing system-of-record stand-in (Demo Utility Co. sample data only). Contract:
`contracts/cis-internal.openapi.yaml` (internal, service clients only); schema `cis` (`docs/contracts/database.md`).

## Configuration (all from env; the same image locally and in Azure)

| Variable | Meaning |
|---|---|
| `CIS_DB_URL`, `CIS_DB_USER` (default `cis_svc`), `CIS_DB_PASSWORD` | the owning login; Flyway runs as it |
| `SEED` | `true` adds `db/seed` (sample data); never on in a real environment |
| `JWT_ISSUER_URI`, `JWT_JWK_SET_URI` | required; a blank value stops startup |
| `JWT_ROLE_CLAIM` | required; ONE claim path (`realm_access.roles` in Keycloak, `roles` in Entra) |
| `CIS_INTERNAL_AUDIENCE` (default `cis-internal`), `USER_AUDIENCE` (default `account-api`) | in Entra, the app ID URIs |

Who may call: `/internal/**` needs audience `cis-internal` AND role `cis.internal`; `/api/**` (the ops
endpoints, NIS-17) needs audience `account-api` AND role `ops-admin`; anything else is refused.

## Behaviour the contract leaves open

Summary (`GET /internal/accounts/{id}/summary`):
- `serviceAddress` is the lowest-id active address, else the lowest-id address.
- `service.status` is ACTIVE when the account is ACTIVE and that address is active.
- `amountDue` is all statements minus all posted payments (negative is a credit).
- `dueDate` is the newest statement's due date while something is owed, else null.
- `lastPayment` is the newest posting, else null.

Payments batch: the ledger's constraints decide each row. An existing `paymentId` is DUPLICATE even when
the account is unknown, because the key is checked before the foreign key (tested). Each row commits on
its own, so a 5xx is safe to resend unchanged.
