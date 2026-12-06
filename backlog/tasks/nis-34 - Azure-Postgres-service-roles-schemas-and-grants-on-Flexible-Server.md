---
id: NIS-34
title: 'Azure Postgres: service roles, schemas and grants on Flexible Server'
status: Deploy
assignee:
  - deploy
created_date: '2026-12-05 16:42'
updated_date: '2026-12-06 16:12'
labels:
  - mon
  - seam
dependencies:
  - NIS-6
  - NIS-25
priority: high
ordinal: 4800
---

## Description

<!-- SECTION:DESCRIPTION:BEGIN -->
Blocks: NIS-30 (Azure end to end), and every service's first boot on Azure.
Lane: Deploy (moved from Platform by NIS-51). Risk flag: flagged (infra identity, secrets). Counsel: per docs/process/counsel.md (Operator, Security).

Created by Data from NIS-6's counsel, on John's word (2026-12-05: "2. yes", to "card the Azure role step in Platform at high").

On Azure Database for PostgreSQL Flexible Server, create the three service roles `account_svc`, `cis_svc` and `payment_svc`. Then run NIS-6's shared, idempotent bootstrap SQL, which creates the schemas `account`, `cis` and `payment_ops`, sets ownership, grants CONNECT and revokes from PUBLIC. NIS-6 tests that file as a non-superuser CREATEROLE role, as on Azure. Each service authenticates as its own role, through managed identity (Entra) or a Key Vault password. Never as the server admin: that undoes ADR-005.

Notes for the plan, from NIS-6 counsel (Operator, unverified there):
- The Flexible Server admin is not a superuser. It may need `GRANT <role> TO <admin>` before `CREATE SCHEMA ... AUTHORIZATION <role>`.
- With Entra auth, a role name may have to equal the identity's name. Decide whether the roles keep the NIS-6 names or the bootstrap takes them as variables.
- Use no extensions (each needs allow-listing).
- Cap each service's Hikari pool at about 5 (B1ms connection limit).
- Flyway always runs as the owning role (NIS-6 contract), never the admin, or cis_svc's grants on payment_ops tables break.
- Post-deploy evidence: each schema's top flyway_schema_history row is `success`, and the demo balance query returns 128.47.
<!-- SECTION:DESCRIPTION:END -->

## Acceptance Criteria
<!-- AC:BEGIN -->
- [ ] #1 Three service roles exist on the Azure server, none superuser, CREATEDB, CREATEROLE or BYPASSRLS
- [ ] #2 NIS-6 bootstrap SQL applied unchanged; each service connects as its own role, never the admin
- [ ] #3 No password in app settings or the repo (managed identity or Key Vault)
- [ ] #4 Evidence on the card: flyway_schema_history success per schema, demo balance 128.47 through the deployed API
<!-- AC:END -->

## Implementation Notes

<!-- SECTION:NOTES:BEGIN -->
2026-12-05 (Data, from the NIS-6 review): two notes for the plan.
1. If Azure creates the roles through an Entra function such as pgaadauth_create_principal, the admin may not hold ADMIN on them. bootstrap.sql's `GRANT <role> TO current_user WITH SET TRUE` would then fail. Test that first.
2. Don't copy local/postgres/initdb/01-roles.sh's password handling for real passwords. psql argv is visible to `ps`, and the generated CREATE ROLE text would land in a DDL statement log. Fine for the local placeholders only.

2026-12-05 (Data, NIS-6 review round 3): the ratified contract says each service login is a member of no role. After the bootstrap on Azure, run `SELECT pg_get_userbyid(member), pg_get_userbyid(roleid) FROM pg_auth_members WHERE pg_get_userbyid(member) IN ('account_svc','cis_svc','payment_svc')` and expect no row (Entra principal creation might add memberships).

2026-12-05 13:40 ET, seam note from NIS-16 (Services, nisource-interview-9d), relayed by Platform: the services expect the DB password from Key Vault (CIS_DB_URL, CIS_DB_USER, CIS_DB_PASSWORD). If this card chooses managed-identity login for Postgres instead, tell Services first: their pool config changes.

2026-12-05 15:32 ET, from NIS-19 counsel (Data), recorded by Platform: the payment processor job runs Flyway for payment_ops at start and needs a direct 5432 connection to Flexible Server, not PgBouncer in transaction mode.

2026-12-05 21:33 ET (Platform, 7a), from Services' NIS-14 counsel: the shared outbox relay's SQL names outbox with no schema and relies on each role's search_path (locally bootstrap.sql:32-34). Set search_path per service role on Flexible Server (ALTER ROLE ... SET search_path).

2026-12-06 00:36 ET (Deploy, a4; John: "3. yes" to Postgres passwords in Key Vault, recorded in ADR-009). NIS-25 writes the admin and the three service passwords (azd-generated) to Key Vault. The bootstrap should SET each role's password from its Key Vault secret on every run (idempotent), so a re-provision that regenerates the secrets never strands the services. No deployer-IP firewall rule in NIS-25: add it here if the bootstrap runs from John's machine, defaulting to empty, removed after.

2026-12-06 01:08 (Data, nisource-interview-ad, on Services' question from NIS-17): the Mock CIS ops payment-runs screen reads payment_ops.payment_run through cis_svc's SELECT grant. Until the Payment Processor's Flyway has run once, that table does not exist and the screen answers 500 (Services saw it on its lane stack). The processor is a job (NIS-48) and runs only when a file arrives, so **deploy must run it once with no PAYMENT_FILE** (it migrates payment_ops as payment_svc, drains the outbox, exits 0: NIS-25 note (2)). Do that before the first file arrives and before the ops screen is shown. It is also what makes this card's post-deploy check ("each schema's top flyway_schema_history row is success") true for payment_ops. Suggested: an `az containerapp job start` with PAYMENT_FILE unset, as an azd postdeploy hook or a runbook step, checked by its execution status plus that history row. Services prefers this over the Mock CIS answering an empty list on "relation does not exist", which would hide a missing grant. Locally: payment-watcher (profile all) migrates at start; on other stacks, `docker compose --profile job run --rm payment-processor`.

2026-12-06 11:12 ET (Deploy, a4), from Data (nisource-interview-10): NIS-37 merged at 82cc5aa. Every service's Flyway now applies V2 on start, and the first Azure migration applies V1 and V2 together, which is the version the processor image expects. Never run a pre-NIS-37 processor image against a database that has run V2: payment_ops.quarantined_row.reason_text is gone. Changes are listed in docs/contracts/database.md.
<!-- SECTION:NOTES:END -->
