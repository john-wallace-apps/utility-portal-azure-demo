---
id: NIS-6
title: 'Database schema: Flyway V1 per service, logins and grants, seed data'
status: Done
assignee:
  - data
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 18:28'
labels:
  - sat
  - contract
  - seam
dependencies:
  - NIS-1
  - NIS-2
priority: medium
ordinal: 1000
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-14, NIS-15, NIS-16, NIS-17, NIS-19.
Lane: Data. Risk flag: flagged. Counsel: yes. Plan on this card before code.

Seam Data ↔ Services. This card holds the contract; the Services lane restates it here.

From `docs/contracts/database.md` (DRAFT): Flyway `V1__*.sql` under each owning service (`account`, `cis`, `payment_ops`), a Postgres init script creating the three logins with rights on their own schema only (and `cis_svc` SELECT on `payment_ops`), and seed migrations (`R__seed*.sql` or a seed profile) for ~50 accounts, the demo customer and the design's sample statements and payments.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [x] #1 Each service's Flyway migrations apply cleanly against Postgres 16 in a Testcontainers test
- [x] #2 A test proves account_svc cannot write cis or payment_ops, and cis_svc can only read payment_ops (guards proven by deletion)
- [x] #3 cis.payment has its primary key on payment_id; payment_run has the count check constraint
- [x] #4 Seed data matches the design (demo account 0000-1234-56, its statements and three payments)
- [x] #5 The Services lane has restated the schema on this card; counsel convened
- [x] #6 docs/contracts/database.md marked RATIFIED
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v2 (2026-12-05, Data: nisource-interview-d4). Folds in the counsel synthesis and John's three answers. v1 is in git history (9c4820d).

**Still wanted?** Yes. If we do nothing, NIS-14, 15, 16, 17 and 19 have no tables and the database seam stays unratified.

**Scope.** The smallest version that ratifies the seam and survives Azure:
1. A shared, idempotent bootstrap SQL file (schemas, ownership, CONNECT, revokes) that runs unchanged on local and Azure, plus a thin local initdb wrapper that creates the three logins.
2. One Flyway `V1__` per owning service, matching the contract and NIS-4's fields, with the constraints that guard money and de-duplication.
3. An idempotent `R__seed.sql` per service in a separate seed location, matching the design.
4. One Testcontainers module that proves all of it, the bootstrap run as a non-superuser as on Azure.
5. `database.md` rewritten to what landed, RATIFIED after the Services lane restates it.
Done = AC #1–#6.

**Goal served.** Milestone 1 (Saturday): contracts first. This is the seam that unblocks the most cards.

