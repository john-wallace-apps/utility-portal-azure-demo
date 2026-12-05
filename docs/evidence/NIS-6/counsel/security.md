# NIS-6 counsel: Compliance and security (2026-12-05)

Material: NIS-6 (database schema, logins, grants, seed) plan v1 and `docs/contracts/database.md`, both at 9c4820d. I used the Investigator's corrections as fact (#12, #13, #14, #17, #20 matter here).

## My read

The local design is sound for least privilege. There is one login per schema, the only cross grant is SELECT, `cis_svc` can never write `payment_ops`, the passwords come from env, and the seed uses fake names and `@example.com` addresses. No never-exempt mechanism is reachable from this plan as written. My concerns are three gaps where the obvious shortcut would create one.

1. **Azure has no home for the roles (class 1 posture, ADR-005).** Investigator #20: no card creates the schemas, the service roles or the grants on Flexible Server. NIS-25 AC #2 covers only how a credential gets into the app ("managed identity where the SDK supports it, else Key Vault references"). The init script that creates the schemas is local only, so on Azure nothing creates `account`, `cis` or `payment_ops` at all. If we do nothing: on Tuesday the quickest path to a green Azure run is every service connecting as the Flexible Server admin. That breaks ADR-005's blast radius, and the admin password ends up in Key Vault and in three apps. *Smallest fix (about 20 lines, in this card):* split the init script into (a) `01-roles.sh`, which only creates the local logins, and (b) `02-schemas.sql`, which creates the schemas with AUTHORIZATION, the revokes and the CONNECT grants, and does not depend on the environment. Azure then runs (b) unchanged after its own role step. The grants test runs the same file, so it covers both environments. Also add one line to `database.md`: "Azure: the same three role names, authenticated by Entra managed identity (or a Key Vault secret); never the admin login; no connection string in app settings." Then card the Azure role step in Platform at high priority (it depends on NIS-25). One guess, which Operator should check: with Entra auth the Postgres role name must equal the identity's name (`pgaadauth_create_principal`), so the identities would be named `account_svc` and so on.

2. **The init script's handling of passwords.** (a) Pass each password as a psql variable (`psql -v pw="$ACCOUNT_DB_PASSWORD"`, then `PASSWORD :'pw'`), not as a string inside SQL. A quote in a password otherwise breaks the script, and the value is easy to echo. (b) No `set -x` and no `psql -a`/`-e`: either would print the passwords into `docker logs`, which end up in CI logs. (c) Fail loudly if a variable is empty, both in compose (`${ACCOUNT_DB_PASSWORD:?set in .env}`, the same pattern as `POSTGRES_PASSWORD`) and in the script (`: "${X:?}"`). (d) In the Testcontainers test, generate the three passwords per run (a random UUID) rather than writing literals. That leaves no secret-shaped strings in the repo for scanners or reviewers to argue over.

3. **The test should be a full matrix, not a selection.** The plan tests 2 to 4 (six denial cells). Replace them with one parametrised test: 3 logins × 3 schemas × {SELECT, INSERT, CREATE}. Only own-schema cells and `cis_svc` SELECT on `payment_ops` are allowed. Add two cheap asserts on top:
   - each login has NOSUPERUSER, NOCREATEDB, NOCREATEROLE and NOBYPASSRLS (`pg_roles`);
   - a fourth role, created in the test, cannot CONNECT (this proves the PUBLIC revoke).

   This adds about 40 test lines and closes "payment_svc writes account" and "cis_svc writes account", which the plan's list misses. To prove a denial by deletion, add the forbidden grant and watch the test go red. Investigator #12: "revoke CREATE on public" is already the PG 16 default. Keep it in the script as a statement of intent (one line), and assert it in the matrix.

## Smaller points (no change needed, or a note in the contract)

- **Class 4 wording.** Addresses live in `cis.service_address`, in `account.service_request.payload` and in both outboxes (the events.md request payload carries an address and a phone number). The contract's "the only place names and emails live" is true but reads as if it covered all customer data. Add one line: "addresses: also in `service_request.payload` and in outbox payloads, scoped by `account_id`; never logged." Whether events should carry addresses at all is an events.md question, outside this card.
- **The `cis_svc` grant.** `quarantined_row.raw` holds a raw CSV line. The payment file has no name, address or email columns (payment-file.md), so the SELECT grant exposes no customer data. `cis_svc` reading `flyway_schema_history` (Investigator #14) is harmless. DROP.
- **Runtime login = migration owner.** Each service's runtime login owns its schema, so it can run DDL. A SQL injection could drop that service's own tables, but nobody else's. Separating migration roles from runtime roles is the textbook fix, but it doubles the roles and the Azure work. DEFER, with this line in the contract. If we do nothing: the blast radius of an injection stays at one schema.
- **The existing volume (Investigator #17).** The init script never runs on the existing `upd-main_postgres-data`, so the roles are missing, and the obvious workaround is to point the services at `postgres`. Say on the card that the local reset is a volume rm (local, not gated), or make the script idempotent and give it a re-run command.
- **Seed.** Fake names and `@example.com` are correct. Make sure the `generate_series` names are visibly synthetic (for example "Sample Customer 017") so nobody mistakes a seeded row for a real person.

## Smallest right version and size

The plan as written, plus the split init script, the psql-variable passwords and random test passwords, the matrix test and two contract lines. That is roughly +20 SQL/shell and +40 test lines, and the L band is unchanged. Plus one new Platform card (the Azure roles and schemas).

## Slope

CLEAN. Splitting the init script removes a future second holder of the grants: without the split, Azure would grow its own copy.

## Recommendation, ranked

1. Split the init script so schemas and grants are shared with Azure, and card the Azure role step now. This is the one item for John: fix it in this card, or card it at high priority.
2. Passwords as psql variables, never echoed, fail if empty, random in tests.
3. The full grant matrix plus the role-attribute and CONNECT asserts.

## What would change my mind

On item 1: if the Operator shows that NIS-25's Bicep can create the schemas and grants itself (a deployment script running the same SQL), then the split is still right, but the new card folds into NIS-25. If John accepts that the Azure build connects as the admin, then that must be written as a known gap in ADR-005's consequences, not left implicit.
