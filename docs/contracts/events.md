# Event contracts

**Status:** RATIFIED by NIS-5 (2026-12-05). The Data lane restated it on the card, the Senior Counsel
reviewed it, and John decided. **The source of truth is machine-readable:**

- `contracts/events/*.schema.json`: JSON Schema 2020-12 for the CloudEvents envelope and each event,
  with valid and invalid fixtures under `contracts/events/fixtures/`.
- `contracts/events/topics.json`: the six topics (names, keys, partitions, dead-letter rules).
- `services/contracts-java`: the records, topic and type constants, deterministic ids and guards every
  producer and consumer uses; its tests check it against the schemas, the fixtures, `topics.json` and
  the account API's enums.

A change is its own card. Additive changes (a new optional field) keep `v1`; removing, renaming or
changing the meaning of a field is a new type `...v2`, published alongside `v1` until every consumer
moves. This page explains; where it and the files differ, the files win.

## Envelope: CloudEvents 1.0, structured JSON

The Kafka record value is the whole CloudEvent; the record key is the account id.

| Attribute | Value |
|---|---|
| `specversion` | `"1.0"` |
| `id` | UUID, unique per event; **consumers de-duplicate on it**. Deterministic where a producer can republish (below). |
| `source` | `/account-service`, `/mock-cis` or `/payment-processor` |
| `type` | `com.demoutility.<name>.v1` |
| `subject` | the business key: the request id or the payment id |
| `time` | RFC 3339 UTC |
| `datacontenttype` | `"application/json"` |
| `traceparent` | W3C trace context. **This attribute is the tracing contract; Kafka headers are not.** |
| `accountid` | the account id; equals `data.accountId` (consumers check it with `EventGuards.requireAccountMatch`) |
| `data` | the payload |

## Events carry no customer details (ADR-008)

No event carries a customer's name, email, phone, address (or any part of one) or text a person typed.
`service-request.requested.v1` is **thin**: ids, type, dates and flags. The Mock CIS fetches the
details when it consumes the event, from the Account Service's
`GET /internal/service-requests/{requestId}` (`contracts/account-internal.openapi.yaml`, Mock CIS
only), checks the returned account id against the event's, and keeps them in its work item. Rejection
reasons are **canned text per reason code** (`contracts-java` `RejectReasonCode`), never clerk free
text. `PrivacyAllowlistTest` holds every permitted property on a checked-in allowlist.

## Topics (`topics.json`)

| Topic | Key | Events | Producer | Consumers |
|---|---|---|---|---|
| `service-requests` | account id | `service-request.requested.v1` | Account Service | Mock CIS |
| `service-request-results` | account id | `service-request.confirmed.v1`, `.rejected.v1` | Mock CIS | Account Service, Notification Worker |
| `payments` | account id | `payment.posted.v1` | Payment Processor | Account Service, Notification Worker |

Each has a dead-letter topic `<topic>.dlt`: **six topics in all**, 3 partitions each (a DLT has its
source's partition count), DLT retention 7 days. Nothing is auto-created: locally and in Azure the six
are created from `topics.json`. Consumer groups are named after the consuming service. Keying by
account id keeps every account's events in order (and so each request's).

## Payloads (see the schemas for every rule)

- **`service-request.requested.v1`**: `requestId`, `accountId`, `type` (START, STOP, MOVE),
  `submittedAt`, `notifyEmail`; `stop {serviceAddressId, date}`, `start {date}`,
  `finalBill {delivery}`, `finalReading` (REMOTE, ON_SITE), `hasMeterAccess`. START carries `start`;
  STOP carries `stop`, `finalBill`, `finalReading`; MOVE carries `stop` and `start`.
- **`service-request.confirmed.v1`**: `requestId`, `accountId`, `type`, `notifyEmail`, `confirmedAt`,
  `confirmedBy` (AUTO or CLERK, never a name), `cisOrderNumber`.
- **`service-request.rejected.v1`**: `requestId`, `accountId`, `type`, `notifyEmail`, `rejectedAt`,
  `reasonCode`, `reasonText` (the canned text for the code; shown on the Status timeline).
- **`payment.posted.v1`**: `paymentId`, `accountId`, `amount` (positive decimal string, never a float),
  `currency` USD, `paidOn`, `method`, `fileName`, `runId` (opaque), `postedAt`. One per POSTED row,
  including a lost-response resend counted as posted; never for a DUPLICATE or quarantined row.

`type` and `notifyEmail` ride on the results so the Notification Worker needs no lookup to decide
whether and what to send.

## Delivery rules

- **At-least-once.** Producers may publish twice; consumers are idempotent on `id` (a
  `processed_event` row per consumer, in the same transaction as the effect).
- **Deterministic ids** (`contracts-java` `EventIds`, UUID v5): `payment.posted` from type + paymentId;
  `confirmed` and `rejected` from type + requestId; `requested` uses its outbox row's id. On an
  existing outbox id, insert with `ON CONFLICT (id) DO NOTHING`; never mint a fresh id.
- **Outbox.** A producer writes the event in the same transaction as its state change; a relay
  publishes after commit, so a request row always exists before its event.
- **Poison messages:** after 3 failed attempts a consumer writes the record to `<topic>.dlt` and moves
  on; the ops console's dead-letter tile counts it. A failed **lookup** (5xx or timeout from the
  Account Service) is not a poison message: it is retried with backoff (1 s, 10 s, 60 s) outside the
  three attempts. A 404 or an account mismatch goes to the DLT.
- **Tolerant readers.** Consumers ignore unknown fields and do not validate schemas at runtime; the
  strict schemas are a producer-side test guard. An additive field therefore never dead-letters a
  deploy, whatever order the services roll out in.
- Ordering is guaranteed per key (account), not across accounts.
