# Database contract

**Status:** RATIFIED by NIS-6 (database schema), 2026-12-05. The Data lane holds it; the Services lane
restated it on the card and agreed the seam. The Flyway migrations are the source of truth and this
page explains them:

- `services/account-service/src/main/resources/db/migration/` holds schema `account`.
- `services/mock-cis/src/main/resources/db/migration/` holds schema `cis`.
- `services/payment-processor/src/main/resources/db/migration/` holds schema `payment_ops`.

Changing the schema after ratification takes a new `V<n>__` migration and a contract card (a gated
step).

There is one Postgres server, with one schema and one login per owning service (ADR-005).

| Schema | Owner (login) | Others' access |
|---|---|---|
| `account` | `account_svc` | none |
| `cis` | `cis_svc` | none (the Payment Processor posts through the CIS batch API) |
| `payment_ops` | `payment_svc` | `cis_svc` may SELECT `payment_run` and `quarantined_row`, for the ops payment-runs screen. Nothing else: not the outbox and not the Flyway history. |

## Bootstrap: logins, schemas, database access

- **`local/postgres/bootstrap.sql`** is the one copy for every environment. It is idempotent and
  needs a runner with CREATEROLE that owns the database (on Azure, the server admin, which is not a
  superuser). It does four things:
  - Grants the runner `SET` (never `INHERIT`) on each service role, so it can create their schemas
    without gaining their rights.
  - Creates the schemas, each owned by its login.
  - Sets each login's `search_path` to its own schema.
  - Revokes all database access from PUBLIC and grants `CONNECT` to the three logins only.
- **Logins:**
  - Locally, `local/postgres/initdb/01-roles.sh` creates them on an empty data volume. The passwords
    come from env (`ACCOUNT_DB_PASSWORD`, `CIS_DB_PASSWORD`, `PAYMENT_DB_PASSWORD`; local-only
    values), are passed to psql as variables and never echoed by the script. They still show in the
    container's process list and would appear in a DDL statement log, which is acceptable only for
    these published placeholders. The script then runs the bootstrap.
  - On Azure, NIS-34 (Azure Postgres roles) creates the roles, authenticated by managed identity or
    a Key Vault password, and runs the same bootstrap. **Services never connect as the admin.**
- Every login is NOSUPERUSER, NOCREATEDB, NOCREATEROLE and NOBYPASSRLS, and is a member of no role
  (no `SET ROLE` into another service).
- **Local stack:** the postgres image runs `initdb/` only when the data volume is empty. A volume
  created before NIS-6 lacks the logins; remove it once (`docker volume rm <project>_postgres-data`)
  and start the stack again.

## Migrations and seed

- **Flyway always runs as the owning login**, never as an admin. Each table is then owned by that
  login, and `payment_ops`' grant to `cis_svc` (made in its V1) applies.
- The service configures Flyway as follows:
  - `spring.flyway.schemas=<schema>` and `spring.flyway.create-schemas=false`.
  - `spring.flyway.locations=classpath:db/migration`, plus `classpath:db/seed` where sample data is
    wanted (local and the Azure demo). A switch in env turns the seed location on; it is never on in a
    real environment.
- The seed is one repeatable `R__seed.sql` per service. It is idempotent (`ON CONFLICT DO NOTHING`),
  so it never blocks a later `V2__`. One exception: a named demo row whose values a contract fix
  corrected uses `ON CONFLICT (<key>) DO UPDATE` of just those columns, so a database seeded earlier
  gets the fix when the seed re-runs (NIS-37: SR-10311's payload in `account` and `cis`, and its
  `correlation_id`). A `V2__` that adds a check the old seed broke repairs those rows itself first.
- Each runtime login owns its tables, so it can run DDL on its own schema (and only there). This is a
  known gap: a separate migration login per service would close it.

## `account` (Account Service)

