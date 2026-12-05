#!/bin/sh
# Local only: create the three service logins, then run the shared bootstrap (../bootstrap.sql).
# The postgres image runs this once, on an EMPTY data volume. An existing volume never re-runs it:
# remove that volume once (docs/contracts/database.md, "Local stack").
# Passwords come from env (compose passes them; local-only values) and reach psql as variables, so they
# never appear in SQL text, the process list or logs. No `set -x`: it would print them.
set -eu

for v in ACCOUNT_DB_PASSWORD CIS_DB_PASSWORD PAYMENT_DB_PASSWORD; do
  eval "val=\${$v:-}"
  if [ -z "$val" ]; then
    echo "01-roles.sh: $v is empty; refusing to create a login without a password" >&2
    exit 1
  fi
done

psql -v ON_ERROR_STOP=1 --no-psqlrc --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v account_pw="$ACCOUNT_DB_PASSWORD" -v cis_pw="$CIS_DB_PASSWORD" -v payment_pw="$PAYMENT_DB_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'account_svc', :'account_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'account_svc') \gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'cis_svc', :'cis_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'cis_svc') \gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'payment_svc', :'payment_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'payment_svc') \gexec
SQL

psql -v ON_ERROR_STOP=1 --no-psqlrc --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --file /docker-entrypoint-bootstrap/bootstrap.sql
