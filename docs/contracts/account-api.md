# HTTP API contracts

**Status:** DRAFT. Ratified by NIS card "Account API contract" (Services lane holds it; UI lane
restates it). When ratified, `contracts/account-api.openapi.yaml` (OpenAPI 3.1) is the source of
truth; the portal's types and MSW mocks are generated from it.

## Conventions

- Base path through the gateway: `/api`. JSON only. Dates `YYYY-MM-DD`; timestamps RFC 3339 UTC;
  money as decimal strings (`"128.47"`).
- **Auth:** `Authorization: Bearer <JWT>`. Customer endpoints take the account from the token
  (claim `account_id`), never from the path or body. Ops endpoints require role `ops-admin`.
- **Errors:** RFC 9457 problem details (`application/problem+json`) with `type`, `title`, `status`,
  `detail`, and `errors[]` for field validation.
- **Idempotency:** `POST /api/service-requests` requires an `Idempotency-Key` header (UUID). A repeat
  with the same key and body returns the original response; same key, different body is `409`.
- **Correlation:** responses carry `traceparent`; request resources carry `correlationId` (shown as the
  support reference).

## Customer endpoints (Account Service)

| Method and path | Purpose | Screen |
|---|---|---|
| `GET /api/me` | Name, email, account id, roles | App bar menu |
| `GET /api/account/summary` | Amount due, due date, last payment, service status, open request count | Overview cards |
| `GET /api/account/activity?limit=20` | Activity feed: requests and payments, newest first | Overview |
| `GET /api/account/statements` | Statement list (period, amount, due date) | Billing |
| `GET /api/account/payments` | Payment history (date, amount, method, file name, status) | Billing |
| `GET /api/account/service-addresses` | The account's service addresses (for Stop and Move) | Wizard |
| `POST /api/addresses/check` | Is this address serviceable? `{serviceable, services[]}` | Wizard |
| `POST /api/service-requests` | Create a START, STOP or MOVE request (body mirrors the event payload) | Review → submit |
| `GET /api/service-requests` | The account's requests | Overview |
| `GET /api/service-requests/{id}` | One request with its status timeline | Status |

The Account Service serves billing reads by calling the Mock CIS (`/internal/accounts/{id}/...`);
the portal never calls the CIS.

### `GET /api/service-requests/{id}` response (shape)

```json
{
  "id": "SR-10482", "type": "MOVE", "status": "SENT_TO_BILLING",
  "correlationId": "corr-7f3a9c21-0b6e",
  "submittedAt": "2026-12-04T14:14:05Z",
  "timeline": [
    { "step": "SUBMITTED",       "at": "2026-12-04T14:14:05Z" },
    { "step": "CHECKED",         "at": "2026-12-04T14:14:05Z" },
    { "step": "SENT_TO_BILLING", "at": "2026-12-04T14:15:02Z" },
    { "step": "CONFIRMED",       "at": null }
  ],
  "rejection": null,
  "details": { "...": "the submitted request body" }
}
```

`status`: `SUBMITTED` | `CHECKED` | `SENT_TO_BILLING` | `CONFIRMED` | `REJECTED`.

## Ops endpoints (Mock CIS, role `ops-admin`)

| Method and path | Purpose |
|---|---|
| `GET /api/ops/work-queue?status=PENDING` | Requests waiting on the billing system |
| `POST /api/ops/work-queue/{requestId}/confirm` | Confirm; publishes `service-request.confirmed.v1` |
| `POST /api/ops/work-queue/{requestId}/reject` | Body `{reasonCode, reasonText}`; publishes `...rejected.v1` |
| `GET /api/ops/settings` / `PUT /api/ops/settings` | `{autoConfirm: bool, autoConfirmDelaySeconds: int}` |
| `GET /api/ops/payment-runs?limit=10` | Recent runs with counts and status |
| `GET /api/ops/payment-runs/{runId}/quarantine` | Quarantined rows with reasons |
| `GET /api/ops/dead-letters/summary` | Counts of dead-lettered events and emails |

## Internal endpoints (not routed by the gateway)

| Method and path | Caller | Purpose |
|---|---|---|
| `GET /internal/accounts/{id}/summary`, `/statements`, `/payments`, `/service-addresses` | Account Service | Billing reads |
| `POST /internal/addresses/check` | Account Service | Serviceability |
| `POST /internal/payments:batch` | Payment Processor | Post up to 500 payments; per-row result `POSTED` or `DUPLICATE`; idempotent on `paymentId` |

Internal endpoints authenticate with a client-credentials token (Keycloak client locally, managed
identity in Azure) and are never exposed through the gateway.
