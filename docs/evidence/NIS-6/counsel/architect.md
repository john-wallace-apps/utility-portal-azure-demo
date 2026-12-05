# NIS-6 counsel: Architect (2026-12-05)

Material: NIS-6 plan v1 and `docs/contracts/database.md`, both at 9c4820d. I used the Investigator's corrections as the facts.

## My read

The core shape is right, and it fits ADR-005: each login owns its own schema, Flyway runs as that login, and the one cross-schema grant is versioned with the tables it opens. Three things are wrong with the frame, though. Each would bite another lane later.

1. **The role and schema list has no Azure home.** The plan puts logins, schemas and CONNECT grants in a `docker-entrypoint-initdb.d` script. That mechanism is local-only. It also runs only when the data volume is empty, and `upd-main_postgres-data` already exists (Investigator 17). No card creates these roles or schemas in Azure: NIS-25 lists only "PostgreSQL Flexible" (Investigator 20). The plan's NOT DOING points at "the Platform lane's database card", which does not exist. Under ADR-006 this is a local shortcut with no Azure counterpart. I also tried keeping the frame by moving schema creation into Flyway. That fails: a service login would then need CREATE on the database, which is wider than ADR-005 allows.
2. **The database contract would be ratified against an Account API that is still moving, and it disagrees with that API.** NIS-4 (the Account API contract) explicitly passed NIS-6 a request: "activity columns hold data, not copy" (D4). The plan keeps `title`, `subtitle` and `chip`. That makes a second holder of UI wording, in the wrong lane. The plan also has no column for several NIS-4 fields:
   - `statementMonth`
   - which date `postedOn` maps to (`paid_on` or `posted_at`)
   - `payment_run.started_at` and `status_reason`
   - `quarantined_row.detail`
   - nullable counts for a REJECTED file.
3. **The balance rule and the demo figures each have three or more holders, and the plan names only some.**
   - The balance rule is in `database.md`, in NIS-16 AC #4 ("latest statement minus payments since"), and in the seed test. The plan changes only the first.
   - The posted $96.20 is seeded as already posted from `PAY-20261202.csv`, yet `payment-file.md` says that sample file "includes the demo account's $96.20". Dropping that file in the demo either produces a DUPLICATE or posts the payment twice (never-exempt class 3), and that depends on a `payment_id` the plan never states.

**Grade: MINOR, not CLEAN.** There are 3+ holders per concern (balance rule; demo payment figures; role and schema names). The measured half cannot be checked because `tools/forest` is not adopted. Both are fixed in this card or carded. Neither blocks landing.

## Smallest right version (ranked, at most three changes; size stays in the L band, roughly net zero)

1. **One bootstrap file for schemas and grants, one runner per environment for roles.**
   - Put `CREATE SCHEMA … AUTHORIZATION`, the CONNECT grants and the PUBLIC revokes in one idempotent SQL file (`IF NOT EXISTS`) under a Data-owned path, with the login names as psql variables.
   - Role creation stays per environment: a password role locally, an Entra principal on Flexible Server. That Azure detail is a guess; Operator should check it.
   - The local initdb wrapper (Platform's `local/`, through this seam) calls the shared file. Because the file is idempotent, it can also be re-run against the existing volume.
   - Add the Azure runner to NIS-25 as a line (an azd postprovision hook), told to Platform.
   - In `payment_ops` V1, write the grantee as a Flyway placeholder (`${cis_login}`). Grant SELECT on the two named tables only (`payment_run`, `quarantined_row`), and drop `ALL TABLES` and `ALTER DEFAULT PRIVILEGES`. This deletes a mechanism, and it stops `cis_svc` reading `flyway_schema_history` and the `payment_ops` outbox (Investigator 13, 14).
2. **Reconcile with NIS-4 before marking RATIFIED.**
   - The activity table stores data (kind, ref ids, amount, status, statement month, `occurred_at`) per D4.
   - Add the missing columns listed in point 2 of my read.
   - Write in the contract that `postedOn` = `posted_at::date` (the file date).
   - State that a crash rerun resumes the existing RUNNING row, because `file_name` UNIQUE forbids a second row (NIS-19 AC #3).
   - If John takes the ledger balance rule, NIS-16 AC #4 changes in the same commit as `database.md`.
3. **Seed and folder layout.**
   - Make the seed `R__seed.sql` (idempotent) in the separate `db/seed` location, not `V1000__`. The Investigator showed `V1000` makes every future `V2__` fail validation (Investigator 15).
   - Drop the `<schema>` subfolder and use `db/migration` as `architecture.md` says. Nothing collides: each jar carries only its own folder, and the test uses separate `filesystem:` paths. That is one property fewer for Services, and no departure that would need an architecture edit.
   - State the seeded `payment_id`s in the contract, and write the `PAY-20261202` outcome once (re-drop → DUPLICATE) in `payment-file.md`, carried to NIS-7 (the payment file contract card).
   - Add one test asserting that every account id in the `account` seed exists in the `cis` seed.
   - The Dockerfile must COPY the new module's pom, or the image build breaks (Investigator 11). That is a Platform touch to name in the plan.

## Slope

Neutral if the three changes are taken. Without them, the slope is negative: three lanes (Services, Platform, Data's own NIS-7 and NIS-19) each inherit a quiet disagreement that surfaces Monday on Azure or mid-demo.

## Steelman and what would change my mind

The initdb script is the standard Postgres-image idiom, it is fast, and Azure roles differ anyway. If Platform shows that NIS-25 already creates the schemas, roles and CONNECT grants under the same names, change 1 shrinks to the placeholder and the named-table grant. If John wants the activity feed's copy stored server-side, D4 must be reopened on NIS-4 first, not overridden here.
