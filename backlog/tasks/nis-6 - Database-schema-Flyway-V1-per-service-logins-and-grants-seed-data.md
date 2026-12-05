---
id: NIS-6
title: 'Database schema: Flyway V1 per service, logins and grants, seed data'
status: In Progress
assignee:
  - data
created_date: '2026-12-05T05:34:48Z'
updated_date: '2026-12-05 16:41'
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
- [ ] #1 Each service's Flyway migrations apply cleanly against Postgres 16 in a Testcontainers test
- [ ] #2 A test proves account_svc cannot write cis or payment_ops, and cis_svc can only read payment_ops (guards proven by deletion)
- [ ] #3 cis.payment has its primary key on payment_id; payment_run has the count check constraint
- [ ] #4 Seed data matches the design (demo account 0000-1234-56, its statements and three payments)
- [ ] #5 The Services lane has restated the schema on this card; counsel convened
- [ ] #6 docs/contracts/database.md marked RATIFIED
<!-- AC:END -->

## Implementation Plan

<!-- SECTION:PLAN:BEGIN -->
## Plan v1 (2026-12-05, Data: nisource-interview-d4)

**Still wanted?** Yes. If we do nothing, NIS-14, 15, 16, 17 and 19 (every Services feature and the payment processor) have no tables, and the database seam stays unratified, so no lane can build across it.

**Scope.** The smallest version that ratifies the seam: (1) a Postgres init script that creates the three service logins and their schemas (each login owns its own schema and nothing else); (2) one Flyway `V1__` per owning service, creating exactly the tables in `docs/contracts/database.md`, with the constraints that guard money and de-duplication; (3) seed migrations, kept in a separate Flyway location that an environment switch turns on, holding ~50 accounts, the demo customer and the design's figures; (4) one Testcontainers test module that runs the real init script and all three services' migrations, each under its own login, and proves the grants and constraints; (5) `database.md` updated to match what landed, then RATIFIED after the Services lane restates it. Done means AC #1–#6 are checked.

**Goal served.** Milestone 1 (Saturday): contracts first, then parallel lanes. This seam unblocks the most cards.