| Table | Key columns | Notes |
|---|---|---|
| `service_request` | `id` (`SR-#####`, from sequence `service_request_number`, starting at 10482), `account_id`, `type` (`START`, `STOP`, `MOVE`), `status`, `payload` (jsonb), `correlation_id`, `idempotency_key`, `reject_reason_code`, `reject_reason_text`, `created_at`, `updated_at` | `status` is checked against the API enum `SUBMITTED`, `CHECKED`, `SENT_TO_BILLING`, `CONFIRMED`, `REJECTED`. `(account_id, idempotency_key)` is unique. The reject reason code and text are both set exactly when `status` is REJECTED (the API's `rejection`; its `at` is the REJECTED step's time), and the code is one of the API's `RejectReasonCode`. `correlation_id` is the API's `correlationId`, 32 lowercase hex (checked). |
| `service_request_step` | `request_id`, `step`, `at` | The timeline. `(request_id, step)` is unique. |
| `activity` | `id`, `account_id`, `kind` (`REQUEST`, `PAYMENT`, `BILL`), `request_id`, `request_type`, `request_status`, `payment_id`, `statement_id`, `amount`, `file_name`, `statement_month`, `occurred_at` | The Overview feed, stored **as data**: the portal owns every display string (NIS-4 D4). Which columns are set depends on `kind` (checked; a `PAYMENT` row needs `payment_id`, `amount` and `file_name`). There is one row per business object; the projection is updated in place. |
| `outbox` | `id` (the CloudEvents id), `topic`, `key`, `payload` (jsonb), `created_at`, `published_at` | The relay publishes rows where `published_at` is null (indexed). |
| `processed_event` | `consumer`, `event_id`, `processed_at` | De-duplication. PK (`consumer`, `event_id`). |

## `cis` (Mock CIS)

