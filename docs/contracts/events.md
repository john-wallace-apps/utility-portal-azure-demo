# Event contracts

**Status:** DRAFT. Ratified by NIS card "Event contracts" (Services lane holds it; Data lane and the
Notification Worker restate it). When ratified, the machine-readable schemas in
`contracts/events/*.schema.json` are the source of truth and this page explains them.

## Envelope: CloudEvents 1.0, structured JSON

Every event is a CloudEvents 1.0 JSON object in the Kafka record value.

| Attribute | Value |
|---|---|
| `specversion` | `"1.0"` |
| `id` | UUID v4, unique per event. **Consumers de-duplicate on it.** |
| `source` | `"/account-service"`, `"/mock-cis"` or `"/payment-processor"` |
| `type` | `com.demoutility.<name>.v1`, e.g. `com.demoutility.service-request.requested.v1` |
| `subject` | the business key: the request id or the payment id |
| `time` | RFC 3339 UTC |
| `datacontenttype` | `"application/json"` |
| `traceparent` | W3C trace context (CloudEvents distributed-tracing extension); the correlation id |
| `accountid` | extension attribute: the customer account id (also the partition key where noted) |
| `data` | the payload below |

Kafka record key: as listed per topic. Headers are not relied on.

**Versioning:** additive changes (a new optional field) keep `v1`. Removing or renaming a field, or
changing its meaning, is a new type `...v2`, published alongside `v1` until every consumer moves.

## Topics

| Topic | Key | Events | Producer | Consumers |
|---|---|---|---|---|
| `service-requests` | request id | `service-request.requested.v1` | Account Service | Mock CIS |
| `service-request-results` | request id | `service-request.confirmed.v1`, `service-request.rejected.v1` | Mock CIS | Account Service, Notification Worker |
| `payments` | account id | `payment.posted.v1` | Payment Processor | Account Service, Notification Worker |

3 partitions each (demo); design target 12. Consumer groups are named after the consuming service.

## Payloads

### `service-request.requested.v1`

```json
{
  "requestId": "SR-10482",
  "accountId": "0000-1234-56",
  "type": "MOVE",
  "stop":  { "serviceAddressId": "SA-0001", "date": "2026-12-19" },
  "start": { "address": { "line1": "118 Lakeview Drive", "city": "New Albany", "state": "OH", "postalCode": "43054" }, "date": "2026-12-19" },
  "finalBill": { "delivery": "MAIL", "address": { "...": "same shape as above" } },
  "finalReading": "REMOTE",
  "meterAccess": { "phone": "(614) 555-0142", "notes": "Meter is behind the side gate" },
  "notifyEmail": true,
  "submittedAt": "2026-12-04T14:14:05Z"
}
```

- `type`: `START` | `STOP` | `MOVE`.
- `START` carries `start` (+ `meterAccess`); `STOP` carries `stop`, `finalBill`, `finalReading`;
  `MOVE` carries `stop` and `start`.
- No customer name or email in the event: consumers that need contact details look them up by
  `accountId` (keeps customer data out of the stream and its logs).

### `service-request.confirmed.v1`

```json
{ "requestId": "SR-10482", "accountId": "0000-1234-56", "confirmedAt": "2026-12-04T14:16:40Z",
  "confirmedBy": "AUTO" , "cisOrderNumber": "CIS-778201" }
```

`confirmedBy`: `"AUTO"` or `"CLERK"` (never the clerk's name).

### `service-request.rejected.v1`

```json
{ "requestId": "SR-10482", "accountId": "0000-1234-56", "rejectedAt": "2026-12-04T14:16:40Z",
  "reasonCode": "ADDRESS_NOT_SERVICEABLE", "reasonText": "We don't provide gas service at that address." }
```

`reasonText` is customer-facing and shown on the Status timeline.

### `payment.posted.v1`

```json
{ "paymentId": "BANK-20261202-000117", "accountId": "0000-1234-56", "amount": "96.20",
  "currency": "USD", "paidOn": "2026-12-01", "method": "BANK_BILL_PAY",
  "fileName": "PAY-20261202.csv", "runId": "RUN-20261202-0206", "postedAt": "2026-12-02T07:06:41Z" }
```

`amount` is a decimal string, never a float. One event per posted row; none for duplicates or
quarantined rows.

## Delivery rules

- **At-least-once.** Producers may publish twice; consumers must be idempotent on `id` (a
  processed-events table per consumer, same transaction as the effect).
- **Account Service publishes through an outbox** (same transaction as the request row).
- **Poison messages:** after 3 failed attempts a consumer writes the record to `<topic>.dlt` and moves
  on; the ops console's dead-letter tile counts it.
- Ordering is guaranteed only per key.