**Approach.**
- **Bootstrap** in `local/postgres/` (Platform path, touched through this seam card; Platform told):
  - `bootstrap.sql`: idempotent. Grants its runner membership of each service role (needed on Azure, where the admin is not a superuser; checked by test), then `CREATE SCHEMA IF NOT EXISTS account|cis|payment_ops AUTHORIZATION <login>`, then revokes `CONNECT`/`TEMP` on the database from PUBLIC and grants `CONNECT` to the three logins.
  - `initdb/01-roles.sh`: local only. Creates the three LOGIN roles with passwords passed as psql variables (`-v pw=…`, `PASSWORD :'pw'`), never echoed, no `set -x`, and fails on an empty password. Then it runs `bootstrap.sql`.
  - `docker-compose.yml` mounts `initdb/` and `bootstrap.sql` on postgres and passes `${ACCOUNT_DB_PASSWORD:-local-only-account}` and so on. These are `:-` defaults, not `:?`, so existing checkouts whose `.env` predates the keys keep working (Platform, 2026-12-05). The values are obviously fake and local-only; the script still refuses an empty one.
  - `.env.example` gets three local-only placeholders.
  - On Azure, NIS-34 (Azure Postgres roles, at high, created on John's word) creates the roles and runs the same `bootstrap.sql`.
- **Migrations** go under each owning service at `src/main/resources/db/migration/` (the Spring default, as architecture.md says; each jar ships only its own). `account-service` holds `V1__account_schema.sql`, `mock-cis` holds `V1__cis_schema.sql` and `payment-processor` holds `V1__payment_ops_schema.sql`. Contract rule: Flyway always runs as the owning login, never an admin.
  - `account`:
    - `service_request`: id text `SR-#####` from a sequence starting at 10482; status check = the API enum `SUBMITTED|CHECKED|SENT_TO_BILLING|CONFIRMED|REJECTED`; type check `START|STOP|MOVE`; `UNIQUE (account_id, idempotency_key)`.
    - `service_request_step`: `UNIQUE (request_id, step)`.
    - `activity` as data (NIS-4 D4): `kind` (REQUEST|PAYMENT|BILL), `request_id`, `request_type`, `request_status`, `payment_id`, `statement_id`, `amount`, `file_name`, `statement_month`, `occurred_at`. No title, subtitle or chip: the copy stays in the portal.
    - `outbox` with an index on unpublished rows.
    - `processed_event`: PK `(consumer, event_id)`.
  - `cis`:
    - `customer_account`.
    - `service_address`: FK to the account.
    - `serviceable_area`.
    - `statement`: adds `statement_month` char(7) and `issued_on`.
    - `payment`: PK `payment_id`, FK to the account, `amount numeric(12,2) CHECK (> 0)`, `paid_on`, `posted_at`, `method` check, `file_name`, `run_id` nullable.
    - `work_item`: status check.
    - `ops_setting`.
    - `outbox` and `processed_event`.
  - `payment_ops`:
    - `payment_run`:
      - `run_id` uuid, `file_name UNIQUE`, `received_at`, `started_at`, `finished_at`, `status`, `status_reason`, counts and `amount_posted`.
      - Checks (Risk #3): `(status = 'RUNNING') = (finished_at IS NULL)`. When status is POSTED or NEEDS_REVIEW, the counts are NOT NULL and `rows_posted + rows_quarantined = rows_total`. REJECTED may have null counts. NEEDS_REVIEW has quarantined > 0, POSTED has 0.
    - `quarantined_row`: `UNIQUE (run_id, row_number)`, plus `detail`.
    - `outbox` and `processed_event`.
    - The cross grant names its tables: `GRANT USAGE ON SCHEMA payment_ops TO cis_svc` and `GRANT SELECT ON payment_run, quarantined_row TO cis_svc`. No ALL TABLES and no default privileges, so cis_svc cannot read the outbox or the Flyway history.
- **Seed** goes in `src/main/resources/db/seed/R__seed.sql` per service. It is idempotent (`ON CONFLICT DO NOTHING`) and applied only when the location is configured (a SEED switch in env, the Services wiring). Each file states its pinned values at the top.
  - `cis` has 50 accounts:
    - Demo `0000-1234-56`: Jordan Rivera, j.rivera@example.com, 42 Elm Street, Columbus OH 43215, GAS, active.
    - `0000-4410-77` and `0000-2307-15` (rows in NIS-7's files).
    - 47 visibly synthetic accounts ("Sample Customer 004", `customer004@example.com`).
    - `0000-9981-02` is absent.
  - Four statements per account (Aug–Nov 2026). The demo's are $58.12, $64.85, $96.20 and $128.47, with the design's periods. issued_on = period end + 2 (November: Nov 28), due the 18th of the next month.
  - Pinned payments:
    - `BANK-20261002-000117` (demo, $58.12, paid Oct 1, posted Oct 2, PAY-20261002.csv, no run row);
    - `BANK-20261103-000117` (demo, $64.85, Nov 3, PAY-20261103.csv, no run row);
    - `BANK-20261202-000117` (demo, $96.20, paid Dec 1, posted Dec 2, PAY-20261202.csv, its run);
    - `BANK-20261203-000877` (`0000-4410-77`, $120.00, paid Dec 2, posted Dec 3, PAY-20261203.csv, its run): the payment NIS-7's PAY-20261204 duplicates.
  - Demo balance by the ledger rule (John: "yes") = 347.64 − 219.17 = **128.47**.
  - Serviceable areas: 43215, 43054, 43023.
  - `ops_setting`: `auto_confirm=false` (the clerk confirms live in the demo), `auto_confirm_delay_seconds=10` (ADR-007).
  - `work_item` for SR-10311 is CONFIRMED.
  - `payment_ops` (John: "yes"): runs from the Admin design.
    - PAY-20261201.csv: REJECTED, status_reason BAD_HEADER, null counts, Dec 1 2:09 AM.
    - PAY-20261202.csv: POSTED, 1,977/1,977/0, Dec 2 2:06 AM.
    - PAY-20261203.csv: POSTED, 1,611/1,611/0, Dec 3 2:05 AM.
    - Fixed run uuids, which the cis payments reference.
    - Re-dropping a seeded file is reported as a duplicate run, never re-posted.
  - `account`: SR-10311 (START, CONFIRMED Nov 15) with its four steps, and activity rows for SR-10311, the Dec 2 payment and the November bill. No SR-10482: the demo creates it live, and the sequence starts there so it gets the design's id.
- **Tests:** `services/db-schema-tests/` is a test-only module in the reactor. `services/Dockerfile` gets its pom COPY line, or every image build breaks. JUnit 5 + Testcontainers `postgres:16-alpine`.
  - As the superuser, create an Azure-like admin (`LOGIN CREATEROLE CREATEDB`, not superuser) and a database it owns.
  - As that admin, create the three roles and run the real `bootstrap.sql`.
  - Run Flyway three times via its Java API, each as its login, over `filesystem:` locations of the real migration and seed folders.
- **Contract doc:** rewrite `database.md` to what landed. That covers:
  - the folders and seed switch;
  - the bootstrap and the owner-only Flyway rule;
  - the ledger balance rule;
  - the NIS-4 columns, with postedOn = `posted_at::date`;
  - the resume rule: a run with `finished_at IS NULL` is resumed under its run_id, and only a finished run makes a re-drop a duplicate (NIS-19);
  - pinned seed ids;
  - addresses and phone numbers also live in `service_request.payload`, `work_item.payload` and outbox payloads, scoped by account_id, and no payload or raw column is ever logged;
  - each runtime login owns its tables (a DDL-capable login, a known gap).

  It is marked RATIFIED after the Services lane restates it.

**Options considered.**
1. Shared bootstrap SQL plus per-env role step, with Flyway as each login (chosen): one copy of schemas and grants for every environment.
2. Schemas created by Flyway: needs CREATE on the database for every login, wider than ADR-005 (Architect probe). Rejected.
3. One superuser migration run: tables owned by the admin, which breaks "each service runs its own migrations". Rejected.
Seed: `R__` idempotent in a separate location (chosen) over `V1000__`, which blocks every later V2 (Investigator probe).

**Reversibility.** The schema is a persisted, cross-lane contract. Nothing holds real data, but after merge any change is a V2 and a contract card (gated). That is why the NIS-4 columns and class-3 checks go in now.

**What already knows this.**
- Sources: `database.md`, `account-api.md` plus NIS-4's plan (D3, D4, D5, D13), `payment-file.md`, `events.md`, ADR-005, ADR-007, the design canvas (Billing, Overview, Admin, Status).
- Holders after this card: the migrations (source of truth) and `database.md` (summary, pointing at them).
- Readers that must agree:
  - NIS-16 AC #4 (balance rule): Services is changing it.
  - NIS-7's sample files (the pinned ids): a note goes on NIS-7.
  - NIS-21's Keycloak `account_id` (the demo id).
- Inherited rules: ADR-005 least privilege; PK on `payment_id` (class 3); names and emails only in `customer_account` (class 4).

**Forest signals and grade.** The forest tool is not adopted (no history). Architect's grade: MINOR (several holders per concern, the measured half unavailable). It is answered in this card: the readers are told, and the contract names the one source.

**Debt.** Seed values are read by NIS-7's generator and NIS-21's realm. The seed file's header is the one place they come from, so no second definition. Removes v1's per-schema folders and the broad grant.

**NOT DOING.**
- Service wiring (JDBC, Flyway config). *If we do nothing:* no service migrates at boot until the Services lane's first card for it, which has the properties in the seam note.
- Azure roles: NIS-34 (Azure Postgres roles). *If we do nothing:* no Azure service can connect as its own role; NIS-34 at high priority owns it.
- The main stack's existing volume. *If we do nothing:* `upd-main` keeps a database without the logins until its postgres volume is removed once; the step goes in the PR notes. Lane stacks start fresh.

**The way out.** None: it refuses no user anything.

**Other handlers on the same event.** None: no input handling.

**Conflicts with the project's principles.** The balance rule conflicted with the design. Resolved by John ("yes": the ledger).

**For the implementer.**
- Class 1: passwords only from env, as psql variables, never echoed. Tests use random passwords.
- Class 3: the payment PK, the run status/count checks, `file_name` unique, pinned seed ids. Each guard proven by deletion.
- Class 4: names and emails only in `customer_account`. The other logins cannot read `cis` (tested). Fake data only, `@example.com`.
- Stay in lane: `local/postgres/`, `docker-compose.yml`, `.env.example` and `services/Dockerfile` are Platform paths (told, through the seam). `services/pom.xml` adds one module line.

**Tests (flagged).**
1. All three schemas' migrations and seeds apply as their own logins.
2. The bootstrap runs twice without error (idempotent), as the non-superuser admin.
3. Grant matrix: 3 logins × 3 schemas × {SELECT, INSERT, CREATE} each allowed only where intended. cis_svc may SELECT `payment_run` and `quarantined_row`, but not `payment_ops.outbox`, and may not write them.
4. Each login is NOSUPERUSER, NOCREATEDB, NOCREATEROLE and NOBYPASSRLS. A fourth role cannot CONNECT.
5. A duplicate `payment_id` is refused. A payment for an unknown account is refused.
6. Run checks: POSTED with null counts, counts that don't add up, RUNNING with `finished_at` set, and POSTED with quarantined > 0 are each refused. A valid RUNNING run and a REJECTED run with null counts are accepted.
7. A duplicate `file_name` is refused. A duplicate `(account_id, idempotency_key)` is refused. A bad request status is refused.
8. Seed: the demo's statements and payments equal the design and the pinned ids; the ledger balance = 128.47; `0000-9981-02` is absent; every account id in the account seed exists in cis; the seed re-applied changes nothing.

Guards 3–7 are proven by deletion (or by adding the forbidden grant), with the commands on the card.

**Drive it.** `tools/dev/lane-stack.sh up data` (a fresh volume; the real initdb wrapper). Then the `flyway/flyway` container runs each folder as its login against it, and `psql` as each login shows the denials and `128.47`. Output on the card.

**Size band.** L. Estimate about 500 code lines (SQL, shell, pom); tests 400–450, reported beside the band.

**Re-plan trigger.** 1,000 code lines (about 2x the estimate, the project gate), or review round 3 not converging.

**Counsel.** Done (synthesis above). John's answers recorded.

**Seam: Services owes.** A restatement of this schema on this card (AC #5); NIS-16 AC #4 changed to the ledger rule; wiring per the seam note (sent 2026-12-05).
<!-- SECTION:PLAN:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 03:40 (Data, nisource-interview-d4): plan v1 on the card (9c4820d). Counsel convened: Investigator running, then the core four + Security + Operator. Next: synthesis, then John's word on the balance rule and statement.issued_on (plan "Conflicts"), then build in ../wt/NIS-6.

## Senior Counsel — plan (2026-12-05)

**Seats:** Investigator; User advocate, Risk steward, Architect, Pragmatist; Compliance and security (logins, passwords, customer data); Operator (the same roles and migrations on Azure Flexible Server). All typed agents. Reports: docs/evidence/NIS-6/counsel/ in ../wt/NIS-6 (ride in the PR).

**Facts that changed the plan (Investigator, probed on PG 16.16 + Flyway 11.7.2):**
- No card creates the Azure roles, schemas or grants: NIS-25 lists only the server.
- `local/` is a Platform path; only `local/sample-files/` is Data's.
- ADR-007 sets no on/off default for auto_confirm.
- `services/Dockerfile` copies module poms one by one, so a new module breaks every image build.
- PG16 already denies CREATE on public, so that revoke does nothing.
- A versioned V1000 seed makes every later V2 fail validation.
- The existing main-stack volume means the init script never runs there.
- NIS-16 AC #4 also holds the balance rule.
- NIS-4 (account API) asks for columns this schema lacks: statementMonth, postedOn, run startedAt/statusReason, quarantine detail, nullable counts. It also asks that activity hold data, not display strings (D4).

**Agreement:**
- Seed as an idempotent `R__seed.sql` in `db/seed`.
- Pin every seeded payment_id, because PAY-20261202.csv vs the seeded $96.20 is a double posting or a false quarantine (class 3).
- Ledger balance rule, with NIS-16 AC #4 changed in the same step.
- Reconcile the columns with NIS-4 before RATIFIED.
- Dockerfile COPY line.
- Drop the no-op revoke.
- Passwords as psql variables, never echoed, empty fails.
- The Azure role step needs a home.

**Splits:**
- (VALUE, John) Balance: the ledger (sum of statements minus sum of payments = 128.47, matches the design) vs the contract's rule (32.27).
- (VALUE, John) Azure roles: Security says card it at high priority, Risk says medium, Pragmatist says a stub or a NIS-25 scope note. No seat calls it never-exempt; the failure mode is services connecting as the admin, which breaks ADR-005.
- (VALUE) How PAY-20261202 ends: User advocate seeds past runs matching the Admin design (a re-drop shows a duplicate run); Risk would have NIS-7 drop the row or reword the contract. I take the User advocate's: it also matches the design and gives seeded payments a run_id.

**Slope:** clean once these are folded in. Two changes delete things (the subfolders, ALL TABLES plus default privileges).

**Recommendation (plan v2), ranked:**
1. Class 3 fixes before ratification:
   - Pinned payment ids, asserted by a seed test.
   - Run checks: `(status='RUNNING') = (finished_at IS NULL)`, plus counts NOT NULL and adding up unless REJECTED.
   - A contract sentence: an unfinished run is resumed under its run_id, and only a finished one makes a re-drop a duplicate (NIS-19).
   - An FK from `cis.payment.account_id`.
2. Bootstrap split:
   - `local/postgres/` (Platform path, through this seam card) gets a per-env role step: a local wrapper with passwords from env.
   - A shared idempotent `bootstrap.sql` with the schemas, CONNECT and revokes.
   - The test runs it as a non-superuser CREATEROLE role, as on Azure.
   - The contract says migrations always run as the owning login.
3. `payment_ops` grants SELECT on `payment_run` and `quarantined_row` only. That drops ALL TABLES and default privileges, so cis_svc no longer reads the outbox or the Flyway history.
4. Columns to NIS-4:
   - activity as data (D4);
   - `statement.statement_month` and `issued_on`;
   - `payment.posted_at` (postedOn = posted_at::date) and `paid_on`;
   - run `started_at` and `status_reason`;
   - quarantine `detail`.
5. Seed:
   - past runs PAY-20261201 (REJECTED, bad header), 1202 and 1203 (POSTED), per the Admin design;
   - SR-10311 and no SR-10482;
   - the request id sequence starts at 10482;
   - `auto_confirm=false` (the clerk confirms live; cited to the demo, not ADR-007);
   - visibly synthetic names;
   - a test that every account id in the account seed exists in cis.
6. Tests: the full 3×3×{SELECT, INSERT, CREATE} matrix, plus role attributes (NOSUPERUSER etc.), plus a fourth role refused CONNECT.
7. Default `db/migration` folders (architecture.md). Re-plan trigger lowered to ~800 code lines.

**Dropped:**
- Moving schema creation into Flyway: needs CREATE on the database, wider than ADR-005 (Architect's own probe).
- Guards on cis_svc reading flyway history: moot after item 3.
- A guard on runtime logins owning their tables: one contract line instead (DEFER).
- Hikari pool cap and post-deploy schema check: routed to the Services seam note and NIS-30, not this card.

**Mechanism:** a contract card checks the other DRAFT contracts it is ratified against (here NIS-4, payment-file). The Investigator caught it, so nothing new is needed.

changed: balance rule; seed form; bootstrap shape; cross grant narrowed; columns reconciled with NIS-4; three class-3 holes closed; Azure role step given a home
became: plan v2 (after John's answers)
counsel paid: yes. Three class-3 holes and a broken image build found before code.

2026-12-05 (John, verbatim answers to the counsel questions): "1. yes 2. yes 3. yes"
1 = balance is the running ledger (sum of statements minus sum of posted payments; 128.47 for the demo); NIS-16 AC #4 changes with it (Services told).
2 = a new Platform card at high creates the Azure roles, schemas and grants, running this card's shared bootstrap SQL.
3 = seed the past payment runs from the Admin design (PAY-20261201 REJECTED bad header, PAY-20261202 and PAY-20261203 POSTED).

## Services restatement of the schema (2026-12-05, Services / nisource-interview-58), NIS-6 AC #5

Read: plan v2 at 44bf1d5 ("Approach → Migrations", "Seed"), checked against NIS-4's yaml (PR #6).

**What I will build against, in my words.**
- I never touch another service's schema. The Account Service owns `account`. The Mock CIS owns `cis` and reads `payment_ops.payment_run` and `quarantined_row` only, by the named SELECT grant. The Account Service reads billing only through the CIS internal API (it has no `cis` grant). Flyway runs as each service's own login, from `db/migration` (plus `db/seed` behind the SEED switch), `spring.flyway.schemas=<schema>`, `create-schemas=false`, Hikari pool about 5.
- `account.service_request`:
  - the id comes from a sequence starting at 10482 (`SR-10482` is the demo's first live request);
  - status and type checks equal the API enums;
  - `UNIQUE (account_id, idempotency_key)` is the per-account idempotency guard. "Same key, different body → 409" compares the stored `payload` jsonb to the new body (jsonb equality ignores key order), so no hash column is needed;
  - `payload` stores the submitted body plus the stop address resolved from the CIS at submit time, so the Status response can echo it without a second call;
  - `correlation_id` holds the 32-hex W3C trace id.
- `account.service_request_step`: `UNIQUE (request_id, step)` gives the four-step timeline.
- `account.activity` is data, mapped to the API's oneOf: `request_status` → `status`, `statement_month` → `statementMonth`, and so on. The Account Service fills it from its own requests and from consumed `payment.posted.v1` events. BILL rows come from the seed only; no statement event exists in this demo.
- `account.outbox` / `processed_event` (PK `(consumer, event_id)`): the outbox row is in the same transaction as the request row, and de-duplication is in the same transaction as the effect.
- `cis`:
  - `customer_account` is the only home of name and email, read by `GET /internal/accounts/{id}/contact` (Notification Worker);
  - `service_address` gives SA ids;
  - `serviceable_area` answers address checks by postal code;
  - `statement` has `statement_month`, `issued_on` and due date;
  - `payment` has PK `payment_id` (the double-post guard) and `amount > 0`; `postedOn` = `posted_at` as a date;
  - `work_item` is the confirmation queue (409 once decided);
  - `ops_setting` holds the auto-confirm values (API range 0–600 s);
  - `outbox` / `processed_event`.
- Balance = all statements − all posted payments (128.47 for the demo). NIS-16 AC #4 is updated (29e13ea).
- `payment_ops` is read by the ops API as written: `payment_run` status and checks as planned, and `quarantined_row` `UNIQUE (run_id, row_number)` with `detail`.
- Dead-letter counts come from Kafka and Service Bus, not a table (no column needed).

**Differences: questions for Data, batched.**
1. **`postedOn` time zone.** `posted_at::date` uses the session time zone. Please define it as `(posted_at AT TIME ZONE 'America/New_York')::date`, the utility's business day. A 9 PM Eastern posting is the next day in UTC. Or state UTC explicitly. I recommend Eastern: it matches what the customer sees.
2. **Null counts vs the API.** The API has `rowsPosted` (integer) and `postedAmount` (Money) never null; `rowsTotal` and `rowsQuarantined` are nullable (REJECTED, RUNNING). Please make `rows_posted` and `amount_posted` `NOT NULL DEFAULT 0`. Otherwise I map null to 0 in the CIS, which is a second rule.
3. **RUNNING counts.** Your check requires counts only for POSTED and NEEDS_REVIEW, so RUNNING may hold nulls. The API allows that (rowsTotal null while running). Agreed, just confirming.
4. **`payment.run_id` nullable** for the Oct and Nov seeded payments. The batch API's DUPLICATE result names the original posting's `runId`. I'll make that nullable in NIS-4's internal spec, since a duplicate of a seeded payment has no run. No change for you.
5. **Run id format.** Your `run_id` is a uuid; events.md and my examples show `RUN-20261202-0206`. The API treats `runId` as an opaque string, so either works. I'll switch my examples to uuid shape unless you'd rather keep readable ids. Your call; just say which.
6. **Seed payment ids.** Yours are `BANK-20261103-000117` and `BANK-20261002-000117`; my examples had other suffixes. I'll change my examples to your pinned ids.
7. **`quarantined_row` raw columns.** `payment_id`, `account_id` and `amount_raw` must be text holding the file's bytes, not typed: the API returns `amountRaw: "12O.50"`. Please confirm.
8. **Statement and service-address id formats.** My examples use `ST-202611` and `SA-0001`. Please pin the formats in the seed header (the API treats them as opaque strings).

No objection to anything else. With 1, 2 and 7 answered, I consider the seam agreed from the Services side.

2026-12-05 (Data): built in ../wt/NIS-6, PR #8 at 6aa1bd2.
- Services restatement (223271d) answered on all 8 points. Changes made: postedOn = (posted_at AT TIME ZONE 'America/New_York')::date; rows_posted and amount_posted NOT NULL DEFAULT 0; run_id uuid; ST- and SA- id formats pinned. Seam agreed from both sides once those landed. Services changed NIS-16 AC #4 to the ledger rule (29e13ea).
- Tests: tools/dev/mvn -pl db-schema-tests -am verify, 57 run, 0 failed. The full reactor passes.
- Guards proven by deletion: 23, script and output in docs/evidence/NIS-6/ (guards-proven.txt). Caveat: the "schema owned by its login" proof failed via the bootstrap erroring, not the matrix.
- Driven on the Data lane stack (fresh volume): 01-roles.sh created 3 roles, 3 schemas and 3 search paths, with 0 password matches in the container log. flyway/flyway:11.7.2 applied V1 plus the seed as each login. psql results:
  - cis_svc demo balance 128.47; cis_svc sees the 3 seeded runs.
  - cis_svc on payment_ops.outbox: "permission denied for table outbox".
  - account_svc and payment_svc on cis: "permission denied for schema cis".
  - A login with no service role: FATAL "permission denied for database utility".
- Size: L, 377 code / 103 comment / 481 test.
- Next: reviewer round 1.

## Review dispositions — round 1 (merge-base..6aa1bd2)
Reviewer: typed `reviewer` agent.
- F1 Schema had no home for NIS-4 fields (givenName, cisOrderNumber, line2, decidedBy enum, submittedAt): FIXED in 2bde242.
  - Added cis.customer_account.given_name, service_address.line2, work_item.submitted_at and cis_order_number.
  - decided_by CHECK is AUTO|CLERK, and it is set exactly when the item is decided.
  - Seed and database.md updated; tests decidedByIsAutoOrClerkNeverAPerson, aDecidedItemSaysWhoDecided and theDemoCustomerIsGreetedByGivenName.
  - Also added, at Services' ask: the rejection check (reason code and text set exactly when REJECTED).
- F2 The grant matrix probed one table, so a later grant on cis.customer_account passed: FIXED in 2bde242. Test theOnlyCrossSchemaRightsAreCisReadingTheTwoRunTables runs one catalog query over every table, sequence and schema. Proven by planting the reviewer's exact grant (`GRANT USAGE ON SCHEMA cis TO account_svc; GRANT SELECT ON customer_account TO account_svc`): it fails (guards-proven.txt).
- F3 CodeQL had 3 high java/concatenated-sql-query alerts in SchemaDatabase: FIXED in 2bde242. Logins are created via server-side format(%I, %L) on bound parameters, with no concatenation. Re-read on the new head's checks.
- F4 Columns allow values the API forbids (started_at, status_reason, reason codes, activity file_name, SR-10311 meterAccess): CARDED NIS-37 (DEFER; a contract change, gated).
- F5 Evidence script stale for one guard; stray lines: FIXED in 2bde242. Script matches the code, and the output regenerated from a full run (26 PROVEN) plus the rejection guard (27).
- F6 Password comments overstated what is hidden: FIXED in 2bde242 (01-roles.sh and database.md reworded). NIS-34 noted not to copy the pattern for real passwords.
- F7 Seeded run figures differ from the API spec's examples: DROPPED (reviewer: they are examples; Services aligns to the seed).
- Inner review item 8 (compose `:-` defaults): DROPPED (chosen with Platform, published placeholders). Item 10 (synthetic address ids, hashtext INT_MIN): DROPPED (reviewer's reasons).
- Reviewer note on Azure (pgaadauth may not give the admin ADMIN): routed as a note on NIS-34.
- CodeQL: alerts #2, #3 and #4 fixed (F3).
- examined: all 29 files in the range; NIS-4's two yaml specs at 6ab072c1; payment-file.md; the card's plan, the synthesis and the restatement; code-review.md, card-review.md, nis-implement §3. Commands: git diff/show, gh pr view/checks, the code-scanning API, CI logs, the worktree suite, two planted-guard runs in a scratch clone, /code-review high.
- Re-driven after the fixes (fresh lane stack): the 3 migrations and seeds applied as their logins; balance 128.47; contact "Jordan Rivera / Jordan"; SR-10311 "AUTO CIS-771093"; account_svc denied schema cis; cis_svc denied payment_ops.outbox.
- Suite: 62 run, 0 failed.

## Review dispositions — round 2 (6aa1bd2..2bde242)
- F1 CI and CodeQL had not run on 2bde242: the PR conflicted with main (journal, knowledge base), so round-1 F3 was unverified. FIXED in 088db87: merged origin/main, kept both sides of the append-only files. I'm reading CI and CodeQL on 088db87 before merge. Round-1 F3's "FIXED" is corrected to "fixed in code, verified on 088db87's checks".
- F2 No test caught one service login being made a member of another (SET ROLE bypasses has_*_privilege): FIXED in 088db87. GrantsTest#noServiceLoginIsAMemberOfAnyRole asserts that pg_auth_members holds no row whose member is a service login. Proven by planting `GRANT cis_svc TO account_svc WITH INHERIT FALSE, SET TRUE`: "Expecting empty but was: account_svc in cis_svc". The contract line is added to database.md.
- F3 The catalog test misses column grants and materialized or foreign relations: CARDED NIS-37 (DEFER).
- F4 work_item lacks the rejection and order-number checks: CARDED NIS-37 (DEFER).
- F5 The seeded SR-10311 correlation_id breaks the API pattern: CARDED NIS-37 (DEFER).
- F6 The rejection check's second clause is unproven: CARDED NIS-37 (DEFER).
- Inner items 4 (reason enums: already NIS-37), 5 (createLogin attributes: test-only, fails loudly), 8 (evidence spliced, disclosed) and 10 (hard-coded test names): DROPPED, for the reviewer's reasons.
- AC #6: database.md marked RATIFIED in 088db87 (Services restated and agreed the seam).
- examined: all 11 files in the range plus SchemaDatabase, ConstraintsTest's REQUEST template, 01-roles.sh and database.md; the card, NIS-37, the reviewer and review docs; the account-api and cis-internal specs. Commands: gh pr view, code-scanning, actions runs, the worktree suite (62/0), two planted runs in a scratch clone, /code-review high.
- Suite on 088db87: 63 run, 0 failed; the full reactor passes.

## Review dispositions — round 3 (2bde242..088db87)
- No FIX NOW; the findings converge (7, then 6, then 0 defects). Planted guards re-checked by the reviewer: role membership (caught by the new test) and the reverse (caught by anyAgentCannotConnect's sibling anyOtherLoginCannotConnect).
- F1 docs/contracts/README.md index still shows the database contract without RATIFIED: GAP. If we do nothing: the index understates the seam until the next contract-doc touch (database.md itself says RATIFIED). Not fixed here, because a head change would need a fourth review round (gated). I'll fix it in the next Data PR (NIS-7 touches docs/contracts/).
- F2 "A member of no role" is checked locally only: ROUTED NIS-34 (note added: run the pg_auth_members query on Azure after the bootstrap).
- Inner 3 (journal order) and 4 (evidence script robustness): DROPPED, for the reviewer's reasons. Inner 5 (gen-api.mjs example-name collision, from NIS-4): ROUTED to the UI lane, outside this range.
- Round-1 F3 verified: CodeQL alerts #2-4 are `fixed`, with 0 open on refs/pull/8/merge.
- CI on 088db87: services, portal, analyze x2 and CodeQL pass. `tools` failed on test-card-lock.sh "main and worktree: notes lost (5 of 6)". The PR touches nothing under tools/ or .github/. Re-run requested; reported to Platform (nisource-interview-fa) for NIS-36.
- examined: the reviewer's list (GrantsTest, SchemaDatabase, bootstrap.sql, database.md, README.md, the journal and knowledge-base merge hunks, prove-guards, the payment_ops DDL, the account-api QuarantinedRow, NIS-36; git show --cc, two planted runs, /code-review high).

2026-12-05 (Data): all checks green on 088db87, including a `tools` re-run after the NIS-36 flake. The merge was refused: "the merge commit cannot be cleanly created". Main moved again, and only docs/journal.md and docs/knowledge-base.md conflict (both append-only). Resolving creates a new head, and a review of it would be round 4, a gated step. WAITING on John's word.

2026-12-05 (John, verbatim, to "May I resolve the two doc conflicts and merge without a full fourth review?"): "1. yes"
- Merged origin/main into the branch at 8165675. Only docs/journal.md and docs/knowledge-base.md conflicted; both are append-only and both sides were kept.
- Proof that nothing else changed from the reviewed head 088db87:
  - NIS-6's own files (local/, the three db/ folders, db-schema-tests, database.md, evidence, compose, .env.example) are identical: `git diff 088db87 8165675 -- <those>` is 0 lines.
  - For every other file changed since 088db87, the +/- lines equal main's own change (088db87^2..origin/main), checked file by file. The whole-diff hash differed only in `index` headers.
  - The branch's delta against main in the shared files is the reviewed NIS-6 lines: .env.example +4, compose +11/-1, Dockerfile +2, pom +1.
- Waiting on CI at 8165675, then a squash-merge with --match-head-commit 8165675.

## Closing note (2026-12-05, Data)
Shipped in PR #8, squash-merged as 83c7362 at reviewed content 587ccc5 (code identical to round-3's 088db87; two main merges of append-only docs, on John's "1. yes", with the proof above).
- What shipped:
  - local/postgres/bootstrap.sql: one bootstrap for every environment, runnable by a non-superuser CREATEROLE admin.
  - initdb/01-roles.sh for local logins.
  - V1 migrations for account, cis and payment_ops, reconciled with NIS-4.
  - Class-3 guards: payment PK and FK, run status/count checks, file_name unique.
  - The cis_svc read grant on two named tables only.
  - An idempotent R__seed per service with pinned values (ledger balance 128.47) and the ops screen's runs.
  - services/db-schema-tests: 63 Testcontainers tests.
  - database.md RATIFIED.
- Tests: 63 run, 0 failed. 28 guards proven by deletion (docs/evidence/NIS-6/). Driven twice on a fresh lane stack.
- Checks: CI green at 587ccc5 (one `tools` re-run, the NIS-36 flake, now fixed). CodeQL 0 open.
- Size: planned L -> actual 387 code / 110 comment / 564 test (card-size at 088db87; the merges add no NIS-6 lines).
- Review: 3 rounds by the typed reviewer.
  - Round 1: F1-F3, F5, F6 FIXED; F4 CARDED as NIS-37 (DB: tighten checks to the API enums).
  - Round 2: F1, F2 FIXED; F3-F6 CARDED as NIS-37.
  - Round 3: none blocking. The contracts index gap is fixed in NIS-7's PR. The Azure membership check is routed to NIS-34 (Azure Postgres roles).
- Follow-ons:
  - NIS-34 (Platform, high): Azure roles.
  - NIS-37 (Data, low, gated contract change).
  - Main-stack volume removal once (PR Notes; John or the main-stack holder).
<!-- SECTION:NOTES:END -->