**Approach.**
- `local/postgres/init/01-logins.sh`, mounted in `docker-compose.yml` at `/docker-entrypoint-initdb.d`. It creates `account_svc`, `cis_svc` and `payment_svc` as LOGIN roles with passwords from env (`ACCOUNT_DB_PASSWORD`, `CIS_DB_PASSWORD`, `PAYMENT_DB_PASSWORD`; local-only placeholders added to `.env.example` beside `POSTGRES_PASSWORD`). It creates schemas `account`, `cis` and `payment_ops`, each `AUTHORIZATION <its login>`. It revokes `CREATE` on `public` and revokes the database's default `TEMP`/`CONNECT` from PUBLIC, granting `CONNECT` to the three logins only.
- Migrations live under each owning service at `src/main/resources/db/migration/<schema>/` (a folder per schema, so the classpath locations never collide): `account-service` → `account`, `mock-cis` → `cis`, `payment-processor` → `payment_ops`. Each runs as its own login, so every table it creates is owned by that login.
- `payment_ops` V1 also holds the one cross-schema grant (`GRANT USAGE ON SCHEMA payment_ops TO cis_svc`, `GRANT SELECT ON ALL TABLES`, and `ALTER DEFAULT PRIVILEGES … GRANT SELECT` so later tables follow). The grant is versioned with the tables it covers, and runs in Azure the same way.
- Constraints: `cis.payment` PK `payment_id`, `amount numeric(12,2) CHECK (amount > 0)`. `payment_run.file_name` UNIQUE, with `CHECK (finished_at IS NULL OR rows_posted + rows_quarantined = rows_total)` and a status check. `service_request` gets `UNIQUE (account_id, idempotency_key)` and a status check equal to the API enum (`SUBMITTED|CHECKED|SENT_TO_BILLING|CONFIRMED|REJECTED`). `service_request_step` gets `UNIQUE (request_id, step)`. `processed_event` PK `(consumer, event_id)` in all three schemas. `work_item.status` check. An outbox index where `published_at IS NULL`.
- Seed under `src/main/resources/db/seed/<schema>/V1000__seed.sql`, applied only when the service's Flyway locations include it. The Services lane sets that from env, e.g. `SPRING_FLYWAY_LOCATIONS=classpath:db/migration/cis,classpath:db/seed/cis`. `generate_series` makes it deterministic. All names are fake, all emails `@example.com`.
  - `cis`: 50 accounts, including the demo `0000-1234-56` (Jordan Rivera, 42 Elm Street, Columbus OH 43215, gas, active), `0000-4410-77` and `0000-2307-15`. `0000-9981-02` must NOT exist (the ops screen's "account not found"). There are four statements per account, Aug–Nov 2026; the demo's are the design's ($58.12, $64.85, $96.20, $128.47; November issued Nov 28, due Dec 18). The design's payments are posted: Oct 2 $58.12 (PAY-20261002.csv), Nov 3 $64.85 (PAY-20261103.csv) and Dec 2 $96.20 (PAY-20261202.csv), all BANK_BILL_PAY. One more is posted for `0000-4410-77`, $120.00 on Dec 3 in PAY-20261203.csv: that is the payment NIS-7's 1,845-row file duplicates. Serviceable areas are 43215, 43054 and 43023. `ops_setting`: `auto_confirm=false`, `auto_confirm_delay_seconds=10` (ADR-007).
  - `account`: the demo's Overview feed. It has `activity` rows for the November bill, the Dec 2 payment and SR-10311 (start service, completed Nov 15), plus the `service_request` SR-10311 itself (CONFIRMED) and its steps, so the feed's DETAILS link resolves.
  - `payment_ops`: none (see NOT DOING).
- `services/db-schema-tests/`: a test-only Maven module, added to the reactor. JUnit 5 with Testcontainers `postgres:16-alpine`; it mounts the real `local/postgres/init/01-logins.sh` and runs Flyway three times, each as its login, over `filesystem:` locations of the three services' folders, migration and seed. That makes one test run cover the real init script and the real files.
- Contract doc: `database.md` updated to what landed (folders, seed switch, login names and env, the added `statement.issued_on`, the balance rule below), then RATIFIED after the Services restatement.

**Options considered.**
1. *Schemas and grants in the init script; Flyway as each login* (chosen). Every object is owned by the login that uses it, and the one cross grant lives in the migration of the schema it opens.
2. *One superuser Flyway run for all schemas.* Simpler to test, but tables would be owned by the superuser and grants would need hand-maintaining. It also breaks "each service runs its own migrations" (architecture.md).
3. *Seed as `R__` repeatable migrations in the main location.* Seed would then go into every environment with no switch. In a real utility, seed data in the production migration path is a defect; the separate location costs nothing.

**Reversibility.** The schema is a persisted format and a contract between lanes. Until anything stores real data (nothing does; demo only), V1 can still be edited in place. After this card merges and other lanes build on it, a change is a V2 plus a contract card (gated). Care goes into matching the contract and the API enum exactly, and into the money and de-duplication constraints.

**What already knows this.**
- Sources: `docs/contracts/database.md` (DRAFT, the spec); `docs/contracts/account-api.md` (the status enum, the `SR-#####` ids); `docs/contracts/payment-file.md` (payment id format, file names, the duplicate rule); `docs/contracts/events.md` (the outbox and `processed_event` shape); ADR-005 (logins), ADR-007 (auto-confirm); the UI design canvas (the seed figures: Billing, Overview, Admin and Status screens).
- Holders after this card: the migrations are the one source of truth for the schema (the contract says so once they land). `database.md` keeps the summary and points at the folders. The demo account id and figures will also live in NIS-21's Keycloak user (`account_id` claim) and NIS-7's sample files: those two read the seed, they do not redefine it.
- Inherited rules: one login per service with rights on its own schema only (ADR-005: least privilege, blast radius); `cis.payment` PK on `payment_id` (never-exempt class 3); names and emails only in `cis.customer_account` (class 4).

**Forest signals and grade.** `tools/forest` is not adopted yet (dev-practices.json: "no history"), so there are no signals. Judgement alone: CLEAN. The card creates the one holder and adds no second definition.

**Debt.** Adds one: the seed figures and NIS-7's sample files must agree on the `0000-4410-77` duplicate (account, amount, date). The NIS-7 generator should read the seed's values from one place; I will note that on NIS-7. Removes none.

**NOT DOING.**
- Service wiring (JDBC, Flyway dependencies and datasource config in each service's pom and `application.yml`). *If we do nothing:* no service runs its migrations at boot until the Services lane's first card for that service adds it; the seam note on this card gives them the exact properties.
- Azure logins (managed-identity Entra roles on Flexible Server, passwords in Key Vault). *If we do nothing:* the Azure database has no service roles until the Platform lane's database card creates them; the migrations already assume the roles exist and run unchanged.
- Seeded payment runs in `payment_ops`. *If we do nothing:* the ops payment-runs screen starts empty until the demo drops its first file, which is also when that screen is shown.
- Keycloak users (NIS-21).

**The way out.** None: it refuses no user anything.

**Other handlers on the same event.** None: no input handling.

**Conflicts with the project's principles.** One, for John. The contract's balance rule ("latest statement amount minus payments posted since it") contradicts the design: the Dec 2 $96.20 payment comes after the November bill (Nov 28), so the rule gives $32.27, but the design shows $128.47 due. I propose instead: **balance = sum of all statements − sum of all posted payments**, which gives $128.47 from the seed (347.64 − 219.17). That is also a running ledger, which is how a utility actually bills. Also: `statement` needs `issued_on` (the feed shows "Bill issued · Nov 28").

**For the implementer.**
- Never-exempt 1: passwords only from env; `.env.example` holds local-only placeholders labelled as such, as `POSTGRES_PASSWORD` does now.
- Never-exempt 3: PK on `cis.payment.payment_id`; the run count check; `file_name` unique. Each one proven by deleting it and watching a test fail.
- Never-exempt 4: names and emails only in `cis.customer_account`, the only table holding them. `account_svc` and `payment_svc` cannot read `cis` (tested), and `cis_svc` cannot write `payment_ops` (tested).
- Fake brand and sample data: fake names, `@example.com` emails.
- Stay in lane: the migration folders and `local/` are Data paths. The `docker-compose.yml` mount and `.env.example` are a two-line Platform-owned touch, made through this seam card (I'll tell Platform). The new test module is under `services/`, owned by Data per `lanes.md` ("Flyway migrations under every service").

**Tests (flagged).**
1. Each service's migrations (and its seed) apply cleanly as its own login.
2. `account_svc` cannot SELECT, INSERT or CREATE in `cis` or `payment_ops`.
3. `payment_svc` cannot read `cis`.
4. `cis_svc` can SELECT `payment_ops.payment_run` and `quarantined_row`, including a table created after the grant (default privileges), and cannot INSERT, UPDATE or DELETE them.
5. A duplicate `payment_id` insert fails.
6. A finished run whose counts do not add up fails; a running one is allowed.
7. A duplicate `file_name` fails.
8. A duplicate `(account_id, idempotency_key)` fails.
9. A bad status fails.
10. The seed: the demo account's statements and payments equal the design's; balance by the agreed rule = 128.47; `0000-9981-02` is absent; `0000-4410-77`'s Dec 3 payment is present.

Guards 2–8 are each proven by deletion, with the command and failure recorded on the card.

**Drive it.** `tools/dev/lane-stack.sh up data` (Postgres with the real init script). Then the `flyway/flyway` container runs the three folders as the three logins against it, and `psql` as each login shows the denials and the seed balance. Output goes on the card.

**Size band.** L (301–1,000 code lines; SQL counts as code). Estimate: ~350 SQL and shell plus ~40 pom. Tests are about 300, reported beside the band.

**Re-plan trigger.** About 2,000 code lines, or review round 3 not converging.

**Counsel.** Yes (contract, seam, L). The core four, plus Compliance and security (logins, grants, customer data) and Operator (the same roles must work on Azure Flexible Server).

**Seam: Services lane owes.** A restatement on this card of the schema it will build against, and the wiring properties per service: `spring.flyway.locations=classpath:db/migration/<schema>[,classpath:db/seed/<schema>]`, `spring.flyway.schemas=<schema>`, `spring.flyway.create-schemas=false`, `spring.datasource.username=<login>`, password from env.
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
<!-- SECTION:NOTES:END -->
