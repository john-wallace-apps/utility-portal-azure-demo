# NIS-6 counsel: Investigator (2026-12-05)

Material: NIS-6 (database schema, logins, grants, seed) plan v1 at 9c4820d, and `docs/contracts/database.md` at 9c4820d.
Today's `main` is 05b3b80. Since 9c4820d the card has changed only in its Implementation Notes, and `database.md` has not changed (`git diff 9c4820d HEAD`).
Throwaway probes I ran: `postgres:16-alpine` (16.16) and `flyway/flyway:11.7.2`. Boot 3.5.16 pins Flyway 11.7.2, pgjdbc 42.7.11 and Testcontainers 1.21.4 (from `~/.m2/.../spring-boot-dependencies-3.5.16.pom`).

## Claims checked

| # | Claim | Verdict | Evidence |
|---|---|---|---|
| 1 | Demo balance: statements total 347.64, payments total 219.17, so ledger = 128.47. The contract rule (latest statement minus payments since) gives 32.27 | CONFIRMED (arithmetic) | 58.12+64.85+96.20+128.47 = 347.64. 58.12+64.85+96.20 = 219.17. 128.47-96.20 = 32.27. Overview shows "AMOUNT DUE $128.47 Due December 18" |
| 2 | The contract states the balance rule | CONFIRMED, plus a second holder the plan does not name | `database.md`: "latest statement amount minus payments posted since it". **NIS-16 AC #4: "Balance derived as latest statement minus payments since"** |
| 3 | Overview: "Bill issued · Nov 28", last payment $96.20 on Dec 2 from PAY-20261202, 42 Elm Street Columbus, Active · Gas | CONFIRMED | Overview.dc.html text |
| 4 | Billing figures: statements Aug–Nov, payments on Oct 2 and Nov 3, file names | UNCHECKABLE | The Billing screen is not saved. John or the UI lane could check it on the canvas |
| 5 | `0000-4410-77`'s $120.00 was posted Dec 3. `0000-9981-02` is not found. `0000-2307-15` has a bad amount. PAY-20261204 has 1,845 rows | CONFIRMED | Admin.dc.html: "877 0000-4410-77 $120.00 Duplicate payment ID (already posted Dec 3)", "212 0000-9981-02 … Account not found", "1,503 0000-2307-15 12O.50" |
| 6 | Serviceable postal codes 43215, 43054, 43023 | CONFIRMED | 43023 Granville is prefilled in RequestStart. 43054 New Albany is in Status and in events.md |
| 7 | `auto_confirm_delay_seconds=10` comes from ADR-007 | CONFIRMED | ADR-007: "default 10 s" |
| 7b | `auto_confirm=false` comes from ADR-007 | WRONG source | ADR-007 gives no default on/off state |
| 8 | The status enum is `SUBMITTED, CHECKED, SENT_TO_BILLING, CONFIRMED, REJECTED` | CONFIRMED | account-api.md, and NIS-4 plan item 3 |
| 9 | "Each service runs its own migrations (architecture.md)" | CONFIRMED | architecture.md:141 "Flyway migrations (Data lane designs, owner service runs)". Its path is `db/migration/`. The plan's `db/migration/<schema>/` differs, and architecture.md is not in the plan's doc update |
| 10 | "The migration folders and `local/` are Data paths" | WRONG for `local/` | lanes.md:13 gives `local/` (except sample files) to Platform. Data owns only `local/sample-files/` (lanes.md:12). `services/pom.xml` and `services/Dockerfile` are listed in no lane |
| 11 | The test module is a two-line Platform touch, "added to the reactor" | Incomplete | `services/Dockerfile` copies only the four module poms, then runs `-pl $MODULE -am dependency:go-offline`. Probe: listing an absent module gives `Child module …/db-schema-tests … does not exist`. The image build breaks unless the Dockerfile copies the new pom |
| 12 | "Revoke CREATE on public" | Already true by default | Probe on PG 16: `has_schema_privilege('public','public','CREATE') = f`. PUBLIC still has CONNECT=t and TEMP=t on the database |
| 13 | `ALTER DEFAULT PRIVILEGES … GRANT SELECT` covers later tables | CONFIRMED, only for tables payment_svc creates | Probe: `cis_svc` can read a later table created by `payment_svc`, but a table created by the superuser gives `permission denied for table by_superuser`. The INSERT gives `permission denied` |
| 14 | `cis_svc` gets SELECT on `payment_ops` | Side effect | Probe: `cis_svc` can also read `payment_ops.flyway_schema_history`. Flyway puts its history table in the schema named by `schemas` |
| 15 | Seed as `V1000__` in a separate location | CONFIRMED that it works, with a side effect | Probe (Flyway 11.7.2): after V1 and V1000 are applied, a new `V2__` fails with `Validate failed: Detected resolved migration not applied to database: 2 … set -outOfOrder=true`. It fails both with and without the seed location |
| 16 | `lane-stack.sh up data` starts Postgres with the real init script | STALE until this card lands | Compose `postgres` mounts only `postgres-data:` and has no initdb mount. The `data` profile includes postgres (CONFIRMED) |
| 17 | The init script runs on stack start | Conditional | The postgres image runs initdb scripts only when the data directory is empty (Docker Hub postgres page; not fetched today). The volume `upd-main_postgres-data` already exists (`docker volume ls`) |
| 18 | `.env.example` already holds `POSTGRES_PASSWORD` as a local-only placeholder | CONFIRMED | `.env.example`: "LOCAL-ONLY placeholder passwords" |
| 19 | CI and CodeQL green (Definition of Done) | STALE | `.github/` does not exist. NIS-3 (CI and governance) is In Progress; its plan runs `mvnw -f services/pom.xml verify` with Testcontainers |
| 20 | "The Platform lane's database card" creates the Azure roles | WRONG: no such card | NIS-25 (Azure IaC) lists "PostgreSQL Flexible (Burstable)" but no roles, schemas or logins. No other card mentions them (grep of `backlog/tasks`). Entra role naming on Flexible Server: UNCHECKABLE without the docs page. The Platform or Operator seat could check it |
| 21 | The forest tool is not adopted | CONFIRMED | dev-practices.json notes: "forest and review-card are not adopted yet" |

