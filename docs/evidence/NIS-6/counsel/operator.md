# NIS-6 counsel: Operator (2026-12-05)

Seat: Operator. Material: NIS-6 (database schema, logins, grants, seed) plan v1 at 9c4820d, `database.md` at 9c4820d, the Investigator's report. Where I lean on how Azure Database for PostgreSQL Flexible Server behaves, it comes from memory, not from a docs page I read today. Each such point is marked **(unverified)**.

## My read

The card creates no Azure resource, so it costs nothing. Its Azure risk is that it ships a bootstrap and migrations that pass on a laptop, where the init script runs as superuser on an empty volume, and then fail on Monday on Flexible Server. Four places:

1. **No superuser in Azure.** The Flexible Server admin is a member of `azure_pg_admin` with CREATEROLE. It is not a superuser **(unverified, high confidence)**. Postgres 16 changed CREATEROLE: the creator gets ADMIN OPTION on the role but not SET, unless `createrole_self_grant` is set. So `CREATE SCHEMA account AUTHORIZATION account_svc`, run by that admin, fails with "must be able to SET ROLE". The admin has to `GRANT account_svc TO <admin>` first. `REVOKE CONNECT/TEMP ON DATABASE … FROM PUBLIC` needs the database's owner. Bicep creates that database, and who owns it then is a guess. The local test runs as `postgres` (superuser) and sees none of this.
2. **The bootstrap only runs on a fresh local volume.** The init script runs from `docker-entrypoint-initdb.d` and only on an empty data directory. `upd-main_postgres-data` already exists (Investigator #17), and Azure has no initdb. As planned, the script is not idempotent and has no way to run anywhere else. Investigator #20: no card creates the Azure roles. The NOT DOING line points at a card that does not exist.
3. **The seed at `V1000__` breaks the first deploy of any `V2__`.** Investigator #15, probed on Flyway 11.7.2. Flyway runs at boot, so the new revision crash-loops in Container Apps, while a fresh local stack passes. The old revision keeps serving, so the deploy looks fine unless someone reads the revision state.
4. **Default privileges hold only if Flyway runs as `payment_svc`** (Investigator #13). If a deploy job ever runs migrations as the admin, which is the usual Azure shortcut, `cis_svc` loses read on the new tables without any error. The ops payment-runs screen fails at demo time.

Also, not in this card's scope: Burstable B1ms allows about 50 connections **(unverified)**. Three services with Hikari's default pool of 10 make 30. During a revision rollout the old and new replicas overlap, which can make 60. The Services wiring note should cap the pool at about 5 per service.

How will we know it answered? A green `/actuator/health` does not prove the schema. If the seed location is off, or the Flyway locations are wrong, the app boots healthy on empty tables. The evidence after a deploy is per schema: the top `version` row of `flyway_schema_history` and its `success` flag, plus the demo account's balance query returning 128.47.

## Smallest version that is right (adds about 40 to 60 lines)

- Write the bootstrap as **one idempotent SQL file**: roles through `DO` blocks that check `pg_roles`, `CREATE SCHEMA IF NOT EXISTS`, and `ALTER ROLE … PASSWORD` so passwords can be rotated. Passwords come in as psql variables. A thin initdb `.sh` wrapper calls it locally, and the same file runs against Azure through psql. It replaces the plan's `01-logins.sh` and adds no second copy.
- In the Testcontainers test, **run the bootstrap as a non-superuser role with CREATEROLE and CREATEDB**, which stands in for the Azure admin. That one change catches item 1 on the laptop.
- **Make the seed repeatable**: `R__seed.sql` in the seed location, with `ON CONFLICT DO NOTHING`. That removes item 3.
- Contract line: "migrations always run as the owning login, in every environment; the database bootstrap is <file>, run once per server by the admin." Investigator #20: create a Platform stub card, "Azure Postgres: run the bootstrap, Key Vault passwords". Logins with Key Vault passwords are the smallest choice. Entra roles for managed identity can wait; their role naming is unverified and would change the login names.
- Use no Postgres extensions. On Flexible Server each one must be allow-listed in `azure.extensions` **(unverified)**. `generate_series` and `gen_random_uuid` are built in.

## Slope

Clean. The idempotent SQL file replaces the shell script and is not added beside it. The non-superuser test is a parameter on an existing test, not a new mechanism.

## Recommendation

Accept the plan with the three changes, ranked:
1. The test runs the bootstrap as a non-superuser.
2. The bootstrap is idempotent SQL, reusable in Azure, with a Platform card to run it there.
3. The seed becomes `R__` instead of `V1000__`.

Put the pool-size cap and the post-deploy `flyway_schema_history` check in the seam note to Services and NIS-30 (Azure end-to-end).

## What would change my mind

A Flexible Server docs page, or a probe, showing that the admin can create a schema for another role without the self-grant, and can revoke on a database Bicep created. Then change 1 shrinks to a comment. On change 3: if the Pragmatist shows that no V2 will land before Tuesday, it can be deferred as a known gap. If we do nothing, the first schema change after the seed fails every deploy until someone adds `outOfOrder`.
