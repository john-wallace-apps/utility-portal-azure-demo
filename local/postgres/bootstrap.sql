-- Database bootstrap: schemas, ownership and database-level access for the three service logins.
-- The one copy for every environment (docs/contracts/database.md, "Bootstrap"):
--   locally, initdb/01-roles.sh creates the logins and then runs this file;
--   on Azure, NIS-34 creates the roles and runs this file unchanged.
-- Run it as a role with CREATEROLE that owns the database (on Azure the server admin, which is NOT a
-- superuser). The roles account_svc, cis_svc and payment_svc must already exist. Idempotent: safe to
-- run again. Tables and grants inside each schema belong to that service's Flyway migrations, which
-- always run as the owning login.

\set ON_ERROR_STOP on

-- A non-superuser can only create a schema owned by a role it may SET ROLE to (PG 16). A CREATEROLE
-- creator holds ADMIN on the roles it made, so it may grant itself that membership; SET only, no
-- INHERIT, so the runner never silently gains the services' table rights.
DO $$
DECLARE r text;
BEGIN
  FOREACH r IN ARRAY ARRAY['account_svc', 'cis_svc', 'payment_svc'] LOOP
    IF NOT pg_has_role(current_user, r, 'SET') THEN
      EXECUTE format('GRANT %I TO %I WITH SET TRUE, INHERIT FALSE', r, current_user);
    END IF;
  END LOOP;
END $$;

-- One schema per owning service (ADR-005).
CREATE SCHEMA IF NOT EXISTS account     AUTHORIZATION account_svc;
CREATE SCHEMA IF NOT EXISTS cis         AUTHORIZATION cis_svc;
CREATE SCHEMA IF NOT EXISTS payment_ops AUTHORIZATION payment_svc;

-- Each login lands in its own schema, so a service's unqualified table names resolve with no client
-- setting (and the same in every environment).
ALTER ROLE account_svc SET search_path = account;
ALTER ROLE cis_svc     SET search_path = cis;
ALTER ROLE payment_svc SET search_path = payment_ops;

-- Only the three service logins (and the owner) may connect, and nobody gets temp tables by default.
-- PG 16 already denies CREATE on schema public to PUBLIC; nothing to do there.
DO $$
BEGIN
  EXECUTE format('REVOKE ALL ON DATABASE %I FROM PUBLIC', current_database());
  EXECUTE format('GRANT CONNECT ON DATABASE %I TO account_svc, cis_svc, payment_svc', current_database());
END $$;