| Table | Key columns | Notes |
|---|---|---|
| `customer_account` | `id` (`0000-1234-56`), `name`, `given_name` (the contact API's `givenName`, stored and never derived), `email`, `status` | Seeded. The only place names and emails live. |
| `service_address` | `id` (`SA-0001`), `account_id` (FK), `line1`, `line2`, `city`, `state`, `postal_code`, `service` (`GAS`), `active` | |
| `serviceable_area` | `postal_code`, `services` (text[]) | Drives the address check. |
| `statement` | `id` (`ST-<account id>-<YYYY-MM>`), `account_id` (FK), `statement_month` (`2026-11`), `period_start`, `period_end`, `issued_on`, `amount`, `due_date` | Seeded. `(account_id, statement_month)` is unique. |
| `payment` | `payment_id` (the bank's id, **PK**), `account_id` (FK), `amount` numeric(12,2) > 0, `paid_on`, `method`, `file_name`, `run_id`, `posted_at` | **The PK on `payment_id` is the guard against double posting.** The API's `postedOn` is `(posted_at AT TIME ZONE 'America/New_York')::date`, the utility's business day of processing (not `paid_on`). `run_id` has no FK, because it points across schemas. |
| `work_item` | `request_id` (PK), `account_id`, `type`, `payload`, `submitted_at` (the customer's submit time, from the event), `status` (`PENDING`, `CONFIRMED`, `REJECTED`), `received_at`, `decided_at`, `decided_by` (`AUTO` or `CLERK`, the API enum; never a name or user id), `cis_order_number` (`CIS-778201`), `reason_code`, `reason_text` | The confirmation queue. `decided_at` and `decided_by` are set exactly when the item is not PENDING. `cis_order_number` is set exactly when CONFIRMED; `reason_code` (one of the API's `RejectReasonCode`) and `reason_text` are both set exactly when REJECTED (the API's `rejection`). |
| `ops_setting` | `key`, `value` | `auto_confirm`, `auto_confirm_delay_seconds` |
| `outbox`, `processed_event` | as in `account` | |

**Balance (amount due)** is the running ledger: the sum of the account's statement amounts minus the
sum of its posted payments (John, 2026-12-05). The seeded demo account comes to 347.64 − 219.17 =
**128.47**.

## `payment_ops` (Payment Processor)

| Table | Key columns | Notes |
|---|---|---|
| `payment_run` | `run_id` (uuid, opaque to the API), `file_name` (unique), `received_at`, `started_at` (NOT NULL: set when the run is created), `finished_at`, `status` (`RUNNING`, `POSTED`, `NEEDS_REVIEW`, `REJECTED`), `status_reason`, `rows_total`, `rows_posted` (NOT NULL, default 0), `rows_quarantined`, `amount_posted` (numeric(18,2), NOT NULL, default 0) | See the checks below. `rows_total` and `rows_quarantined` are null while RUNNING and on a REJECTED file. |
| `quarantined_row` | `run_id`, `row_number` (PK together), `raw` (the whole line), `account_id` and `amount_raw` (text, as written in the file), `reason_code` (one of payment-file.md's codes), `detail` | `detail` holds ops-only context, such as the date a duplicate was first posted. No reason text: the texts live in payment-file.md and the portal's display map, and the API serves `reasonCode` only (NIS-37 dropped the copy). |
| `outbox`, `processed_event` | as above | |

Checks on `payment_run` (never-exempt class 3: no row lost without an outcome):
- `finished_at` is null exactly when the status is `RUNNING`.
- A `POSTED` or `NEEDS_REVIEW` run has every count and `amount_posted`, and
  `rows_posted + rows_quarantined = rows_total`.
- `POSTED` has no quarantined rows; `NEEDS_REVIEW` has at least one.
- `status_reason` is set exactly when the status is `REJECTED`, and is one of the API's `statusReason` values (today only
  `BAD_HEADER`). A `REJECTED` run may leave `rows_total` and `rows_quarantined` null.
- `amount_posted` is numeric(18,2), so the total of any run the CIS can post fits (a row is up to numeric(12,2)); a
  narrower total could overflow after the rows had posted and leave the run `RUNNING` (NIS-37).

The CHECK copies of API enums (`RejectReasonCode` twice, `statusReason`) are tested against
`contracts/account-api.openapi.yaml`, their one home: a value the API adds without a migration fails db-schema-tests.

**Re-drops and crashes.** Since `file_name` is unique, a re-drop of a **finished** file is reported as
a duplicate run and never processed again. A run left `RUNNING` by a crash is **resumed under the same
`run_id`**: posting stays idempotent on `cis.payment`'s key, so every row still gets exactly one outcome
(NIS-19).

## Customer data

- Names and emails live only in `cis.customer_account`.
- Addresses and phone numbers also appear in `cis.service_address`, `account.service_request.payload`,
  `cis.work_item.payload` and the request event payloads. All of these are scoped by `account_id`.
- **No payload or `raw` column is ever logged.** Log ids, never names, addresses or emails.

## Seed data (sample only: fake names, `@example.com`)

The values below are pinned. Other cards read them: NIS-7's sample files and NIS-21's Keycloak user.
The header of `mock-cis`'s `R__seed.sql` lists them too. Change them only together.

- 50 accounts:
  - The demo customer `0000-1234-56`: Jordan Rivera, j.rivera@example.com, 42 Elm Street, Columbus OH
    43215 (`SA-0001`), gas, active.
  - `0000-4410-77` and `0000-2307-15`, which NIS-7's PAY-20261204 file uses.
  - 47 accounts named "Sample Customer NNN".
  - `0000-9981-02` is **absent on purpose** (NIS-7's "account not found" row).
- Four statements per account, Aug–Nov 2026. The demo account's are 58.12, 64.85, 96.20 and 128.47;
  November's runs Oct 29–Nov 26, was issued Nov 28 and is due Dec 18.
- Posted payments (all `BANK_BILL_PAY`):

  | payment_id | account | amount | paid_on | posted | file |
  |---|---|---|---|---|---|
  | `BANK-20261002-000117` | 0000-1234-56 | 58.12 | 2026-10-01 | 2026-10-02 | PAY-20261002.csv |
  | `BANK-20261103-000117` | 0000-1234-56 | 64.85 | 2026-11-02 | 2026-11-03 | PAY-20261103.csv |
  | `BANK-20261202-000117` | 0000-1234-56 | 96.20 | 2026-12-01 | 2026-12-02 | PAY-20261202.csv |
  | `BANK-20261203-000877` | 0000-4410-77 | 120.00 | 2026-12-02 | 2026-12-03 | PAY-20261203.csv (the payment PAY-20261204 duplicates) |

- Payment runs, from the ops screen in the design:
  - `PAY-20261201.csv`: REJECTED, BAD_HEADER.
  - `PAY-20261202.csv`: POSTED, 1,977 rows.
  - `PAY-20261203.csv`: POSTED, 1,611 rows.
  - Re-dropping one of these files is a duplicate run. The demo drops `PAY-20261204.csv` live.
- Serviceable postal codes: 43215, 43054, 43023.
- `auto_confirm=false` (the clerk confirms live in the demo), and `auto_confirm_delay_seconds=10`
  (ADR-007).
- `account`:
  - SR-10311 (start service, CONFIRMED Nov 15), with its steps and three feed items (that request, the
    November bill and the Dec 2 payment).
  - No open request: the demo creates SR-10482 live.
- Keycloak users are NIS-21's: `jordan` (customer, `account_id=0000-1234-56`) and `ops` (ops-admin).
