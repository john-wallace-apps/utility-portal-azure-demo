# Database contract

**Status:** DRAFT. Ratified by NIS card "Database schema" (Data lane holds it; Services lane
restates it). Flyway migrations under each owning service are the source of truth once landed.

One Postgres server; one schema and one login per owning service (ADR-005).

| Schema | Owner (login) | Others' access |
|---|---|---|
| `account` | `account_svc` | none |
| `cis` | `cis_svc` | none (the Payment Processor posts through the CIS batch API) |
| `payment_ops` | `payment_svc` | `cis_svc`: SELECT only (ops payment-runs screen) |

## `account` (Account Service)

| Table | Key columns | Notes |
|---|---|---|
| `service_request` | `id` (text, `SR-#####`), `account_id`, `type`, `status`, `payload` (jsonb), `correlation_id`, `idempotency_key` (unique per account), `created_at`, `updated_at` | `status` check constraint matches the API enum |
| `service_request_step` | `request_id`, `step`, `at` | the timeline; unique (`request_id`, `step`) |
| `activity` | `id`, `account_id`, `kind` (`REQUEST`, `PAYMENT`, `BILL`), `title`, `subtitle`, `chip`, `ref`, `occurred_at` | projection for the Overview feed |
| `outbox` | `id` (event id), `topic`, `key`, `payload` (jsonb), `created_at`, `published_at` | relay publishes where `published_at` is null |
| `processed_event` | `consumer`, `event_id`, `processed_at` | de-duplication; PK (`consumer`, `event_id`) |

## `cis` (Mock CIS)

| Table | Key columns | Notes |
|---|---|---|
| `customer_account` | `id` (`0000-1234-56`), `name`, `email`, `status` | seeded; the only place names and emails live |
| `service_address` | `id`, `account_id`, `line1`, `city`, `state`, `postal_code`, `service` (`GAS`), `active` | |
| `serviceable_area` | `postal_code`, `services` | drives the address check |
| `statement` | `id`, `account_id`, `period_start`, `period_end`, `amount`, `due_date` | seeded |
| `payment` | `payment_id` (bank's id, **PK**), `account_id`, `amount` numeric(12,2), `paid_on`, `method`, `file_name`, `run_id`, `posted_at` | **PK on `payment_id` is the guard against double posting** |
| `work_item` | `request_id` (PK), `account_id`, `type`, `payload`, `status` (`PENDING`, `CONFIRMED`, `REJECTED`), `received_at`, `decided_at`, `decided_by`, `reason_code`, `reason_text` | the confirmation queue |
| `ops_setting` | `key`, `value` | `auto_confirm`, `auto_confirm_delay_seconds` |
| `outbox`, `processed_event` | as in `account` | |

Balance (amount due) is derived: latest statement amount minus payments posted since it.

## `payment_ops` (Payment Processor)

| Table | Key columns | Notes |
|---|---|---|
| `payment_run` | `run_id`, `file_name` (unique), `received_at`, `finished_at`, `status` (`RUNNING`, `POSTED`, `NEEDS_REVIEW`, `REJECTED`), `rows_total`, `rows_posted`, `rows_quarantined`, `amount_posted` | check: `rows_posted + rows_quarantined = rows_total` when finished |
| `quarantined_row` | `run_id`, `row_number`, `raw` (text), `account_id`, `amount_raw`, `reason_code`, `reason_text` | |
| `outbox`, `processed_event` | as above | |

`file_name` unique: re-dropping the same file is reported as a duplicate run, not processed again.

## Seed data

- ~50 accounts, one of them the demo customer `0000-1234-56` (Jordan Rivera, 42 Elm Street).
- Four statements per account, three posted payments for the demo account (matching the design).
- Serviceable postal codes including 43054, 43023, 43215.
- Keycloak users: `jordan` (customer, `account_id=0000-1234-56`), `ops` (ops-admin).