## What the material leaves out (facts)

**Sources and holders of the same columns.** NIS-4 (the Account API contract card) is In Progress, not ratified. Its UI restatement was accepted by Services at 05b3b80. Several of its fields have no column in `database.md` or the plan:
- **Statements:** `statementMonth`. NIS-4 says deriving it from the dates "is ambiguous": the November period ends Nov 26.
- **Payments:** `postedOn` is a date that "matches the file date, not the event's paidOn". The plan seeds "Oct 2 / Nov 3 / Dec 2" without saying whether those go in `paid_on` or `posted_at`. The events.md example has paidOn 2026-12-01 for the $96.20.
- **Summary:** `lastPayment.method`, `service.status`, `commodity`, `newestOpenRequest`.
- **Activity (D4):** NIS-4 carries data only, with no display strings. `database.md` stores `title`, `subtitle` and `chip`.
- **Payment runs (D13):** `startedAt` and `statusReason`. `payment_run` has neither.
- **Quarantine (D14):** an optional `detail` ("already posted Dec 3"). `quarantined_row` has no such column.
- **Issue date:** NIS-4 has no statement `issuedOn`, which the plan adds.

**The sample files (NIS-7, payment file contract, Data, not started).**
- payment-file.md says `PAY-20261202.csv` is "clean, includes the demo account's $96.20". The plan seeds that same payment as already posted from that file. If the demo drops that sample file, its $96.20 row either matches the seeded `payment_id` (it becomes DUPLICATE and the run NEEDS_REVIEW) or does not (the payment posts twice). The plan does not state the seeded payment ids. The events.md example id is `BANK-20261202-000117`.
- The 1,842 posted rows of `PAY-20261204` can only post to account ids that exist among the ~50 seeded.
- The seeded `cis.payment.run_id`s have no `payment_run` rows, because payment_ops is not seeded. The Admin design shows earlier runs: 1,977, 1,611 and a rejected file.

**Other cards' rules the schema meets.**
- **Run counts:** NIS-19 AC #3 (crash, then rerun, posts once) runs into `file_name UNIQUE`: a rerun of the same file cannot insert a second run row. NIS-4 has `rowsTotal` and `rowsQuarantined` nullable for rejected files. In SQL, a CHECK whose expression involves NULL passes.
- **The feed:** the Overview feed also shows SR-10482 (a move, "Sent to billing system", the one open request). The plan seeds only SR-10311.

**Inherited rules and their reasons.**
- ADR-005: one login per service, rights on its own schema only, so ownership is enforced by grants. The one exception is that `cis_svc` reads `payment_ops`. Payments are posted through the CIS API, not into `cis`.
- Never-exempt class 3 (a payment posted twice or lost): the PK on `payment_id`.
- Never-exempt class 4 covers names, addresses **and** emails. Addresses also live in `cis.service_address` and in `account.service_request.payload`; events.md's request payload carries addresses and a phone number. The plan's "names and emails only in `cis.customer_account`" covers names and emails only.
- Fake brand only. The design's demo email is `j.rivera@example.com`.

**Files several open cards touch.**
- `.env.example`: NIS-6 and NIS-33 (dev Service Bus namespace, Platform).
- `docs/contracts/database.md`: NIS-6, and NIS-4 cites it as the second holder of the enums.
- `services/pom.xml`: NIS-6 (the new module) and NIS-3 (CI runs it).
- `docker-compose.yml`: NIS-6 (the init mount), and NIS-21 and NIS-20 by their scope (Keycloak import, SFTP and Azurite).
